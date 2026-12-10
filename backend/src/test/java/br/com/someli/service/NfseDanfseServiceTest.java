package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.ClienteCertificadoArquivo;
import br.com.someli.domain.NotaFiscalImport;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.ClienteDocumentoNaoEncontradoException;
import br.com.someli.exception.ExternalApiException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.integration.AdnNfseClient;
import br.com.someli.integration.AdnNfseClient.AdnArquivo;
import br.com.someli.integration.CertificadoA1ReaderTest;
import br.com.someli.repository.ClienteCertificadoArquivoRepository;
import br.com.someli.repository.ClienteDocumentoRepository;
import br.com.someli.repository.ClienteRepository;
import br.com.someli.repository.NotaFiscalImportRepository;
import br.com.someli.security.CertificadoCrypto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NfseDanfseServiceTest {

    static final String CHAVE = "23044002211222333000181000000000006926127000084";
    static final byte[] PDF = "%PDF-1.7 nota oficial".getBytes(StandardCharsets.US_ASCII);

    @TempDir Path base;

    @Mock private NotaFiscalImportRepository notaRepository;
    @Mock private ClienteCertificadoArquivoRepository certificadoRepository;
    @Mock private ClienteDocumentoRepository documentoRepository;
    @Mock private ClienteRepository clienteRepository;
    @Mock private AdnNfseClient adnClient;
    @Mock private AuthorizationService authorizationService;
    @Mock private AuditLogService auditLogService;

    private final CertificadoCrypto crypto = new CertificadoCrypto(
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes()));
    private NfseDanfseService service;
    private NotaFiscalImport nota;

    @BeforeEach
    void setUp() throws IOException {
        ClienteDocumentoService documentoService =
                new ClienteDocumentoService(documentoRepository, clienteRepository, authorizationService, base.toString());
        service = new NfseDanfseService(notaRepository, certificadoRepository, crypto, adnClient, documentoService,
                authorizationService, auditLogService);

        Cliente cliente = new Cliente();
        cliente.setId(7L);
        cliente.setCnpj("11222333000181");
        nota = new NotaFiscalImport();
        nota.setId(1L);
        nota.setCliente(cliente);
        nota.setTipo("NFSE");
        nota.setNumero("69");
        nota.setChaveAcesso(CHAVE);
        when(notaRepository.findComDocumentoById(1L)).thenReturn(Optional.of(nota));

        ClienteCertificadoArquivo cert = new ClienteCertificadoArquivo();
        cert.setCliente(cliente);
        cert.setPfxCifrado(crypto.cifrar(CertificadoA1ReaderTest.fixture("valido-11222333000181.p12"), "cliente:7"));
        cert.setSenhaCifrada(crypto.cifrar("teste123".getBytes(StandardCharsets.UTF_8), "cliente:7"));
        when(certificadoRepository.findByClienteId(7L)).thenReturn(Optional.of(cert));
    }

    private Path cache() {
        return base.resolve("clientes/7/nfse-pdf/" + CHAVE + ".pdf");
    }

    @Test
    void primeiraVez_buscaNoPortalComOCertificado_eGuardaOPdf() throws Exception {
        when(adnClient.baixarDanfse(any(), any(), eq(CHAVE))).thenReturn(new AdnArquivo(200, PDF, "application/pdf"));

        NfseDanfseService.Pdf pdf = service.pdf(7L, 1L, false);

        assertThat(pdf.conteudo()).isEqualTo(PDF);
        assertThat(pdf.nome()).isEqualTo("NFSe_69_" + CHAVE + ".pdf");
        assertThat(Files.readAllBytes(cache())).isEqualTo(PDF);
        verify(authorizationService).requireCompanyAccess(7L);
        verify(authorizationService).requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
    }

    @Test
    void jaGuardado_naoVaiAoPortal() throws Exception {
        Files.createDirectories(cache().getParent());
        Files.write(cache(), PDF);

        assertThat(service.pdf(7L, 1L, false).conteudo()).isEqualTo(PDF);
        verifyNoInteractions(adnClient);
    }

    @Test
    void portalDevolveAlgoQueNaoEPdf_erroSemGuardar() throws Exception {
        when(adnClient.baixarDanfse(any(), any(), eq(CHAVE)))
                .thenReturn(new AdnArquivo(200, "<html>erro</html>".getBytes(), "text/html"));

        assertThatThrownBy(() -> service.pdf(7L, 1L, false))
                .isInstanceOf(ExternalApiException.class)
                .satisfies(e -> assertThat(((ExternalApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
        assertThat(cache()).doesNotExist();
    }

    @Test
    void portalForaDoAr_mensagemClara() throws Exception {
        when(adnClient.baixarDanfse(any(), any(), eq(CHAVE))).thenReturn(new AdnArquivo(503, new byte[0], null));
        assertThatThrownBy(() -> service.pdf(7L, 1L, false))
                .isInstanceOf(ExternalApiException.class)
                .hasMessageContaining("indisponível");

        when(adnClient.baixarDanfse(any(), any(), eq(CHAVE))).thenThrow(new IOException("timeout"));
        assertThatThrownBy(() -> service.pdf(7L, 1L, false))
                .isInstanceOf(ExternalApiException.class)
                .hasMessageContaining("indisponível");
    }

    @Test
    void portalRecusaOCertificado_mensagemClara() throws Exception {
        when(adnClient.baixarDanfse(any(), any(), eq(CHAVE))).thenReturn(new AdnArquivo(403, new byte[0], null));
        assertThatThrownBy(() -> service.pdf(7L, 1L, false)).hasMessageContaining("certificado");
    }

    @Test
    void semCertificado_pedeOEnvio() {
        when(certificadoRepository.findByClienteId(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.pdf(7L, 1L, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("certificado A1");
    }

    @Test
    void notaDeOutroCliente_naoEncontrada_eNaoVaiAoPortal() {
        assertThatThrownBy(() -> service.pdf(8L, 1L, false)).isInstanceOf(ClienteDocumentoNaoEncontradoException.class);
        verifyNoInteractions(adnClient);
    }

    @Test
    void chaveInvalida_naoMontaCaminhoNemChamaOPortal() {
        nota.setChaveAcesso("../../etc/passwd");
        assertThatThrownBy(() -> service.pdf(7L, 1L, false)).isInstanceOf(RegraNegocioException.class);
        verifyNoInteractions(adnClient);
    }

    @Test
    void semAlcada_naoLeNada() {
        doThrow(new AcessoNegadoException("Sem alçada")).when(authorizationService).requireCompanyAccess(7L);
        assertThatThrownBy(() -> service.pdf(7L, 1L, false)).isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(notaRepository, adnClient);
    }

    @Test
    void download_registraNoAuditLog_visualizarNao() throws Exception {
        Files.createDirectories(cache().getParent());
        Files.write(cache(), PDF);

        service.pdf(7L, 1L, false);
        verify(auditLogService, never()).registrar(anyString(), anyString(), anyString(), any(), anyString());

        service.pdf(7L, 1L, true);
        verify(auditLogService).registrar(eq("BAIXAR_PDF_NFSE"), eq("Cliente"), eq("7"), any(), anyString());
    }
}
