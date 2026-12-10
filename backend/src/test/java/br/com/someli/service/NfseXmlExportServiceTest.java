package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.ClienteDocumento;
import br.com.someli.domain.NotaFiscalImport;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.ClienteDocumentoRepository;
import br.com.someli.repository.ClienteRepository;
import br.com.someli.repository.NotaFiscalImportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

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
class NfseXmlExportServiceTest {

    @TempDir Path base;

    @Mock private NotaFiscalImportRepository notaRepository;
    @Mock private ClienteDocumentoRepository documentoRepository;
    @Mock private ClienteRepository clienteRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private AuditLogService auditLogService;

    private NfseXmlExportService service;
    private Cliente acme;
    private Cliente beta;

    @BeforeEach
    void setUp() {
        ClienteDocumentoService documentoService =
                new ClienteDocumentoService(documentoRepository, clienteRepository, authorizationService, base.toString());
        service = new NfseXmlExportService(notaRepository, documentoService, authorizationService, auditLogService);
        acme = cliente(7L, "ACME Serviços/Ltda", "11222333000181");
        beta = cliente(8L, "Beta ME", "44555666000199");
    }

    private static Cliente cliente(Long id, String razao, String cnpj) {
        Cliente c = new Cliente();
        c.setId(id);
        c.setRazaoSocial(razao);
        c.setCnpj(cnpj);
        return c;
    }

    private NotaFiscalImport nota(Cliente cliente, String chave, String emitente, String tomador, String status)
            throws IOException {
        Path arquivo = base.resolve("clientes").resolve(cliente.getId().toString()).resolve(chave + ".xml");
        Files.createDirectories(arquivo.getParent());
        Files.writeString(arquivo, "<NFSe>" + chave + "</NFSe>");
        ClienteDocumento doc = new ClienteDocumento();
        doc.setCliente(cliente);
        doc.setNomeArquivo("NFSe_" + chave + ".xml");
        doc.setUrlArquivo(base.relativize(arquivo).toString().replace('\\', '/'));
        NotaFiscalImport n = new NotaFiscalImport();
        n.setCliente(cliente);
        n.setDocumento(doc);
        n.setTipo("NFSE");
        n.setChaveAcesso(chave);
        n.setCnpjEmitente(emitente);
        n.setCnpjDestinatario(tomador);
        n.setCompetencia("2026-11");
        n.setStatusParse(status);
        return n;
    }

