package br.com.someli.chat.service;

import br.com.someli.chat.dto.ChatPreviaLinkDTO;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.RegraNegocioException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prévia de link (título, descrição e site), buscada pelo servidor para o navegador não falar com sites de terceiros.
 * Proteção contra SSRF: só http/https nas portas padrão, sem usuário na URL, todo endereço resolvido precisa ser
 * público (nada de rede interna, loopback, link-local ou metadados de nuvem) e cada redirecionamento é conferido de novo.
 * Lê no máximo 256 KB, com tempo limite curto, e guarda o resultado em cache.
 */
@Service
public class ChatPreviaLinkService {

    static final int MAX_REDIRECIONAMENTOS = 3;
    static final int MAX_BYTES = 256 * 1024;
    static final int MAX_CACHE = 500;
    static final Duration TEMPO_LIMITE = Duration.ofSeconds(4);

    /** Resolve o nome do site em endereços (trocado nos testes). */
    interface Resolvedor {
        InetAddress[] resolver(String host) throws UnknownHostException;
    }

    /** Faz um GET sem seguir redirecionamento (trocado nos testes). */
    interface Buscador {
        Resposta buscar(URI uri) throws IOException;
    }

    record Resposta(int status, String contentType, String location, String corpo) {
    }

    private static final Pattern META = Pattern.compile("<meta\\s[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATRIBUTO =
            Pattern.compile("([a-zA-Z:_-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE =
            Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ENTIDADE_NUMERICA = Pattern.compile("&#(x?)([0-9a-fA-F]{1,6});");

    private final ChatAcesso acesso;
    private final ChatRateLimiter limitador;
    private final Resolvedor resolvedor;
    private final Buscador buscador;
    private final Map<String, Optional<ChatPreviaLinkDTO>> cache =
            new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Optional<ChatPreviaLinkDTO>> e) {
                    return size() > MAX_CACHE;
                }
            };

    @Autowired
    public ChatPreviaLinkService(ChatAcesso acesso, Clock clock,
                                 @Value("${app.chat.previas-por-minuto:20}") int previasPorMinuto) {
        this(acesso, new ChatRateLimiter(clock, previasPorMinuto), InetAddress::getAllByName, buscadorHttp());
    }

    ChatPreviaLinkService(ChatAcesso acesso, ChatRateLimiter limitador, Resolvedor resolvedor, Buscador buscador) {
        this.acesso = acesso;
        this.limitador = limitador;
        this.resolvedor = resolvedor;
        this.buscador = buscador;
    }

    /** Devolve a prévia ou null quando a página não tem título (ou não é HTML). */
    public ChatPreviaLinkDTO previa(String url) {
        Usuario eu = acesso.usuarioAtual();
        URI uri = validar(url);
        String chave = uri.toString();
        synchronized (cache) {
            Optional<ChatPreviaLinkDTO> guardada = cache.get(chave);
            if (guardada != null) {
                return guardada.orElse(null);
            }
        }
        limitador.consumir(eu.getId());
        ChatPreviaLinkDTO dto = buscar(uri);
        synchronized (cache) {
            cache.put(chave, Optional.ofNullable(dto));
        }
        return dto;
    }

    private ChatPreviaLinkDTO buscar(URI inicial) {
        URI atual = inicial;
        for (int i = 0; i <= MAX_REDIRECIONAMENTOS; i++) {
            Resposta r;
            try {
                r = buscador.buscar(atual);
            } catch (IOException e) {
                return null;
            }
            if (r.status() >= 300 && r.status() < 400 && r.location() != null) {
                atual = validar(atual.resolve(r.location().trim()).toString());
                continue;
            }
            if (r.status() != 200 || r.contentType() == null
                    || !r.contentType().toLowerCase(Locale.ROOT).startsWith("text/html")) {
                return null;
            }
            return extrair(inicial, r.corpo());
        }
        throw new RegraNegocioException("O link redireciona vezes demais");
    }

