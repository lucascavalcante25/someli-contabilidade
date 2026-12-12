package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.ClienteCertificadoArquivo;
import br.com.someli.domain.NfseSyncEstado;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.dto.NfseAdnStatusDTO;
import br.com.someli.exception.ClienteNaoEncontradoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.integration.CertificadoA1Reader;
import br.com.someli.repository.ClienteCertificadoArquivoRepository;
import br.com.someli.repository.ClienteRepository;
import br.com.someli.repository.NfseSyncEstadoRepository;
import br.com.someli.repository.NotaFiscalImportRepository;
import br.com.someli.security.CertificadoCrypto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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
import java.util.Locale;

/**
 * Busca automática de NFS-e no ADN: guarda do certificado A1, ligar/pausar e busca manual.
 * Autorização sempre aqui (permissão + alçada sobre o cliente), antes de qualquer leitura de arquivo.
 */
@Service
public class NfseAdnService {

    static final long TAMANHO_MAXIMO = 100 * 1024;
    static final int INTERVALO_MINIMO_MINUTOS = 5;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ClienteRepository clienteRepository;
    private final ClienteCertificadoArquivoRepository certificadoRepository;
    private final NfseSyncEstadoRepository estadoRepository;
    private final NotaFiscalImportRepository notaRepository;
    private final AuthorizationService authorizationService;
    private final AuditLogService auditLogService;
    private final NfseAdnSyncService syncService;
    private final EscritorioCertificadoService escritorioService;
    private final CertificadoCrypto crypto;
    private final Clock clock;
    private final boolean agendamentoLigado;

    @Autowired
    public NfseAdnService(ClienteRepository clienteRepository,
                          ClienteCertificadoArquivoRepository certificadoRepository,
                          NfseSyncEstadoRepository estadoRepository,
                          NotaFiscalImportRepository notaRepository,
                          AuthorizationService authorizationService,
                          AuditLogService auditLogService,
                          NfseAdnSyncService syncService,
                          EscritorioCertificadoService escritorioService,
                          CertificadoCrypto crypto,
                          Clock clock,
                          @Value("${nfse.adn.agendamento-ativo:false}") boolean agendamentoLigado) {
        this.clienteRepository = clienteRepository;
        this.certificadoRepository = certificadoRepository;
        this.estadoRepository = estadoRepository;
        this.notaRepository = notaRepository;
        this.authorizationService = authorizationService;
        this.auditLogService = auditLogService;
        this.syncService = syncService;
        this.escritorioService = escritorioService;
        this.crypto = crypto;
        this.clock = clock;
        this.agendamentoLigado = agendamentoLigado;
    }

    @Transactional(readOnly = true)
    public NfseAdnStatusDTO status(Long clienteId) {
        authorizationService.requireCompanyAccess(clienteId);
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
        return montarStatus(clienteId);
    }