    private static Map<String, String> conteudo(byte[] zip) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                out.put(e.getName(), new String(zis.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return out;
    }

    @Test
    void doCliente_separaPrestadasTomadasECanceladas() throws IOException {
        when(notaRepository.findNfseComArquivoPorClienteECompetencia(7L, "2026-11")).thenReturn(List.of(
                nota(acme, "111", "11222333000181", "99888777000166", "OK"),
                nota(acme, "222", "99888777000166", "11222333000181", "OK"),
                nota(acme, "333", "11222333000181", "99888777000166", "CANCELADA"),
                nota(acme, "444", "99888777000166", "55444333000122", "OK")));

        NfseXmlExportService.Exportacao exp = service.doCliente(7L, "2026-11");
        Map<String, String> zip = conteudo(service.zip(exp));

        assertThat(zip).containsOnlyKeys(
                "prestadas/NFSe_111.xml",
                "tomadas/NFSe_222.xml",
                "canceladas/NFSe_333.xml",
                "outras/NFSe_444.xml");
        assertThat(zip.get("prestadas/NFSe_111.xml")).isEqualTo("<NFSe>111</NFSe>");
        assertThat(exp.nomeArquivo()).isEqualTo("nfse-11222333000181-2026-11.zip");
        verify(authorizationService).requireCompanyAccess(7L);
        verify(authorizationService).requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
    }

    @Test
    void doCliente_semAlcada_naoLeNotas() {
        doThrow(new AcessoNegadoException("Sem alçada")).when(authorizationService).requireCompanyAccess(7L);
        assertThatThrownBy(() -> service.doCliente(7L, "2026-11")).isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(notaRepository);
    }

    @Test
    void doCliente_semPermissao_naoLeNotas() {
        doThrow(new AcessoNegadoException("Sem permissão")).when(authorizationService)
                .requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
        assertThatThrownBy(() -> service.doCliente(7L, "2026-11")).isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(notaRepository);
    }

    @Test
    void competenciaInvalida_recusa() {
        for (String c : new String[]{null, "", "2026-13", "11/2026", "2026-1", "../x"}) {
            assertThatThrownBy(() -> service.doCliente(7L, c)).isInstanceOf(RegraNegocioException.class);
            assertThatThrownBy(() -> service.daCompetencia(c)).isInstanceOf(RegraNegocioException.class);
        }
        verifyNoInteractions(notaRepository);
    }

    @Test
    void daCompetencia_pastaPorCliente_soDaAlcada() throws IOException {
        when(authorizationService.clienteIdsNaAlcadaAtual()).thenReturn(List.of(7L));
        when(notaRepository.findNfseComArquivoPorCompetencia("2026-11")).thenReturn(List.of(
                nota(acme, "111", "11222333000181", "99888777000166", "OK"),
                nota(beta, "555", "44555666000199", "11222333000181", "OK")));

        NfseXmlExportService.Exportacao exp = service.daCompetencia("2026-11");
        Map<String, String> zip = conteudo(service.zip(exp));

        assertThat(zip).containsOnlyKeys("ACME Servicos_Ltda - 11222333000181/prestadas/NFSe_111.xml");
        assertThat(exp.nomeArquivo()).isEqualTo("nfse-2026-11-clientes.zip");
        verify(auditLogService).registrar(eq("EXPORTAR_XML_NFSE"), anyString(), eq("2026-11"), any(), anyString());
    }

    @Test
    void daCompetencia_alcadaGlobal_incluiTodos() throws IOException {
        when(authorizationService.clienteIdsNaAlcadaAtual()).thenReturn(null);
        when(notaRepository.findNfseComArquivoPorCompetencia("2026-11")).thenReturn(List.of(
                nota(acme, "111", "11222333000181", "99888777000166", "OK"),
                nota(beta, "555", "44555666000199", "11222333000181", "OK")));

        Map<String, String> zip = conteudo(service.zip(service.daCompetencia("2026-11")));

        assertThat(zip).containsOnlyKeys(
                "ACME Servicos_Ltda - 11222333000181/prestadas/NFSe_111.xml",
                "Beta ME - 44555666000199/prestadas/NFSe_555.xml");
    }

    @Test
    void daCompetencia_semPermissao_naoLeNotas() {
        doThrow(new AcessoNegadoException("Sem permissão")).when(authorizationService)
                .requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
        assertThatThrownBy(() -> service.daCompetencia("2026-11")).isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(notaRepository);
    }

    @Test
    void arquivoForaDaPastaDeUploads_ouAusente_ficaDeFora() throws IOException {
        NotaFiscalImport fora = nota(acme, "111", "11222333000181", null, "OK");
        fora.getDocumento().setUrlArquivo("../../etc/passwd");
        NotaFiscalImport sumiu = nota(acme, "222", "11222333000181", null, "OK");
        sumiu.getDocumento().setUrlArquivo("clientes/7/nao-existe.xml");
        NotaFiscalImport ok = nota(acme, "333", "11222333000181", null, "OK");
        when(notaRepository.findNfseComArquivoPorClienteECompetencia(7L, "2026-11")).thenReturn(List.of(fora, sumiu, ok));

        Map<String, String> zip = conteudo(service.zip(service.doCliente(7L, "2026-11")));

        assertThat(zip).containsOnlyKeys("prestadas/NFSe_333.xml");
    }

    @Test
    void nomesRepetidos_ganhamSufixo() throws IOException {
        NotaFiscalImport a = nota(acme, "111", "11222333000181", null, "OK");
        NotaFiscalImport b = nota(acme, "112", "11222333000181", null, "OK");
        b.getDocumento().setNomeArquivo("NFSe_111.xml");
        when(notaRepository.findNfseComArquivoPorClienteECompetencia(7L, "2026-11")).thenReturn(List.of(a, b));

        Map<String, String> zip = conteudo(service.zip(service.doCliente(7L, "2026-11")));

        assertThat(zip).containsOnlyKeys("prestadas/NFSe_111.xml", "prestadas/NFSe_111_1.xml");
    }

    @Test
    void semNotas_exportacaoVazia() {
        when(notaRepository.findNfseComArquivoPorClienteECompetencia(7L, "2026-11")).thenReturn(List.of());
        assertThat(service.doCliente(7L, "2026-11").itens()).isEmpty();
        verify(auditLogService, never()).registrar(anyString(), anyString(), anyString(), any(), anyString());
    }

    /**
     * Bug de produção (09/12/2026): o download dava 500 porque o registro no audit_log era um INSERT
     * dentro de @Transactional(readOnly = true), e o PostgreSQL recusa ("transação de leitura-apenas").
     * Os mocks não pegam isso; o teste garante que os métodos que auditam não abrem transação só leitura.
     */
    @Test
    void metodosQueAuditam_naoUsamTransacaoSoLeitura() throws NoSuchMethodException {
        for (var metodo : List.of(
                NfseXmlExportService.class.getMethod("doCliente", Long.class, String.class),
                NfseXmlExportService.class.getMethod("daCompetencia", String.class))) {
            Transactional tx = metodo.getAnnotation(Transactional.class);
            assertThat(tx).as(metodo.getName()).isNotNull();
            assertThat(tx.readOnly()).as(metodo.getName() + " grava no audit_log").isFalse();
        }
    }
}
