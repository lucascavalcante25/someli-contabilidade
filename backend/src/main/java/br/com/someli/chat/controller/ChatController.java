package br.com.someli.chat.controller;

import br.com.someli.chat.dto.AbrirDiretaRequest;
import br.com.someli.chat.dto.AtualizarPresencaRequest;
import br.com.someli.chat.dto.ChatConversaDTO;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.dto.ChatUsuarioDTO;
import br.com.someli.chat.dto.EnviarMensagemRequest;
import br.com.someli.chat.dto.MarcarEntreguesRequest;
import br.com.someli.chat.dto.MarcarLidaRequest;
import br.com.someli.chat.dto.MinhaPresencaDTO;
import br.com.someli.chat.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Chat interno. Só traduz HTTP: autorização e regras ficam no ChatService. */
@RestController
@RequestMapping("/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping("/usuarios")
    public List<ChatUsuarioDTO> usuarios() {
        return chatService.listarUsuarios();
    }

    @GetMapping("/presenca/me")
    public MinhaPresencaDTO minhaPresenca() {
        return chatService.minhaPresenca();
    }

    @PutMapping("/presenca/me")
    public MinhaPresencaDTO atualizarPresenca(@Valid @RequestBody AtualizarPresencaRequest req) {
        return chatService.atualizarMinhaPresenca(req);
    }

    @GetMapping("/conversas")
    public List<ChatConversaDTO> conversas() {
        return chatService.listarConversas();
    }

    @PostMapping("/conversas/diretas")
    public ChatConversaDTO abrirDireta(@Valid @RequestBody AbrirDiretaRequest req) {
        return chatService.abrirDireta(req.usuarioId());
    }

    @GetMapping("/conversas/{id}/mensagens")
    public List<ChatMensagemDTO> mensagens(@PathVariable Long id,
                                           @RequestParam(required = false) Long antesDe,
                                           @RequestParam(required = false) Long depoisDe,
                                           @RequestParam(required = false) Integer limite,
                                           @RequestParam(required = false) Long aoRedorDe) {
        if (aoRedorDe != null) {
            return chatService.historicoAoRedor(id, aoRedorDe);
        }
        return chatService.historico(id, antesDe, depoisDe, limite);
    }

    @GetMapping("/busca")
    public List<ChatMensagemDTO> buscar(@RequestParam String q, @RequestParam(required = false) Long conversaId) {
        return chatService.buscar(q, conversaId);
    }

    /** "Conversas" da ficha do cliente. Alçada e participação conferidas no service. */
    @GetMapping("/clientes/{clienteId}/mensagens")
    public List<ChatMensagemDTO> conversasDoCliente(@PathVariable Long clienteId) {
        return chatService.mensagensDoCliente(clienteId);
    }

    @PostMapping("/conversas/{id}/mensagens")
    public ChatMensagemDTO enviar(@PathVariable Long id, @Valid @RequestBody EnviarMensagemRequest req) {
        return chatService.enviar(id, req);
    }

    @PostMapping("/conversas/{id}/leitura")
    public ResponseEntity<Void> marcarLida(@PathVariable Long id, @Valid @RequestBody MarcarLidaRequest req) {
        chatService.marcarLida(id, req.ateMensagemId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mensagens/entregues")
    public ResponseEntity<Void> marcarEntregues(@Valid @RequestBody MarcarEntreguesRequest req) {
        chatService.marcarEntreguesDoAtual(req.mensagemIds());
        return ResponseEntity.noContent().build();
    }
}
