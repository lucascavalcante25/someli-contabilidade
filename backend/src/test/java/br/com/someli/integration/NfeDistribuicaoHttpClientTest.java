package br.com.someli.integration;

import org.junit.jupiter.api.Test;

import java.security.cert.X509Certificate;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class NfeDistribuicaoHttpClientTest {

    @Test
    void confiaNaRaizDaSefaz_mesmoEmJavaSemEla() throws Exception {
        X509Certificate[] confiaveis = NfeDistribuicaoHttpClient.confiancaComRaizSefaz().getAcceptedIssuers();
        assertThat(Arrays.stream(confiaveis).map(c -> c.getSubjectX500Principal().getName()))
                .anyMatch(n -> n.contains("CN=GlobalSign Root R46"));
        // Continua confiando nas raízes normais do Java.
        assertThat(confiaveis.length).isGreaterThan(50);
    }

    @Test
    void http403SemRetorno_eCertificadoRecusado_eOutrosErrosSaoDeConexao() {
        assertThat(NfeDistribuicaoHttpClient.erroHttp(403)).isInstanceOf(CertificadoRecusadoException.class);
        assertThat(NfeDistribuicaoHttpClient.erroHttp(401)).isInstanceOf(CertificadoRecusadoException.class);
        assertThat(NfeDistribuicaoHttpClient.erroHttp(503)).isNotInstanceOf(CertificadoRecusadoException.class);
    }

    @Test
    void enderecoPadrao_eODoAmbienteNacionalDeProducao() {
        NfeDistribuicaoHttpClient c = new NfeDistribuicaoHttpClient(
                "https://www1.nfe.fazenda.gov.br/NFeDistribuicaoDFe/NFeDistribuicaoDFe.asmx", 1);
        assertThat(c.url()).startsWith("https://www1.nfe.fazenda.gov.br/");
        assertThat(c.ambiente()).isEqualTo(1);
    }
}
