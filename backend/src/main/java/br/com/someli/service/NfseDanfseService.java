package br.com.someli.service;

import br.com.someli.domain.ClienteCertificadoArquivo;
import br.com.someli.domain.NotaFiscalImport;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.exception.ClienteDocumentoNaoEncontradoException;
import br.com.someli.exception.ExternalApiException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.integration.AdnNfseClient;
import br.com.someli.integration.AdnNfseClient.AdnArquivo;
import br.com.someli.integration.CertificadoA1Reader;
import br.com.someli.repository.ClienteCertificadoArquivoRepository;
import br.com.someli.repository.NotaFiscalImportRepository;
import br.com.someli.security.CertificadoCrypto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.Objects;

/**
 * PDF oficial da NFS-e (DANFSe), gerado pelo Portal Nacional a partir da chave de acesso.
 * Na primeira vez busca no ADN com o certificado A1 do cliente e guarda em
 * clientes/{id}/nfse-pdf/{chave}.pdf (fora da aba Docs); depois serve do disco.
 * Sem @Transactional: a chamada ao Portal pode demorar e não deve segurar conexão do banco.
 */
@Service
public class NfseDanfseService {

    public record Pdf(String nome, byte[] conteudo) {
    }

    private static final Logger log = LoggerFactory.getLogger(NfseDanfseService.class);
    private static final String PASTA = "nfse-pdf";
    private static final String INDISPONIVEL =
            "Portal Nacional indisponível para gerar o PDF agora. Tente de novo em alguns minutos ou baixe o XML.";

    private final NotaFiscalImportRepository notaRepository;
    private final ClienteCertificadoArquivoRepository certificadoRepository;
    private final CertificadoCrypto crypto;
    private final AdnNfseClient adnClient;
    private final ClienteDocumentoService documentoService;
    private final AuthorizationService authorizationService;
    private final AuditLogService auditLogService;

    public NfseDanfseService(NotaFiscalImportRepository notaRepository,
                             ClienteCertificadoArquivoRepository certificadoRepository,
                             CertificadoCrypto crypto,
                             AdnNfseClient adnClient,
                             ClienteDocumentoService documentoService,
                             AuthorizationService authorizationService,
                             AuditLogService auditLogService) {
        this.notaRepository = notaRepository;
        this.certificadoRepository = certificadoRepository;
        this.crypto = crypto;
        this.adnClient = adnClient;
        this.documentoService = documentoService;
        this.authorizationService = authorizationService;
        this.auditLogService = auditLogService;
    }

    public Pdf pdf(Long clienteId, Long notaId, boolean download) throws IOException {
        authorizationService.requireCompanyAccess(clienteId);
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);

        NotaFiscalImport nota = notaRepository.findComDocumentoById(notaId)
                .filter(n -> n.getCliente() != null && Objects.equals(n.getCliente().getId(), clienteId))
                .filter(n -> "NFSE".equals(n.getTipo()))
                .orElseThrow(() -> new ClienteDocumentoNaoEncontradoException("Nota não encontrada"));
        String chave = nota.getChaveAcesso();
        if (chave == null || !chave.matches("\\d{44,60}")) {
            throw new RegraNegocioException("Esta nota não tem chave de acesso do Portal Nacional; use o XML.");
        }

        Path cache = documentoService.arquivoInterno(clienteId, PASTA, chave + ".pdf");
        byte[] conteudo = Files.isRegularFile(cache) ? Files.readAllBytes(cache) : buscarNoPortal(clienteId, chave, cache);

        if (download) {
            auditLogService.registrar("BAIXAR_PDF_NFSE", "Cliente", clienteId.toString(), null,
                    "Nota " + Objects.toString(nota.getNumero(), "?") + " (id " + notaId + ")");
        }
        String numero = nota.getNumero() != null && nota.getNumero().matches("\\d{1,20}") ? nota.getNumero() + "_" : "";
        return new Pdf("NFSe_" + numero + chave + ".pdf", conteudo);
    }

    private byte[] buscarNoPortal(Long clienteId, String chave, Path cache) throws IOException {
        ClienteCertificadoArquivo cert = certificadoRepository.findByClienteId(clienteId)
                .orElseThrow(() -> new RegraNegocioException(
                        "Envie o certificado A1 do cliente para obter o PDF oficial da nota. O XML já pode ser baixado."));
        String contexto = NfseAdnSyncService.contexto(clienteId);
        byte[] pfx;
        char[] senha;
        try {
            pfx = crypto.decifrar(cert.getPfxCifrado(), contexto);
            senha = paraChars(crypto.decifrar(cert.getSenhaCifrada(), contexto));
        } catch (IllegalStateException e) {
            throw new RegraNegocioException("O certificado guardado não pôde ser aberto no servidor. Envie o certificado A1 de novo.");
        }

        AdnArquivo resposta;
        try {
            KeyStore ks = CertificadoA1Reader.abrir(pfx, senha);
            resposta = adnClient.baixarDanfse(ks, senha, chave);
        } catch (IOException e) {
            log.warn("ADN DANFSe: falha de conexão (cliente {}): {}", clienteId, e.getClass().getSimpleName());
            throw new ExternalApiException(HttpStatus.BAD_GATEWAY, INDISPONIVEL);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExternalApiException(HttpStatus.BAD_GATEWAY, INDISPONIVEL);
        } finally {
            Arrays.fill(senha, '\0');
        }

        byte[] corpo = resposta.corpo() == null ? new byte[0] : resposta.corpo();
        if (resposta.status() == 200 && ehPdf(corpo)) {
            salvar(cache, corpo);
            return corpo;
        }
        // Só status e tipo no log: nada da nota nem do cliente (LGPD).
        log.warn("ADN DANFSe: resposta {} ({}) para o cliente {}", resposta.status(), resposta.contentType(), clienteId);
        throw new ExternalApiException(HttpStatus.BAD_GATEWAY, mensagem(resposta.status()));
    }

    private static String mensagem(int status) {
        return switch (status) {
            case 401, 403, 495, 496 -> "O Portal Nacional recusou o certificado do cliente para gerar o PDF. Confira o certificado A1.";
            case 404 -> "O Portal Nacional não encontrou o PDF desta nota. O XML continua disponível.";
            case 429 -> "O Portal Nacional pediu para aguardar. Tente de novo em alguns minutos.";
            case 200 -> "O Portal Nacional não devolveu um PDF válido. Tente de novo ou baixe o XML.";
            default -> INDISPONIVEL;
        };
    }

    static boolean ehPdf(byte[] corpo) {
        return corpo.length > 4 && corpo[0] == '%' && corpo[1] == 'P' && corpo[2] == 'D' && corpo[3] == 'F';
    }

    /** Grava em arquivo temporário e move: quem ler ao mesmo tempo nunca vê PDF pela metade. */
    private static void salvar(Path cache, byte[] corpo) throws IOException {
        Files.createDirectories(cache.getParent());
        Path tmp = Files.createTempFile(cache.getParent(), "danfse", ".tmp");
        try {
            Files.write(tmp, corpo);
            Files.move(tmp, cache, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static char[] paraChars(byte[] bytes) {
        CharBuffer cb = StandardCharsets.UTF_8.decode(ByteBuffer.wrap(bytes));
        char[] out = Arrays.copyOf(cb.array(), cb.limit());
        Arrays.fill(cb.array(), '\0');
        Arrays.fill(bytes, (byte) 0);
        return out;
    }
}
