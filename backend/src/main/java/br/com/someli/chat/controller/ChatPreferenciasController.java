package br.com.someli.chat.controller;

import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.dto.ChatPreferenciasDTO;
import br.com.someli.chat.dto.ChatPreviaLinkDTO;
import br.com.someli.chat.dto.FixarMensagemRequest;
import br.com.someli.chat.dto.PreferenciasConversaRequest;
import br.com.someli.chat.service.ChatLimpezaService;
import br.com.someli.chat.service.ChatPreferenciasService;
import br.com.someli.chat.service.ChatPreviaLinkService;
import br.com.someli.exception.RegraNegocioException;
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
import java.util.Map;

/** Silenciar, fixar, arquivar, limpar, apagar, mensagem fixada, favoritas e prévia de link. Autorização nos services. */
@RestController
@RequestMapping("/chat")
public class ChatPreferenciasController {

    static final int MAX_URL = 2048;

    private final ChatPreferenciasService preferenciasService;
    private final ChatPreviaLinkService previaLinkService;
    private final ChatLimpezaService limpezaService;

    public ChatPreferenciasController(ChatPreferenciasService preferenciasService,
                                      ChatPreviaLinkService previaLinkService,
                                      ChatLimpezaService limpezaService) {
        this.preferenciasService = preferenciasService;
        this.previaLinkService = previaLinkService;
        this.limpezaService = limpezaService;
    }

    /** Limpar conversa: esconde o histórico só para mim; a conversa continua na lista. */
    @PostMapping("/conversas/{id}/limpar")
    public ResponseEntity<Void> limpar(@PathVariable Long id) {
        limpezaService.limpar(id, false);
        return ResponseEntity.noContent().build();
    }

    /** Apagar conversa: limpa e tira da minha lista até chegar mensagem nova. Os outros continuam vendo tudo. */
    @PostMapping("/conversas/{id}/apagar")
    public ResponseEntity<Void> apagar(@PathVariable Long id) {
        limpezaService.limpar(id, true);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/conversas/{id}/preferencias")
    public ChatPreferenciasDTO preferencias(@PathVariable Long id, @Valid @RequestBody PreferenciasConversaRequest req) {
        return preferenciasService.preferencias(id, req);
    }

    @PutMapping("/conversas/{id}/mensagem-fixada")
    public ResponseEntity<Void> fixarMensagem(@PathVariable Long id, @Valid @RequestBody FixarMensagemRequest req) {
        preferenciasService.fixarMensagem(id, req.mensagemId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/mensagens/{id}/favorita")
    public Map<String, Boolean> favoritar(@PathVariable Long id) {
        return Map.of("favorita", preferenciasService.favoritar(id));
    }

    @GetMapping("/favoritas")
    public List<ChatMensagemDTO> favoritas() {
        return preferenciasService.favoritas();
    }

    @GetMapping("/favoritas/ids")
    public List<Long> idsFavoritas() {
        return preferenciasService.idsFavoritas();
    }

    @GetMapping("/previa-link")
    public ResponseEntity<ChatPreviaLinkDTO> previaLink(@RequestParam String url) {
        if (url.length() > MAX_URL) {
            throw new IllegalArgumentException("Link longo demais");
        }
        ChatPreviaLinkDTO dto = previaLinkService.previa(url);
        return dto == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(dto);
    }
}
