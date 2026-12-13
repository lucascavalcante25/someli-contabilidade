package br.com.someli.service;

import br.com.someli.domain.Cliente;
import br.com.someli.domain.NfeDfeEstado;
import br.com.someli.domain.NfeEntrada;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.dto.NfeEntradaDTO;
import br.com.someli.dto.NfeEntradaStatusDTO;
import br.com.someli.exception.ClienteNaoEncontradoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.ClienteCertificadoArquivoRepository;
import br.com.someli.repository.ClienteRepository;
import br.com.someli.repository.NfeDfeEstadoRepository;
import br.com.someli.repository.NfeEntradaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

/** NF-e de entrada (resumo da SEFAZ, sem ciência) na ficha do cliente. Autorização sempre aqui. */
@Service
public class NfeEntradaService {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    /** Depois de 137 ou 656 a SEFAZ exige 1 hora; consultar antes bloqueia o CNPJ por mais 1 hora. */
    private static final Set<String> ESPERA_DA_SEFAZ = Set.of("EM_DIA", "LIMITE");
    /** Depois de um erro, novo "Buscar agora" só após alguns minutos, para não repetir a recusa em sequência. */
    static final int INTERVALO_MINIMO_MINUTOS = 5;

    private final ClienteRepository clienteRepository;
    private final ClienteCertificadoArquivoRepository certificadoRepository;
    private final NfeDfeEstadoRepository estadoRepository;
    private final NfeEntradaRepository notaRepository;
    private final AuthorizationService authorizationService;
    private final AuditLogService auditLogService;
    private final NfeEntradaSyncService syncService;
    private final Clock clock;
    private final boolean agendamentoLigado;

    public NfeEntradaService(ClienteRepository clienteRepository,
                             ClienteCertificadoArquivoRepository certificadoRepository,
                             NfeDfeEstadoRepository estadoRepository,
                             NfeEntradaRepository notaRepository,
                             AuthorizationService authorizationService,
                             AuditLogService auditLogService,
                             NfeEntradaSyncService syncService,
                             Clock clock,
                             @Value("${nfe.distribuicao.agendamento-ativo:false}") boolean agendamentoLigado) {
        this.clienteRepository = clienteRepository;
        this.certificadoRepository = certificadoRepository;
        this.estadoRepository = estadoRepository;
        this.notaRepository = notaRepository;
        this.authorizationService = authorizationService;
        this.auditLogService = auditLogService;
        this.syncService = syncService;
        this.clock = clock;
        this.agendamentoLigado = agendamentoLigado;
    }

    @Transactional(readOnly = true)
    public NfeEntradaStatusDTO status(Long clienteId) {
        authorizationService.requireCompanyAccess(clienteId);
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
        return montarStatus(clienteId, estadoRepository.findByClienteId(clienteId).orElse(null));
    }