    static ChatPreviaLinkDTO extrair(URI uri, String html) {
        if (html == null) {
            return null;
        }
        String titulo = null;
        String descricao = null;
        String descricaoSimples = null;
        String site = null;
        Matcher meta = META.matcher(html);
        while (meta.find()) {
            Map<String, String> attrs = new LinkedHashMap<>();
            Matcher a = ATRIBUTO.matcher(meta.group());
            while (a.find()) {
                attrs.put(a.group(1).toLowerCase(Locale.ROOT), a.group(3) != null ? a.group(3) : a.group(4));
            }
            String chave = Optional.ofNullable(attrs.get("property")).orElse(attrs.get("name"));
            String conteudo = attrs.get("content");
            if (chave == null || conteudo == null) {
                continue;
            }
            switch (chave.toLowerCase(Locale.ROOT)) {
                case "og:title", "twitter:title" -> titulo = titulo == null ? conteudo : titulo;
                case "og:description", "twitter:description" -> descricao = descricao == null ? conteudo : descricao;
                case "description" -> descricaoSimples = conteudo;
                case "og:site_name" -> site = conteudo;
                default -> { }
            }
        }
        if (titulo == null) {
            Matcher t = TITLE.matcher(html);
            if (t.find()) {
                titulo = t.group(1);
            }
        }
        titulo = limpar(titulo, 200);
        if (titulo == null) {
            return null;
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return new ChatPreviaLinkDTO(uri.toString(), titulo,
                limpar(descricao != null ? descricao : descricaoSimples, 300),
                Optional.ofNullable(limpar(site, 80)).orElse(host.startsWith("www.") ? host.substring(4) : host));
    }

    private static String limpar(String texto, int max) {
        if (texto == null) {
            return null;
        }
        String t = decodificar(texto.replaceAll("<[^>]*>", " ")).replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) {
            return null;
        }
        return t.length() > max ? t.substring(0, max - 1).trim() + "…" : t;
    }

    private static String decodificar(String s) {
        Matcher m = ENTIDADE_NUMERICA.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            int codigo;
            try {
                codigo = Integer.parseInt(m.group(2), m.group(1).isEmpty() ? 10 : 16);
            } catch (NumberFormatException e) {
                codigo = '?';
            }
            String troca = Character.isValidCodePoint(codigo) ? new String(Character.toChars(codigo)) : "";
            m.appendReplacement(sb, Matcher.quoteReplacement(troca));
        }
        m.appendTail(sb);
        return sb.toString().replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&nbsp;", " ").replace("&amp;", "&");
    }

    /** Recusa tudo o que não for um site público na internet. */
    URI validar(String url) {
        URI uri;
        try {
            uri = new URI(url == null ? "" : url.trim()).normalize();
        } catch (Exception e) {
            throw new RegraNegocioException("Link inválido");
        }
        String esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!esquema.equals("http") && !esquema.equals("https")) {
            throw new RegraNegocioException("Só links http ou https têm prévia");
        }
        if (uri.getHost() == null || uri.getRawUserInfo() != null) {
            throw new RegraNegocioException("Link inválido");
        }
        int porta = uri.getPort();
        if (porta != -1 && porta != 80 && porta != 443) {
            throw new RegraNegocioException("Este link não tem prévia");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal")) {
            throw new RegraNegocioException("Este link não tem prévia");
        }
        InetAddress[] enderecos;
        try {
            enderecos = resolvedor.resolver(host);
        } catch (UnknownHostException e) {
            throw new RegraNegocioException("Este link não tem prévia");
        }
        if (enderecos.length == 0) {
            throw new RegraNegocioException("Este link não tem prévia");
        }
        for (InetAddress ip : enderecos) {
            if (!publico(ip)) {
                throw new RegraNegocioException("Este link não tem prévia");
            }
        }
        return uri;
    }

    static boolean publico(InetAddress ip) {
        if (ip.isAnyLocalAddress() || ip.isLoopbackAddress() || ip.isLinkLocalAddress() || ip.isSiteLocalAddress()
                || ip.isMulticastAddress()) {
            return false;
        }
        byte[] b = ip.getAddress();
        if (ip instanceof Inet4Address) {
            int a0 = b[0] & 0xff;
            int a1 = b[1] & 0xff;
            return !(a0 == 0 || (a0 == 100 && a1 >= 64 && a1 <= 127) || (a0 == 192 && a1 == 0)
                    || (a0 == 198 && (a1 == 18 || a1 == 19)) || a0 >= 224);
        }
        if (ip instanceof Inet6Address) {
            int a0 = b[0] & 0xff;
            return (a0 & 0xfe) != 0xfc; // fc00::/7, endereços únicos locais
        }
        return false;
    }

    private static Buscador buscadorHttp() {
        HttpClient cliente = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(TEMPO_LIMITE)
                .build();
        return uri -> {
            HttpRequest req = HttpRequest.newBuilder(uri)
                    .timeout(TEMPO_LIMITE)
                    .header("User-Agent", "SomeliChat/1.0 (previa de link)")
                    .header("Accept", "text/html")
                    .GET()
                    .build();
            try {
                HttpResponse<InputStream> resp = cliente.send(req, HttpResponse.BodyHandlers.ofInputStream());
                String tipo = resp.headers().firstValue("Content-Type").orElse(null);
                String location = resp.headers().firstValue("Location").orElse(null);
                String corpo = "";
                try (InputStream in = resp.body()) {
                    if (resp.statusCode() == 200 && tipo != null && tipo.toLowerCase(Locale.ROOT).startsWith("text/html")) {
                        corpo = new String(in.readNBytes(MAX_BYTES), StandardCharsets.UTF_8);
                    }
                }
                return new Resposta(resp.statusCode(), tipo, location, corpo);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrompido", e);
            }
        };
    }
}
