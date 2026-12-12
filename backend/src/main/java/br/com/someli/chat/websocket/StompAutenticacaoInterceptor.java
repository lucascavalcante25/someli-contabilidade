package br.com.someli.chat.websocket;

import br.com.someli.chat.service.ChatAcesso;
import br.com.someli.domain.Usuario;
import br.com.someli.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.security.Principal;

/**
 * Autentica o WebSocket no frame CONNECT com o mesmo JWT do sistema (cabeçalho Authorization) e
 * restringe destinos: só a própria fila (/user/queue/**) para assinar e /app/** para enviar.
 * O token nunca vai na URL, para não aparecer em log de proxy.
 */
@Component
public class StompAutenticacaoInterceptor implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(StompAutenticacaoInterceptor.class);

    private final JwtService jwtService;
    private final ChatAcesso acesso;

    public StompAutenticacaoInterceptor(JwtService jwtService, ChatAcesso acesso) {
        this.jwtService = jwtService;
        this.acesso = acesso;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor acc = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (acc == null || acc.getCommand() == null) {
            return message;
        }
        StompCommand cmd = acc.getCommand();
        switch (cmd) {
            case CONNECT, STOMP -> acc.setUser(autenticar(acc.getFirstNativeHeader("Authorization")));
            case SUBSCRIBE -> {
                exigirUsuario(acc.getUser());
                String destino = acc.getDestination();
                if (destino == null || !destino.startsWith("/user/queue/")) {
                    throw new MessageDeliveryException("Destino não permitido");
                }
            }
            case SEND -> {
                exigirUsuario(acc.getUser());
                String destino = acc.getDestination();
                if (destino == null || !destino.startsWith("/app/")) {
                    throw new MessageDeliveryException("Destino não permitido");
                }
            }
            default -> {
                // DISCONNECT, ACK etc. não precisam de checagem extra.
            }
        }
        return message;
    }

    private Principal autenticar(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new MessageDeliveryException("Não autenticado");
        }
        String token = authorization.substring(7).trim();
        if (!jwtService.tokenValido(token)) {
            throw new MessageDeliveryException("Sessão expirada");
        }
        try {
            Usuario u = acesso.usuarioPorCpf(jwtService.extrairCpf(token));
            return new ChatPrincipal(u.getId());
        } catch (RuntimeException e) {
            // Sem CPF nem token no log (LGPD).
            log.warn("Conexão do chat recusada: {}", e.getClass().getSimpleName());
            throw new MessageDeliveryException("Acesso negado ao chat");
        }
    }

    private static void exigirUsuario(Principal user) {
        if (!(user instanceof ChatPrincipal)) {
            throw new MessageDeliveryException("Não autenticado");
        }
    }
}
