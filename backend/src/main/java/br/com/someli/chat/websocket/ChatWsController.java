package br.com.someli.chat.websocket;

import br.com.someli.chat.dto.AtividadeRequest;
import br.com.someli.chat.dto.DigitandoRequest;
import br.com.someli.chat.dto.MarcarEntreguesRequest;
import br.com.someli.chat.service.ChatPresencaService;
import br.com.someli.chat.service.ChatService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/** Mensagens leves que o navegador manda pelo WebSocket. A autorização fica no service. */
@Controller
public class ChatWsController {

    private static final Logger log = LoggerFactory.getLogger(ChatWsController.class);

    private final ChatService chatService;
    private final ChatPresencaService presencaService;

    public ChatWsController(ChatService chatService, ChatPresencaService presencaService) {
        this.chatService = chatService;
        this.presencaService = presencaService;
    }

    @MessageMapping("/chat.digitando")
    public void digitando(@Payload DigitandoRequest req, Principal principal) {
        if (req != null && req.conversaId() != null) {
            chatService.digitando(usuarioId(principal), req.conversaId());
        }
    }

    @MessageMapping("/chat.entregue")
    public void entregue(@Payload MarcarEntreguesRequest req, Principal principal) {
        if (req != null && req.mensagemIds() != null && req.mensagemIds().size() <= 500) {
            Long id = usuarioId(principal);
            chatService.marcarEntreguesPeloSocket(id, req.mensagemIds());
        }
    }

    @MessageMapping("/presenca.atividade")
    public void atividade(@Payload AtividadeRequest req, Principal principal) {
        if (req != null) {
            presencaService.atividade(usuarioId(principal), req.ativo());
        }
    }

    @MessageExceptionHandler
    public void erro(RuntimeException e) {
        log.warn("Mensagem do chat recusada: {}", e.getClass().getSimpleName());
    }

    private static Long usuarioId(Principal principal) {
        return ((ChatPrincipal) principal).usuarioId();
    }
}
