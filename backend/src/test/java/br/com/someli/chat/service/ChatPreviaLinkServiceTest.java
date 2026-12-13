package br.com.someli.chat.service;

import br.com.someli.chat.dto.ChatPreviaLinkDTO;
import br.com.someli.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatPreviaLinkServiceTest {

    private final List<URI> buscadas = new ArrayList<>();
    private final Map<String, String> dns = new java.util.HashMap<>();
    private final Map<String, ChatPreviaLinkService.Resposta> respostas = new java.util.HashMap<>();
    private ChatPreviaLinkService service;
    private ChatAcesso acesso;

    @BeforeEach
    void setUp() {
        dns.put("gov.br", "200.152.38.155");
        dns.put("exemplo.com.br", "93.184.216.34");
        dns.put("interno.local", "10.0.0.5");
        dns.put("rebind.com", "127.0.0.1");
        acesso = org.mockito.Mockito.mock(ChatAcesso.class);
        org.mockito.Mockito.when(acesso.usuarioAtual()).thenReturn(ChatAcessoTest.usuario(1L, "Ana"));
        service = new ChatPreviaLinkService(acesso, new ChatRateLimiter(java.time.Clock.systemUTC(), 1000),
                host -> {
                    String ip = dns.get(host);
                    if (ip == null) throw new UnknownHostException(host);
                    return new InetAddress[]{InetAddress.getByName(ip)};
                },
                uri -> {
                    buscadas.add(uri);
                    ChatPreviaLinkService.Resposta r = respostas.get(uri.toString());
                    if (r == null) throw new java.io.IOException("sem resposta");
                    return r;
                });
    }

    private static ChatPreviaLinkService.Resposta html(String corpo) {
        return new ChatPreviaLinkService.Resposta(200, "text/html; charset=utf-8", null, corpo);
    }

    @Test
    void leTituloDescricaoESiteDasMetatags() {
        respostas.put("https://gov.br/receita", html("""
                <html><head><title>Fallback</title>
                <meta property="og:title" content="Receita Federal &amp; você">
                <meta property="og:description" content="Prazos de &quot;DCTFWeb&quot;">
                <meta property="og:site_name" content="gov.br">
                </head><body>...</body></html>"""));
        ChatPreviaLinkDTO p = service.previa("https://gov.br/receita");
        assertThat(p.titulo()).isEqualTo("Receita Federal & você");
        assertThat(p.descricao()).isEqualTo("Prazos de \"DCTFWeb\"");
        assertThat(p.site()).isEqualTo("gov.br");
        assertThat(p.url()).isEqualTo("https://gov.br/receita");
    }

    @Test
    void semOpenGraph_usaTitleEMetaDescription() {
        respostas.put("https://exemplo.com.br/", html("""
                <head><TITLE> Página
                 de teste </TITLE><meta content="Descrição simples" name="description"></head>"""));
        ChatPreviaLinkDTO p = service.previa("https://exemplo.com.br/");
        assertThat(p.titulo()).isEqualTo("Página de teste");
        assertThat(p.descricao()).isEqualTo("Descrição simples");
        assertThat(p.site()).isEqualTo("exemplo.com.br");
    }

    @Test
    void recusaEnderecosInternosEProtocolosEstranhos() {
        for (String url : List.of("http://localhost/", "http://127.0.0.1/", "http://10.0.0.1/", "http://192.168.0.10/",
                "http://172.16.5.5/", "http://169.254.169.254/latest/meta-data", "http://[::1]/", "http://0.0.0.0/",
                "http://interno.local/", "http://rebind.com/", "file:///etc/passwd", "ftp://gov.br/",
                "https://gov.br:8443/", "http://100.64.0.1/", "https://usuario:senha@gov.br/", "nada")) {
            assertThatThrownBy(() -> service.previa(url)).as(url).isInstanceOf(RegraNegocioException.class);
        }
        assertThat(buscadas).isEmpty();
    }

    @Test
    void redirecionamentoParaEnderecoInterno_paraNaHora() {
        respostas.put("https://exemplo.com.br/r", new ChatPreviaLinkService.Resposta(302, null,
                "http://169.254.169.254/latest", ""));
        assertThatThrownBy(() -> service.previa("https://exemplo.com.br/r")).isInstanceOf(RegraNegocioException.class);
        assertThat(buscadas).hasSize(1);
    }

    @Test
    void segueRedirecionamentoPermitido_ateTres() {
        respostas.put("https://exemplo.com.br/a", new ChatPreviaLinkService.Resposta(301, null, "/b", ""));
        respostas.put("https://exemplo.com.br/b", html("<title>Destino</title>"));
        assertThat(service.previa("https://exemplo.com.br/a").titulo()).isEqualTo("Destino");

        respostas.put("https://exemplo.com.br/1", new ChatPreviaLinkService.Resposta(302, null, "/2", ""));
        respostas.put("https://exemplo.com.br/2", new ChatPreviaLinkService.Resposta(302, null, "/3", ""));
        respostas.put("https://exemplo.com.br/3", new ChatPreviaLinkService.Resposta(302, null, "/4", ""));
        respostas.put("https://exemplo.com.br/4", new ChatPreviaLinkService.Resposta(302, null, "/5", ""));
        assertThatThrownBy(() -> service.previa("https://exemplo.com.br/1")).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void naoHtmlOuSemTitulo_naoTemPrevia() {
        respostas.put("https://exemplo.com.br/a.pdf", new ChatPreviaLinkService.Resposta(200, "application/pdf", null, "%PDF"));
        respostas.put("https://exemplo.com.br/vazio", html("<html><body>sem título</body></html>"));
        assertThat(service.previa("https://exemplo.com.br/a.pdf")).isNull();
        assertThat(service.previa("https://exemplo.com.br/vazio")).isNull();
    }

    @Test
    void guardaEmCache_naoBuscaDuasVezes() {
        respostas.put("https://gov.br/x", html("<title>X</title>"));
        service.previa("https://gov.br/x");
        service.previa("https://gov.br/x");
        assertThat(buscadas).hasSize(1);
    }

    @Test
    void semAcessoAoChat_naoBuscaNada() {
        org.mockito.Mockito.when(acesso.usuarioAtual())
                .thenThrow(new br.com.someli.exception.AcessoNegadoException("Sem permissão"));
        respostas.put("https://gov.br/x", html("<title>X</title>"));
        assertThatThrownBy(() -> service.previa("https://gov.br/x"))
                .isInstanceOf(br.com.someli.exception.AcessoNegadoException.class);
        assertThat(buscadas).isEmpty();
    }

    @Test
    void textoLongoECortado() {
        respostas.put("https://gov.br/longo", html("<title>" + "a".repeat(500) + "</title>"));
        assertThat(service.previa("https://gov.br/longo").titulo()).hasSizeLessThanOrEqualTo(200);
    }
}
