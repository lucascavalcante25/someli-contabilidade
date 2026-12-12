package br.com.someli.service;

import br.com.someli.domain.EscritorioCertificado;
import br.com.someli.domain.NfseSyncEstado;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.dto.EscritorioCertificadoDTO;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.integration.CertificadoA1Reader;
import br.com.someli.repository.EscritorioCertificadoRepository;
import br.com.someli.repository.NfseSyncEstadoRepository;
import br.com.someli.security.CertificadoCrypto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Optional;

/**
 * Certificado do escritório (e-CPF da contadora ou e-CNPJ do escritório) para buscar no ADN as NFS-e dos
 * clientes que deram procuração eletrônica. Linha única, cifrada com contexto próprio ("escritorio").
 * Toda operação exige CERTIFICADO_A1_GERENCIAR; não é recurso de um cliente, então não há alçada.
 */
@Service
public class EscritorioCertificadoService {

    public static final String CONTEXTO = "escritorio";
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final EscritorioCertificadoRepository repository;
    private final NfseSyncEstadoRepository estadoRepository;
    private final AuthorizationService authorizationService;
    private final AuditLogService auditLogService;
    private final CertificadoCrypto crypto;
    private final Clock clock;

    public EscritorioCertificadoService(EscritorioCertificadoRepository repository,
                                        NfseSyncEstadoRepository estadoRepository,
                                        AuthorizationService authorizationService,
                                        AuditLogService auditLogService,
                                        CertificadoCrypto crypto,
                                        Clock clock) {
        this.repository = repository;
        this.estadoRepository = estadoRepository;
        this.authorizationService = authorizationService;
        this.auditLogService = auditLogService;
        this.crypto = crypto;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public EscritorioCertificadoDTO status() {
        authorizationService.requirePermission(PermissaoCodigo.CERTIFICADO_A1_GERENCIAR);
        return montar(repository.findById(EscritorioCertificado.ID_UNICO).orElse(null));
    }

    @Transactional
    public EscritorioCertificadoDTO salvar(MultipartFile arquivo, String senha) throws IOException {
        authorizationService.requirePermission(PermissaoCodigo.CERTIFICADO_A1_GERENCIAR);
        if (!crypto.configurado()) {
            throw new RegraNegocioException("Guarda de certificados desligada: configure CERTIFICADO_CHAVE_MESTRA no servidor");
        }
        NfseAdnService.validarArquivoCertificado(arquivo);
        if (senha == null || senha.isBlank() || senha.length() > 200) {
            throw new RegraNegocioException("Informe a senha do certificado");
        }
        byte[] pfx = arquivo.getBytes();
        char[] senhaChars = senha.toCharArray();
        CertificadoA1Reader.Info info;
        try {
            info = CertificadoA1Reader.ler(pfx, senhaChars);
        } finally {
            Arrays.fill(senhaChars, '\0');
        }
        if (info.vencido()) {
            throw new RegraNegocioException("Certificado vencido em " + info.validoAte().format(DATA) + ". Envie o certificado renovado.");
        }
        String tipo;
        String documento;
        if (info.cnpj() != null) {
            tipo = EscritorioCertificado.E_CNPJ;
            documento = info.cnpj();
        } else if (info.cpf() != null) {
            tipo = EscritorioCertificado.E_CPF;
            documento = info.cpf();
        } else {
            throw new RegraNegocioException("Não foi possível ler o CPF ou o CNPJ do certificado. Envie um e-CPF ou e-CNPJ A1 ICP-Brasil.");
        }

        Optional<EscritorioCertificado> existente = repository.findById(EscritorioCertificado.ID_UNICO);
        EscritorioCertificado c = existente.orElseGet(EscritorioCertificado::new);
        c.setId(EscritorioCertificado.ID_UNICO);
        c.setPfxCifrado(crypto.cifrar(pfx, CONTEXTO));
        c.setSenhaCifrada(crypto.cifrar(senha.getBytes(StandardCharsets.UTF_8), CONTEXTO));
        c.setTipo(tipo);
        c.setDocumento(documento);
        c.setTitular(info.titular() != null && info.titular().length() > 200 ? info.titular().substring(0, 200) : info.titular());
        c.setValidoAte(info.validoAte());
        c.setEnviadoPorId(authorizationService.currentUser().getId());
        c.setEnviadoEm(LocalDateTime.now(clock));
        repository.save(c);

        auditLogService.registrar(existente.isPresent() ? "CERTIFICADO_ESCRITORIO_SUBSTITUIDO" : "CERTIFICADO_ESCRITORIO_ENVIADO",
                "Escritorio", "1", null, "tipo=" + tipo + "; titular=" + c.getTitular() + "; validoAte=" + info.validoAte());
        return montar(c);
    }

    @Transactional
    public EscritorioCertificadoDTO remover() {
        authorizationService.requirePermission(PermissaoCodigo.CERTIFICADO_A1_GERENCIAR);
        if (repository.existsById(EscritorioCertificado.ID_UNICO)) {
            repository.deleteById(EscritorioCertificado.ID_UNICO);
        }
        auditLogService.registrar("CERTIFICADO_ESCRITORIO_REMOVIDO", "Escritorio", "1", null, null);
        return montar(null);
    }

    /** Uso interno (busca e situação na ficha do cliente): sem autorização própria, quem chama já autorizou. */
    @Transactional(readOnly = true)
    public Optional<EscritorioCertificado> carregar() {
        return repository.findById(EscritorioCertificado.ID_UNICO);
    }

    /** Resumo sem segredo: tipo, documento mascarado, titular e validade. */
    public EscritorioCertificadoDTO.Certificado resumo(EscritorioCertificado c) {
        if (c == null) return null;
        return new EscritorioCertificadoDTO.Certificado(c.getTipo(), mascarar(c), c.getTitular(), c.getValidoAte(),
                c.getValidoAte() != null && c.getValidoAte().isBefore(LocalDate.now(clock)), c.getEnviadoEm());
    }

    private EscritorioCertificadoDTO montar(EscritorioCertificado c) {
        return new EscritorioCertificadoDTO(crypto.configurado(), resumo(c),
                estadoRepository.countByModoBusca(NfseSyncEstado.MODO_PROCURACAO));
    }

    /** CNPJ do escritório é público e sai formatado; CPF da pessoa sai mascarado (LGPD). */
    static String mascarar(EscritorioCertificado c) {
        String d = c.getDocumento();
        if (d == null) return null;
        if (d.length() == 14) {
            return d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8) + "/" + d.substring(8, 12) + "-" + d.substring(12);
        }
        if (d.length() == 11) {
            return "***." + d.substring(3, 6) + "." + d.substring(6, 9) + "-**";
        }
        return null;
    }
}