    @Transactional
    public NfseAdnStatusDTO salvarCertificado(Long clienteId, MultipartFile arquivo, String senha) throws IOException {
        authorizationService.requirePermission(PermissaoCodigo.CERTIFICADO_A1_GERENCIAR);
        authorizationService.requireCompanyAccess(clienteId);
        if (!crypto.configurado()) {
            throw new RegraNegocioException("Guarda de certificados desligada: configure CERTIFICADO_CHAVE_MESTRA no servidor");
        }
        validarArquivoCertificado(arquivo);
        if (senha == null || senha.isBlank() || senha.length() > 200) {
            throw new RegraNegocioException("Informe a senha do certificado");
        }
        Cliente cliente = buscarCliente(clienteId);
        String cnpjCliente = cliente.getCnpj() != null ? cliente.getCnpj().replaceAll("\\D", "") : "";
        if (cnpjCliente.length() != 14) {
            throw new RegraNegocioException("O cliente precisa ter CNPJ cadastrado para usar certificado A1");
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
        if (info.cnpj() == null || !info.cnpj().substring(0, 8).equals(cnpjCliente.substring(0, 8))) {
            throw new RegraNegocioException("O certificado é de outro CNPJ. Envie o certificado A1 do próprio cliente (mesma raiz de CNPJ).");
        }

        ClienteCertificadoArquivo cert = certificadoRepository.findByClienteId(clienteId).orElseGet(ClienteCertificadoArquivo::new);
        boolean substituicao = cert.getId() != null;
        cert.setCliente(cliente);
        cert.setPfxCifrado(crypto.cifrar(pfx, NfseAdnSyncService.contexto(clienteId)));
        cert.setSenhaCifrada(crypto.cifrar(senha.getBytes(StandardCharsets.UTF_8), NfseAdnSyncService.contexto(clienteId)));
        cert.setCnpjCertificado(info.cnpj());
        cert.setTitular(info.titular() != null && info.titular().length() > 200 ? info.titular().substring(0, 200) : info.titular());
        cert.setValidoAte(info.validoAte());
        cert.setEnviadoEm(LocalDateTime.now(clock));
        certificadoRepository.save(cert);

        cliente.setCertificadoTipo("A1");
        cliente.setCertificadoVencimento(info.validoAte());
        clienteRepository.save(cliente);

        NfseSyncEstado estado = estadoRepository.findByClienteId(clienteId).orElseGet(() -> {
            NfseSyncEstado novo = new NfseSyncEstado();
            novo.setCliente(cliente);
            return novo;
        });
        estado.setAtivo(true);
        estado.setModoBusca(NfseSyncEstado.MODO_CERTIFICADO_CLIENTE);
        estado.setProximaConsulta(LocalDateTime.now(clock));
        estadoRepository.save(estado);

        auditLogService.registrar(substituicao ? "CERTIFICADO_A1_SUBSTITUIDO" : "CERTIFICADO_A1_ENVIADO", "Cliente",
                String.valueOf(clienteId), null, "titular=" + info.titular() + "; validoAte=" + info.validoAte());
        return montarStatus(clienteId, cert, estado);
    }

    @Transactional
    public NfseAdnStatusDTO removerCertificado(Long clienteId) {
        authorizationService.requirePermission(PermissaoCodigo.CERTIFICADO_A1_GERENCIAR);
        authorizationService.requireCompanyAccess(clienteId);
        certificadoRepository.findByClienteId(clienteId).ifPresent(certificadoRepository::delete);
        estadoRepository.findByClienteId(clienteId).filter(e -> !e.porProcuracao()).ifPresent(e -> {
            e.setAtivo(false);
            estadoRepository.save(e);
        });
        auditLogService.registrar("CERTIFICADO_A1_REMOVIDO", "Cliente", String.valueOf(clienteId), null, null);
        return montarStatus(clienteId);
    }

    @Transactional
    public NfseAdnStatusDTO alterarAtivo(Long clienteId, boolean ativo) {
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_EDITAR);
        authorizationService.requireCompanyAccess(clienteId);
        NfseSyncEstado estado = estadoRepository.findByClienteId(clienteId).orElseGet(() -> {
            NfseSyncEstado novo = new NfseSyncEstado();
            novo.setCliente(buscarCliente(clienteId));
            return novo;
        });
        if (ativo) exigirCertificadoDoModo(clienteId, estado.porProcuracao());
        estado.setAtivo(ativo);
        if (ativo && estado.getProximaConsulta() == null) estado.setProximaConsulta(LocalDateTime.now(clock));
        estadoRepository.save(estado);
        auditLogService.registrar(ativo ? "NFSE_ADN_LIGADA" : "NFSE_ADN_PAUSADA", "Cliente", String.valueOf(clienteId), null, null);
        return montarStatus(clienteId);
    }

