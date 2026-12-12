package br.com.someli.chat.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Mantém os grupos de setor em dia com o perfil de cada pessoa (ao subir e a cada 10 minutos). */
@Component
@ConditionalOnProperty(name = "app.chat.setores.ativo", havingValue = "true", matchIfMissing = true)
public class ChatSetorScheduler {

    private static final Logger log = LoggerFactory.getLogger(ChatSetorScheduler.class);

    private final ChatSetorService setorService;

    public ChatSetorScheduler(ChatSetorService setorService) {
        this.setorService = setorService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void aoSubir() {
        executar();
    }

    @Scheduled(fixedDelayString = "${app.chat.setores.intervalo-ms:600000}", initialDelayString = "${app.chat.setores.intervalo-ms:600000}")
    public void periodico() {
        executar();
    }

    private void executar() {
        try {
            int n = setorService.sincronizarTodos();
            if (n > 0) {
                log.info("Grupos de setor do chat: {} participações ajustadas", n);
            }
        } catch (RuntimeException e) {
            log.warn("Falha ao sincronizar grupos de setor do chat: {}", e.getClass().getSimpleName());
        }
    }
}
