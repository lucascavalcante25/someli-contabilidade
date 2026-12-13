package br.com.someli.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;

/**
 * POST SOAP no NFeDistribuicaoDFe. O servidor da SEFAZ usa cadeia GlobalSign Root R46, que nem todo Java 17
 * traz; por isso a raiz vai no projeto (resources/certificados) somada às raízes normais do Java.
 */
@Component
public class NfeDistribuicaoHttpClient implements NfeDistribuicaoClient {

    /** Resposta com 50 notas completas fica perto de 1 MB; o teto evita ler sem limite. */
    static final int TAMANHO_MAXIMO_RESPOSTA = 20 * 1024 * 1024;

    private final String url;
    private final int ambiente;

    public NfeDistribuicaoHttpClient(
            @Value("${nfe.distribuicao.url:https://www1.nfe.fazenda.gov.br/NFeDistribuicaoDFe/NFeDistribuicaoDFe.asmx}") String url,
            @Value("${nfe.distribuicao.ambiente:1}") int ambiente) {
        this.url = url;
        this.ambiente = ambiente;
    }

    String url() {
        return url;
    }

    int ambiente() {
        return ambiente;
    }

    @Override
    public NfeDistribuicaoResposta consultar(KeyStore certificado, char[] senha, String cnpj, long ultimoNsu)
            throws IOException, InterruptedException {
        HttpClient http = HttpClient.newBuilder()
                .sslContext(sslContext(certificado, senha))
                .connectTimeout(Duration.ofSeconds(15))
                .build();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "text/xml; charset=utf-8")
                .header("SOAPAction", "\"" + NfeDistribuicaoXml.SOAP_ACTION + "\"")
                .timeout(Duration.ofSeconds(60))
                .POST(HttpRequest.BodyPublishers.ofString(NfeDistribuicaoXml.pedido(ambiente, cnpj, ultimoNsu),
                        StandardCharsets.UTF_8))
                .build();
        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        byte[] corpo;
        try (InputStream in = response.body()) {
            corpo = in.readNBytes(TAMANHO_MAXIMO_RESPOSTA + 1);
        }
        if (corpo.length > TAMANHO_MAXIMO_RESPOSTA) {
            throw new IOException("Resposta da SEFAZ acima do limite");
        }
        String texto = new String(corpo, StandardCharsets.UTF_8);
        if (response.statusCode() >= 400 && !texto.contains("retDistDFeInt")) {
            throw erroHttp(response.statusCode());
        }
        return NfeDistribuicaoXml.ler(texto);
    }

    static IOException erroHttp(int status) {
        return status == 401 || status == 403 ? new CertificadoRecusadoException(status)
                : new IOException("SEFAZ respondeu HTTP " + status);
    }

    private static SSLContext sslContext(KeyStore certificado, char[] senha) throws IOException {
        try {
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(certificado, senha);
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(kmf.getKeyManagers(), new TrustManager[]{confiancaComRaizSefaz()}, null);
            return ctx;
        } catch (GeneralSecurityException e) {
            throw new IOException("Certificado não pôde ser usado na conexão TLS", e);
        }
    }

    /** Raízes do Java + GlobalSign Root R46 (SHA-256 4F:A3:12:6D:...:3C:40:C9). */
    static X509TrustManager confiancaComRaizSefaz() throws GeneralSecurityException, IOException {
        TrustManagerFactory padrao = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        padrao.init((KeyStore) null);
        KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
        ks.load(null, null);
        int i = 0;
        for (TrustManager tm : padrao.getTrustManagers()) {
            if (tm instanceof X509TrustManager x) {
                for (X509Certificate c : x.getAcceptedIssuers()) {
                    ks.setCertificateEntry("java-" + i++, c);
                }
            }
        }
        try (InputStream pem = NfeDistribuicaoHttpClient.class.getResourceAsStream("/certificados/globalsign-root-r46.pem")) {
            if (pem == null) {
                throw new IOException("Raiz GlobalSign R46 ausente do pacote");
            }
            ks.setCertificateEntry("globalsign-root-r46", CertificateFactory.getInstance("X.509").generateCertificate(pem));
        }
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ks);
        for (TrustManager tm : tmf.getTrustManagers()) {
            if (tm instanceof X509TrustManager x) {
                return x;
            }
        }
        throw new GeneralSecurityException("Sem gerenciador de confiança X.509");
    }
}
