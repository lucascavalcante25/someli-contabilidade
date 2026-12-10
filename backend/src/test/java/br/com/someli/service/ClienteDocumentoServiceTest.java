package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.ClienteDocumento;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.repository.ClienteDocumentoRepository;
import br.com.someli.repository.ClienteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClienteDocumentoServiceTest {

    @Mock private ClienteDocumentoRepository documentoRepository;
    @Mock private ClienteRepository clienteRepository;
    @Mock private AuthorizationService authorizationService;

    @TempDir Path dir;

    private ClienteDocumentoService service;
    private ClienteDocumento documento;

    @BeforeEach
    void setUp() throws Exception {
        service = new ClienteDocumentoService(
                documentoRepository, clienteRepository, authorizationService, dir.toString());
        Files.writeString(dir.resolve("doc.txt"), "conteudo");

        Cliente cliente = new Cliente();
        cliente.setId(7L);
        documento = new ClienteDocumento();
        documento.setId(1L);
        documento.setCliente(cliente);
        documento.setUrlArquivo("doc.txt");
        org.mockito.Mockito.lenient().when(documentoRepository.findById(1L)).thenReturn(Optional.of(documento));
    }

    @Test
    void obterArquivo_semAlcadaNoCliente_nega() {
        doThrow(new AcessoNegadoException("Sem alçada"))
                .when(authorizationService).requireCompanyAccess(7L);

        assertThatThrownBy(() -> service.obterArquivo(1L))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void obterArquivo_comAlcada_devolveArquivo() throws Exception {
        assertThat(service.obterArquivo(1L).exists()).isTrue();
    }

    @Test
    void zipDeTodos_naoLevaOsXmlsDeNotas_queFicamNaAbaNotasFiscais() throws Exception {
        Files.writeString(dir.resolve("nota.xml"), "<NFSe/>");
        documento.setNomeArquivo("contrato.txt");
        ClienteDocumento xml = new ClienteDocumento();
        xml.setId(2L);
        xml.setCategoria("XML_NFSE");
        xml.setNomeArquivo("nota.xml");
        xml.setUrlArquivo("nota.xml");
        when(documentoRepository.findByClienteIdOrderByDataUploadDesc(7L)).thenReturn(java.util.List.of(documento, xml));

        byte[] zip = service.obterZipTodos(7L);

        java.util.List<String> nomes = new java.util.ArrayList<>();
        try (var in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) nomes.add(e.getName());
        }
        assertThat(nomes).containsExactly("contrato.txt");
    }

    @Test
    void arquivoInterno_naoSaiDaPastaDoCliente() {
        assertThat(service.arquivoInterno(7L, "nfse-pdf", "123.pdf").startsWith(dir.toAbsolutePath().normalize())).isTrue();
        assertThatThrownBy(() -> service.arquivoInterno(7L, "nfse-pdf", "../../8/segredo.pdf"))
                .isInstanceOf(br.com.someli.exception.RegraNegocioException.class);
    }
}