    @Transactional(readOnly = true)
    public List<NfeEntradaDTO> notas(Long clienteId, String competencia) {
        authorizationService.requireCompanyAccess(clienteId);
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_VISUALIZAR);
        if (competencia == null || !competencia.matches("\\d{4}-(0[1-9]|1[0-2])")) {
            throw new RegraNegocioException("Competência inválida");
        }
        return notaRepository.findByClienteIdAndCompetenciaOrderByDataEmissaoDescIdDesc(clienteId, competencia)
                .stream().map(NfeEntradaService::paraDTO).toList();
    }

    @Transactional
    public NfeEntradaStatusDTO alterarAtivo(Long clienteId, boolean ativo) {
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_EDITAR);
        authorizationService.requireCompanyAccess(clienteId);
        if (ativo) exigirCertificado(clienteId);
        NfeDfeEstado estado = estadoOuNovo(clienteId);
        estado.setAtivo(ativo);
        if (ativo && estado.getProximaConsulta() == null) estado.setProximaConsulta(LocalDateTime.now(clock));
        estadoRepository.save(estado);
        auditLogService.registrar(ativo ? "NFE_ENTRADA_LIGADA" : "NFE_ENTRADA_PAUSADA", "Cliente",
                String.valueOf(clienteId), null, null);
        return montarStatus(clienteId, estado);
    }

    /** Sem @Transactional: a busca grava lote a lote, e uma falha no meio não desfaz o que já entrou. */
    public NfeEntradaSyncService.Resultado sincronizarAgora(Long clienteId) {
        authorizationService.requirePermission(PermissaoCodigo.CLIENTES_EDITAR);
        authorizationService.requireCompanyAccess(clienteId);
        exigirCertificado(clienteId);
        NfeDfeEstado estado = estadoRepository.findByClienteId(clienteId).orElse(null);
        if (estado == null) {
            estado = estadoOuNovo(clienteId);
            estado.setAtivo(true);
            estadoRepository.save(estado);
        }
        LocalDateTime agora = LocalDateTime.now(clock);
        if (estado.getProximaConsulta() != null && estado.getProximaConsulta().isAfter(agora)
                && ESPERA_DA_SEFAZ.contains(estado.getUltimoStatus())) {
            String hora = estado.getProximaConsulta().format(HORA);
            if ("LIMITE".equals(estado.getUltimoStatus())) {
                throw new RegraNegocioException("A SEFAZ bloqueou novas consultas por 1 hora. Tente às " + hora + ".");
            }
            return new NfeEntradaSyncService.Resultado("EM_DIA", "Notas em dia. A SEFAZ só libera nova busca às "
                    + hora + "; antes disso ela bloqueia o CNPJ.", 0, 0);
        }
        if (estado.getUltimaConsulta() != null
                && estado.getUltimaConsulta().isAfter(agora.minusMinutes(INTERVALO_MINIMO_MINUTOS))) {
            throw new RegraNegocioException("A última busca foi há menos de " + INTERVALO_MINIMO_MINUTOS
                    + " minutos. Tente às " + estado.getUltimaConsulta().plusMinutes(INTERVALO_MINIMO_MINUTOS).format(HORA) + ".");
        }
        return syncService.sincronizar(clienteId);
    }

    private void exigirCertificado(Long clienteId) {
        if (certificadoRepository.findByClienteId(clienteId).isEmpty()) {
            throw new RegraNegocioException("Envie o certificado A1 do cliente para buscar as NF-e de entrada");
        }
    }

    private NfeDfeEstado estadoOuNovo(Long clienteId) {
        return estadoRepository.findByClienteId(clienteId).orElseGet(() -> {
            NfeDfeEstado novo = new NfeDfeEstado();
            novo.setCliente(buscarCliente(clienteId));
            return novo;
        });
    }

    private Cliente buscarCliente(Long clienteId) {
        return clienteRepository.findById(clienteId)
                .orElseThrow(() -> new ClienteNaoEncontradoException("Cliente não encontrado"));
    }

    private NfeEntradaStatusDTO montarStatus(Long clienteId, NfeDfeEstado e) {
        return new NfeEntradaStatusDTO(agendamentoLigado, certificadoRepository.findByClienteId(clienteId).isPresent(),
                e != null && e.isAtivo(), e != null ? e.getUltimaConsulta() : null,
                e != null ? e.getProximaConsulta() : null, e != null ? e.getUltimoStatus() : null,
                e != null ? e.getUltimaMensagem() : null);
    }

    static NfeEntradaDTO paraDTO(NfeEntrada n) {
        String chave = n.getChave();
        boolean valida = chave != null && chave.length() == 44;
        String serie = valida ? String.valueOf(Integer.parseInt(chave.substring(22, 25))) : null;
        String numero = valida ? String.valueOf(Long.parseLong(chave.substring(25, 34))) : null;
        return new NfeEntradaDTO(n.getId(), chave, numero, serie, n.getCnpjEmitente(), n.getNomeEmitente(),
                n.getDataEmissao(), n.getValorTotal(), n.getSituacao());
    }
}
