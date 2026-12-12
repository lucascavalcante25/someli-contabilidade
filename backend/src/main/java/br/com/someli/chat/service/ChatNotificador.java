package br.com.someli.chat.service;

import br.com.someli.chat.dto.ChatEvento;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Empurra eventos para a fila privada do usuário (/user/queue/chat). Dentro de transação, só envia
 * depois do commit: ninguém recebe uma mensagem que acabou não sendo gravada.
 */
@Component
public class ChatNotificador {

    public static final String FILA = "/queue/chat";

    private final SimpMessagingTemplate template;

    public ChatNotificador(SimpMessagingTemplate template) {
        this.template = template;
    }

    public void paraUsuario(Long usuarioId, ChatEvento evento) {
        Runnable envio = () -> template.convertAndSendToUser(String.valueOf(usuarioId), FILA, evento);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    envio.run();
                }
            });
        } else {
            envio.run();
        }
    }
}
