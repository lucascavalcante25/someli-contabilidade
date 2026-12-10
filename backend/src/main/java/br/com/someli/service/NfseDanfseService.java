package br.com.someli.service;

import br.com.someli.domain.ClienteCertificadoArquivo;
import br.com.someli.domain.NotaFiscalImport;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.exception.ClienteDocumentoNaoEncontradoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.integration.AdnNfseClient;
import br.com.someli.integration.AdnNfseClient.AdnArquivo;
import br.com.someli.integration.CertificadoA1Reader;
import br.com.someli.integration.DanfseGerador;
import br.com.someli.repository.ClienteCertificadoArquivoRepository;
import br.com.someli.repository.NotaFiscalImportRepository;
import br.com.someli.security.CertificadoCrypto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * Se o Portal falhar (é instável: 503 frequente) ou não houver certificado, gera o DANFSe a partir do XML.
 * Sem @Transactional: a chamada ao Portal pode demorar e não deve segurar conexão do banco.
 */
@Service
public class NfseDanfseService {

    /** origem: PORTAL (PDF oficial do Portal Nacional) ou SISTEMA (gerado a partir do XML). */
    public record Pdf(String nome, byte[] conteudo, String origem) {
    }

    /** Depois de uma falha do Portal, gera direto do XML por este tempo (o Portal costuma ficar fora em blocos). */
    static final long PAUSA_APOS_FALHA_MS = 10 * 60 * 1000L;
    private static volatile long portalFalhouEm = 0;

    static void limparFalhaDoPortal() {
        portalFalhouEm = 0;
    }

    private static final Logger log = LoggerFactory.getLogger(NfseDanfseService.class);
    private static final String PASTA = "nfse-pdf";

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
        boolean chaveValida = chave != null && chave.matches("\\d{44,60}");

        byte[] conteudo = null;
        String origem = "PORTAL";
        if (chaveValida) {
            Path cache = documentoService.arquivoInterno(clienteId, PASTA, chave + ".pdf");
            conteudo = Files.isRegularFile(cache) ? Files.readAllBytes(cache) : tentarPortal(clienteId, chave, cache);
        }
        if (conteudo == null) {
            origem = "SISTEMA";
            Path xml = documentoService.arquivoNoDisco(nota.getDocumento())
                    .orElseThrow(() -> new ClienteDocumentoNaoEncontradoException("O XML desta nota não está guardado"));
            conteudo = DanfseGerador.gerar(Files.readAllBytes(xml), "CANCELADA".equals(nota.getStatusParse()));
        }

        if (download) {
            auditLogService.registrar("BAIXAR_PDF_NFSE", "Cliente", clienteId.toString(), null,
                    "Nota " + Objects.toString(nota.getNumero(), "?") + " (id " + notaId + ")");
        }
        String numero = nota.getNumero() != null && nota.getNumero().matches("\\d{1,20}") ? nota.getNumero() + "_" : "";
        String sufixo = chaveValida ? chave : "id" + notaId;
        return new Pdf("NFSe_" + numero + sufixo + ".pdf", conteudo, origem);
    }

    /** PDF oficial do Portal; null quando não há certificado utilizável ou o Portal não entrega um PDF. */
    private byte[] tentarPortal(Long clienteId, String chave, Path cache) throws IOException {
        if (System.currentTimeMillis() - portalFalhouEm < PAUSA_APOS_FALHA_MS) {
            return null;
        }
        ClienteCertificadoArquivo cert = certificadoRepository.findByClienteId(clienteId).orElse(null);
        if (cert == null) {
            return null;
        }
        String contexto = NfseAdnSyncService.contexto(clienteId);
        byte[] pfx;
        char[] senha;
        try {
            pfx = crypto.decifrar(cert.getPfxCifrado(), contexto);
            senha = paraChars(crypto.decifrar(cert.getSenhaCifrada(), contexto));
        } catch (IllegalStateException e) {
            log.warn("ADN DANFSe: certificado do cliente {} não abre com a chave mestra atual", clienteId);
            return null;
        }

        AdnArquivo resposta;
        try {
            KeyStore ks = CertificadoA1Reader.abrir(pfx, senha);
            resposta = adnClient.baixarDanfse(ks, senha, chave);
        } catch (IOException | RuntimeException e) {
            log.warn("ADN DANFSe: falha de conexão (cliente {}): {}", clienteId, e.getClass().getSimpleName());
            portalFalhouEm = System.currentTimeMillis();
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            Arrays.fill(senha, '\0');
        }

        byte[] corpo = resposta.corpo() == null ? new byte[0] : resposta.corpo();
        if (resposta.status() == 200 && ehPdf(corpo)) {
            salvar(cache, corpo);
            return corpo;
        }
        // Só status e tipo no log: nada da nota nem do cliente (LGPD).
        log.warn("ADN DANFSe: resposta {} ({}) para o cliente {}; PDF gerado a partir do XML",
                resposta.status(), resposta.contentType(), clienteId);
        portalFalhouEm = System.currentTimeMillis();
        return null;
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
