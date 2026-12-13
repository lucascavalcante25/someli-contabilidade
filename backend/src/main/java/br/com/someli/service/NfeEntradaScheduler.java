package br.com.someli.service;

import br.com.someli.repository.NfeDfeEstadoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * De hora em hora, busca as NF-e de entrada dos clientes com a busca ligada e espera vencida.
 * Desligado por padrão: NFE_DISTRIBUICAO_AGENDAMENTO=true liga em produção.
 */
@Component
public class NfeEntradaScheduler {

    private static final Logger log = LoggerFactory.getLogger(NfeEntradaScheduler.class);

    private final NfeDfeEstadoRepository estadoRepository;
    private final NfeEntradaSyncService syncService;
    private final Clock clock;
    private final boolean ligado;

    public NfeEntradaScheduler(NfeDfeEstadoRepository estadoRepository, NfeEntradaSyncService syncService, Clock clock,
                               @Value("${nfe.distribuicao.agendamento-ativo:false}") boolean ligado) {
        this.estadoRepository = estadoRepository;
        this.syncService = syncService;
        this.clock = clock;
        this.ligado = ligado;
    }

    @Scheduled(cron = "${nfe.distribuicao.cron:0 37 * * * *}")
    public void executar() {
        if (!ligado) return;
        List<Long> clientes = estadoRepository.findClienteIdsParaConsultar(LocalDateTime.now(clock));
        int novas = 0;
        for (Long clienteId : clientes) {
            try {
                novas += syncService.sincronizar(clienteId).novas();
            } catch (Exception e) {
                log.warn("Job NF-e entrada: cliente {} falhou ({})", clienteId, e.getClass().getSimpleName());
            }
        }
        if (!clientes.isEmpty()) {
            log.info("Job NF-e entrada: {} cliente(s) consultado(s), {} nota(s) nova(s)", clientes.size(), novas);
        }
    }
}
