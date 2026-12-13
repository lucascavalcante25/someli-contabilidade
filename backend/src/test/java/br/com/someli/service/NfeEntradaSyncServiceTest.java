package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.ClienteCertificadoArquivo;
import br.com.someli.domain.NfeDfeEstado;
import br.com.someli.domain.NfeEntrada;
import br.com.someli.integration.CertificadoA1ReaderTest;
import br.com.someli.integration.NfeDistribuicaoClient;
import br.com.someli.integration.NfeDistribuicaoResposta;
import br.com.someli.integration.NfeDistribuicaoResposta.Documento;
import br.com.someli.integration.NfeDistribuicaoXmlTest;
import br.com.someli.repository.ClienteCertificadoArquivoRepository;
import br.com.someli.repository.NfeDfeEstadoRepository;
import br.com.someli.repository.NfeEntradaRepository;
import br.com.someli.security.CertificadoCrypto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import javax.net.ssl.SSLHandshakeException;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NfeEntradaSyncServiceTest {

    static final String CHAVE = "35261299999999000191550010000012341000012345";

    @Mock private NfeDfeEstadoRepository estadoRepository;
    @Mock private ClienteCertificadoArquivoRepository certificadoRepository;
    @Mock private NfeEntradaRepository notaRepository;
    @Mock private NfeDistribuicaoClient sefaz;

    private final CertificadoCrypto crypto = new CertificadoCrypto(NfseAdnSyncServiceTest.CHAVE_MESTRA);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-13T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final LocalDateTime agora = LocalDateTime.now(clock);

    private NfeEntradaSyncService service;
    private Cliente cliente;
    private NfeDfeEstado estado;

    @BeforeEach
    void setUp() throws IOException {
        service = new NfeEntradaSyncService(estadoRepository, certificadoRepository, notaRepository, crypto, sefaz, clock);
        cliente = new Cliente();
        cliente.setId(7L);
        cliente.setCnpj("11.222.333/0001-81");
        estado = new NfeDfeEstado();
        estado.setCliente(cliente);
        estado.setAtivo(true);
        estado.setUltimoNsu(100L);
        when(estadoRepository.findByClienteId(7L)).thenReturn(Optional.of(estado));

        ClienteCertificadoArquivo cert = new ClienteCertificadoArquivo();
        cert.setCliente(cliente);
        cert.setPfxCifrado(crypto.cifrar(CertificadoA1ReaderTest.fixture("valido-11222333000181.p12"), "cliente:7"));
        cert.setSenhaCifrada(crypto.cifrar("teste123".getBytes(StandardCharsets.UTF_8), "cliente:7"));
        when(certificadoRepository.findByClienteId(7L)).thenReturn(Optional.of(cert));
        when(notaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(notaRepository.findByClienteIdAndChave(anyLong(), anyString())).thenReturn(Optional.empty());
    }

    private static Documento resumo(long nsu, String xml) {
        return new Documento(nsu, "resNFe_v1.01.xsd", xml.getBytes(StandardCharsets.UTF_8));
    }

    private static NfeDistribuicaoResposta lote(long ult, long max, Documento... docs) {
        return new NfeDistribuicaoResposta(138, "Documento(s) localizado(s)", ult, max, List.of(docs));
    }

    private static NfeDistribuicaoResposta vazio(long ult) {
        return new NfeDistribuicaoResposta(137, "Nenhum documento localizado", ult, ult, List.of());
    }

    @Test
    void resumo_viraNotaDeEntrada_comCompetenciaDaEmissao_eNsuAvanca() throws Exception {
        when(sefaz.consultar(any(), any(), eq("11222333000181"), eq(100L)))
                .thenReturn(lote(101, 101, resumo(101, NfeDistribuicaoXmlTest.RES_NFE)));

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        ArgumentCaptor<NfeEntrada> salva = ArgumentCaptor.forClass(NfeEntrada.class);
        verify(notaRepository).save(salva.capture());
        NfeEntrada n = salva.getValue();
        assertThat(n.getCliente()).isSameAs(cliente);
        assertThat(n.getChave()).isEqualTo(CHAVE);
        assertThat(n.getNsu()).isEqualTo(101L);
        assertThat(n.getNomeEmitente()).isEqualTo("FORNECEDOR TESTE LTDA");
        assertThat(n.getValorTotal()).isEqualByComparingTo(new BigDecimal("1534.90"));
        assertThat(n.getSituacao()).isEqualTo("AUTORIZADA");
        assertThat(n.getCompetencia()).isEqualTo("2026-12");
        assertThat(n.getRecebidaEm()).isEqualTo(agora);
        assertThat(r.novas()).isEqualTo(1);
        assertThat(r.status()).isEqualTo("EM_DIA");
        assertThat(estado.getUltimoNsu()).isEqualTo(101L);
        assertThat(estado.getMaiorNsu()).isEqualTo(101L);
        // ultNSU == maxNSU: a SEFAZ manda esperar 1 hora.
        assertThat(estado.getProximaConsulta()).isEqualTo(agora.plusHours(1));
        verify(sefaz, times(1)).consultar(any(), any(), anyString(), anyLong());
    }

    @Test
    void enquantoHaMaisDocumentos_continuaComOUltNsuDevolvido() throws Exception {
        when(sefaz.consultar(any(), any(), anyString(), eq(100L)))
                .thenReturn(lote(150, 300, resumo(150, NfeDistribuicaoXmlTest.RES_NFE)));
        when(sefaz.consultar(any(), any(), anyString(), eq(150L))).thenReturn(lote(300, 300));

        service.sincronizar(7L);

        verify(sefaz).consultar(any(), any(), anyString(), eq(150L));
        assertThat(estado.getUltimoNsu()).isEqualTo(300L);
    }

    @Test
    void nenhumDocumento_137_esperaUmaHora_eGuardaOUltNsu() throws Exception {
        when(sefaz.consultar(any(), any(), anyString(), anyLong())).thenReturn(vazio(120));

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(r.status()).isEqualTo("EM_DIA");
        assertThat(r.mensagem()).isEqualTo("Nenhuma nota nova.");
        assertThat(estado.getUltimoNsu()).isEqualTo(120L);
        assertThat(estado.getProximaConsulta()).isEqualTo(agora.plusHours(1));
    }

    @Test
    void consumoIndevido_656_bloqueiaUmaHora_semAvisarComoErroDeCertificado() throws Exception {
        when(sefaz.consultar(any(), any(), anyString(), anyLong()))
                .thenReturn(new NfeDistribuicaoResposta(656, "Rejeicao: Consumo Indevido", 100, 100, List.of()));

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(r.status()).isEqualTo("LIMITE");
        assertThat(r.mensagem()).contains("1 hora");
        assertThat(estado.getProximaConsulta()).isEqualTo(agora.plusHours(1));
    }

    @Test
    void rejeicaoDeCnpjDoCertificado_593_viraMensagemClara() throws Exception {
        when(sefaz.consultar(any(), any(), anyString(), anyLong())).thenReturn(new NfeDistribuicaoResposta(593,
                "Rejeicao: CNPJ-Base consultado difere do CNPJ-Base do Certificado Digital", 0, 0, List.of()));

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(r.status()).isEqualTo("ERRO");
        assertThat(r.mensagem()).contains("593").contains("CNPJ-Base");
        assertThat(estado.getUltimoNsu()).isEqualTo(100L);
    }

    @Test
    void notaJaConhecida_naoDuplica() throws Exception {
        NfeEntrada existente = new NfeEntrada();
        existente.setSituacao("AUTORIZADA");
        when(notaRepository.findByClienteIdAndChave(7L, CHAVE)).thenReturn(Optional.of(existente));
        when(sefaz.consultar(any(), any(), anyString(), anyLong()))
                .thenReturn(lote(101, 101, resumo(101, NfeDistribuicaoXmlTest.RES_NFE)));

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(r.novas()).isZero();
        verify(notaRepository, never()).save(any());
    }

    @Test
    void eventoDeCancelamento_marcaANotaComoCancelada() throws Exception {
        NfeEntrada existente = new NfeEntrada();
        existente.setSituacao("AUTORIZADA");
        when(notaRepository.findByClienteIdAndChave(7L, CHAVE)).thenReturn(Optional.of(existente));
        when(sefaz.consultar(any(), any(), anyString(), anyLong())).thenReturn(lote(102, 102,
                new Documento(102, "resEvento_v1.01.xsd", NfeDistribuicaoXmlTest.RES_EVENTO_CANCEL.getBytes(StandardCharsets.UTF_8))));

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(existente.getSituacao()).isEqualTo("CANCELADA");
        assertThat(r.canceladas()).isEqualTo(1);
        assertThat(r.mensagem()).contains("1 cancelada");
    }

    @Test
    void semCertificado_naoConsulta() throws Exception {
        when(certificadoRepository.findByClienteId(7L)).thenReturn(Optional.empty());

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(r.status()).isEqualTo("SEM_CERTIFICADO");
        verify(sefaz, never()).consultar(any(), any(), anyString(), anyLong());
    }

    @Test
    void certificadoDeOutroCnpj_naoConsulta_paraNaoLevarRejeicao() throws Exception {
        cliente.setCnpj("99.888.777/0001-00");

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(r.status()).isEqualTo("ERRO");
        assertThat(r.mensagem()).contains("outro CNPJ");
        verify(sefaz, never()).consultar(any(), any(), anyString(), anyLong());
    }

    @Test
    void filialComCertificadoDaMatriz_podeConsultar() throws Exception {
        cliente.setCnpj("11.222.333/0002-62");
        when(sefaz.consultar(any(), any(), eq("11222333000262"), anyLong())).thenReturn(vazio(100));

        assertThat(service.sincronizar(7L).status()).isEqualTo("EM_DIA");
    }

    @Test
    void falhaDeTls_mensagemDeCertificado() throws Exception {
        when(sefaz.consultar(any(), any(), anyString(), anyLong()))
                .thenThrow(new IOException("x", new SSLHandshakeException("recusado")));

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(r.status()).isEqualTo("ERRO");
        assertThat(r.mensagem()).contains("certificado");
    }

    @Test
    void sefazRecusaOCertificadoComHttp403_mensagemDeCertificado_naoDeConexao() throws Exception {
        when(sefaz.consultar(any(), any(), anyString(), anyLong()))
                .thenThrow(new br.com.someli.integration.CertificadoRecusadoException(403));

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(r.mensagem()).contains("recusou").contains("certificado").doesNotContain("Sem conexão");
    }

    @Test
    void respostaInvalida_naoPerdeONsu() throws Exception {
        when(sefaz.consultar(any(), any(), anyString(), anyLong())).thenThrow(new IllegalArgumentException("XML"));

        NfeEntradaSyncService.Resultado r = service.sincronizar(7L);

        assertThat(r.status()).isEqualTo("ERRO");
        assertThat(estado.getUltimoNsu()).isEqualTo(100L);
    }
}
