package br.com.someli.chat.websocket;

import br.com.someli.chat.service.ChatPresencaService;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/** Online/offline a partir das conexões WebSocket. */
@Component
public class ChatSessaoListener {

    private final ChatPresencaService presencaService;

    public ChatSessaoListener(ChatPresencaService presencaService) {
        this.presencaService = presencaService;
    }

    @EventListener
    public void conectou(SessionConnectedEvent evento) {
        if (evento.getUser() instanceof ChatPrincipal p) {
            presencaService.conectou(p.usuarioId(), StompHeaderAccessor.wrap(evento.getMessage()).getSessionId());
        }
    }

    @EventListener
    public void desconectou(SessionDisconnectEvent evento) {
        if (evento.getUser() instanceof ChatPrincipal p) {
            presencaService.desconectou(p.usuarioId(), evento.getSessionId());
        }
    }
}
