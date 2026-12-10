package br.com.someli.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.time.Duration;

/**
 * GET {base}/contribuintes/DFe/{NSU}?lote=true&cnpjConsulta=... com o certificado do cliente.
 * O ADN aceita certificado de mesmo CNPJ raiz (matriz consultando filial).
 */
@Component
public class AdnNfseHttpClient implements AdnNfseClient {

    /** Teto do PDF lido do ADN: um DANFSe tem dezenas de KB. */
    static final int TAMANHO_MAXIMO_PDF = 5 * 1024 * 1024;

    private final String baseUrl;
    private final String caminhoDanfse;

    public AdnNfseHttpClient(@Value("${nfse.adn.base-url:https://adn.nfse.gov.br}") String baseUrl,
                             @Value("${nfse.adn.danfse-path:/danfse/}") String caminhoDanfse) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        String c = caminhoDanfse.startsWith("/") ? caminhoDanfse : "/" + caminhoDanfse;
        this.caminhoDanfse = c.endsWith("/") ? c : c + "/";
    }

    @Override
    public AdnArquivo baixarDanfse(KeyStore certificado, char[] senha, String chaveAcesso)
            throws IOException, InterruptedException {
        if (!chaveAcesso.matches("\\d{44,60}")) {
            throw new IllegalArgumentException("Chave de acesso inválida");
        }
        HttpClient http = HttpClient.newBuilder()
                .sslContext(sslContext(certificado, senha))
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + caminhoDanfse + chaveAcesso))
                .header("Accept", "application/pdf")
                .timeout(Duration.ofSeconds(60))
                .GET()
                .build();
        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        byte[] corpo;
        try (InputStream in = response.body()) {
            corpo = in.readNBytes(TAMANHO_MAXIMO_PDF + 1);
        }
        if (corpo.length > TAMANHO_MAXIMO_PDF) {
            throw new IOException("PDF do ADN acima do limite");
        }
        return new AdnArquivo(response.statusCode(), corpo, response.headers().firstValue("Content-Type").orElse(null));
    }

    @Override
    public AdnNfseResposta consultarLote(KeyStore certificado, char[] senha, String cnpjConsulta, long ultimoNsu)
            throws IOException, InterruptedException {
        HttpClient http = HttpClient.newBuilder()
                .sslContext(sslContext(certificado, senha))
                .connectTimeout(Duration.ofSeconds(15))
                .build();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/contribuintes/DFe/" + ultimoNsu + "?lote=true&cnpjConsulta=" + cnpjConsulta))
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(60))
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        return AdnNfseResposta.interpretar(response.statusCode(), response.body(),
                response.headers().firstValue("Retry-After").orElse(null));
    }

    private static SSLContext sslContext(KeyStore certificado, char[] senha) throws IOException {
        try {
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(certificado, senha);
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(kmf.getKeyManagers(), null, null);
            return ctx;
        } catch (GeneralSecurityException e) {
            throw new IOException("Certificado não pôde ser usado na conexão TLS", e);
        }
    }
}