    /** Sem @Transactional: a busca grava lote a lote, e uma falha no meio não desfaz o que já entrou. */
    public NfseAdnSyncService.Resultado sincronizarAgora(Long clienteId) {
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_EDITAR);
        authorizationService.requireCompanyAccess(clienteId);
        NfseSyncEstado estado = estadoRepository.findByClienteId(clienteId)
                .orElseThrow(() -> new RegraNegocioException("Envie o certificado A1 do cliente ou use a procuração para buscar as notas"));
        exigirCertificadoDoModo(clienteId, estado.porProcuracao());
        LocalDateTime agora = LocalDateTime.now(clock);
        if ("LIMITE".equals(estado.getUltimoStatus()) && estado.getProximaConsulta() != null
                && estado.getProximaConsulta().isAfter(agora)) {
            throw new RegraNegocioException("O Portal Nacional pediu para aguardar. Tente às "
                    + estado.getProximaConsulta().format(HORA) + ".");
        }
        if (estado.getUltimaConsulta() != null
                && estado.getUltimaConsulta().isAfter(agora.minusMinutes(INTERVALO_MINIMO_MINUTOS))) {
            String liberada = estado.getUltimaConsulta().plusMinutes(INTERVALO_MINIMO_MINUTOS).format(HORA);
            if ("EM_DIA".equals(estado.getUltimoStatus())) {
                // A busca é por NSU e já traz todos os meses: repetir logo depois não traria nada novo.
                return new NfseAdnSyncService.Resultado("EM_DIA", "Notas em dia: a busca das "
                        + estado.getUltimaConsulta().format(HORA) + " já trouxe as notas novas de todos os meses."
                        + " Nova busca liberada às " + liberada + ".", 0, 0);
            }
            throw new RegraNegocioException("A última busca foi há menos de " + INTERVALO_MINIMO_MINUTOS
                    + " minutos. Tente às " + estado.getUltimaConsulta().plusMinutes(INTERVALO_MINIMO_MINUTOS).format(HORA) + ".");
        }
        return syncService.sincronizar(clienteId);
    }

    /**
     * Escolhe como buscar as notas do cliente: com o A1 do próprio cliente ou por procuração, com o certificado do
     * escritório. Na procuração não há checagem de raiz de CNPJ: quem autoriza é a procuração no Portal da Receita.
     */
    @Transactional
    public NfseAdnStatusDTO alterarModo(Long clienteId, String modo) {
        authorizationService.requirePermission(PermissaoCodigo.CERTIFICADO_A1_GERENCIAR);
        authorizationService.requireCompanyAccess(clienteId);
        boolean procuracao = NfseSyncEstado.MODO_PROCURACAO.equals(modo);
        if (!procuracao && !NfseSyncEstado.MODO_CERTIFICADO_CLIENTE.equals(modo)) {
            throw new RegraNegocioException("Modo de busca inválido");
        }
        Cliente cliente = buscarCliente(clienteId);
        if (procuracao) {
            if (escritorioService.carregar().isEmpty()) {
                throw new RegraNegocioException("Cadastre o certificado do escritório em Configurações antes de usar a procuração");
            }
            String cnpj = cliente.getCnpj() != null ? cliente.getCnpj().replaceAll("[^0-9]", "") : "";
            if (cnpj.length() != 14) {
                throw new RegraNegocioException("O cliente precisa ter CNPJ cadastrado para buscar as notas por procuração");
            }
        }
        NfseSyncEstado estado = estadoRepository.findByClienteId(clienteId).orElseGet(() -> {
            NfseSyncEstado novo = new NfseSyncEstado();
            novo.setCliente(cliente);
            return novo;
        });
        estado.setModoBusca(modo);
        if (procuracao) {
            estado.setAtivo(true);
            estado.setProximaConsulta(LocalDateTime.now(clock));
        } else {
            estado.setAtivo(certificadoRepository.findByClienteId(clienteId).isPresent());
        }
        estadoRepository.save(estado);
        auditLogService.registrar(procuracao ? "NFSE_ADN_MODO_PROCURACAO" : "NFSE_ADN_MODO_CERTIFICADO_CLIENTE",
                "Cliente", String.valueOf(clienteId), null, null);
        return montarStatus(clienteId, certificadoRepository.findByClienteId(clienteId).orElse(null), estado);
    }

    private void exigirCertificadoDoModo(Long clienteId, boolean procuracao) {
        if (procuracao) {
            if (escritorioService.carregar().isEmpty()) {
                throw new RegraNegocioException("Cadastre o certificado do escritório em Configurações para buscar por procuração");
            }
        } else if (certificadoRepository.findByClienteId(clienteId).isEmpty()) {
            throw new RegraNegocioException("Envie o certificado A1 do cliente ou use a procuração para buscar as notas");
        }
    }

    static void validarArquivoCertificado(MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new RegraNegocioException("Selecione o arquivo do certificado (.pfx ou .p12)");
        }
        if (arquivo.getSize() > TAMANHO_MAXIMO) {
            throw new RegraNegocioException("Arquivo grande demais para um certificado A1 (máximo 100 KB)");
        }
        String nome = arquivo.getOriginalFilename() != null ? arquivo.getOriginalFilename().toLowerCase(Locale.ROOT) : "";
        if (!nome.endsWith(".pfx") && !nome.endsWith(".p12")) {
            throw new RegraNegocioException("Envie o certificado A1 em arquivo .pfx ou .p12");
        }
    }

    private Cliente buscarCliente(Long clienteId) {
        return clienteRepository.findById(clienteId)
                .orElseThrow(() -> new ClienteNaoEncontradoException("Cliente não encontrado"));
    }

    private NfseAdnStatusDTO montarStatus(Long clienteId) {
        return montarStatus(clienteId,
                certificadoRepository.findByClienteId(clienteId).orElse(null),
                estadoRepository.findByClienteId(clienteId).orElse(null));
    }

    private NfseAdnStatusDTO montarStatus(Long clienteId, ClienteCertificadoArquivo c, NfseSyncEstado estado) {
        NfseAdnStatusDTO.Certificado certificado = c == null ? null
                : new NfseAdnStatusDTO.Certificado(c.getCnpjCertificado(), c.getTitular(), c.getValidoAte(),
                        c.getValidoAte() != null && c.getValidoAte().isBefore(LocalDate.now(clock)), c.getEnviadoEm());
        long notas = notaRepository.countByClienteIdAndOrigem(clienteId, NfseAdnSyncService.ORIGEM_ADN);
        return new NfseAdnStatusDTO(
                crypto.configurado(),
                agendamentoLigado,
                certificado,
                estado != null && estado.isAtivo(),
                estado != null ? estado.getUltimoNsu() : null,
                estado != null ? estado.getUltimaConsulta() : null,
                estado != null ? estado.getProximaConsulta() : null,
                estado != null ? estado.getUltimoStatus() : null,
                estado != null ? estado.getUltimaMensagem() : null,
                notas,
                estado != null ? estado.getModoBusca() : NfseSyncEstado.MODO_CERTIFICADO_CLIENTE,
                escritorioService.resumo(escritorioService.carregar().orElse(null)));
    }
}
