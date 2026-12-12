package br.com.someli.chat.controller;

import br.com.someli.chat.dto.AdicionarParticipantesRequest;
import br.com.someli.chat.dto.ChatConversaDTO;
import br.com.someli.chat.dto.CriarGrupoRequest;
import br.com.someli.chat.dto.RenomearGrupoRequest;
import br.com.someli.chat.service.ChatGrupoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Grupos do chat. Só traduz HTTP: autorização e regras ficam no ChatGrupoService. */
@RestController
@RequestMapping("/chat/grupos")
public class ChatGrupoController {

    private final ChatGrupoService grupos;

    public ChatGrupoController(ChatGrupoService grupos) {
        this.grupos = grupos;
    }

    @PostMapping
    public ChatConversaDTO criar(@Valid @RequestBody CriarGrupoRequest req) {
        return grupos.criar(req);
    }

    @PutMapping("/{id}")
    public ChatConversaDTO renomear(@PathVariable Long id, @Valid @RequestBody RenomearGrupoRequest req) {
        return grupos.renomear(id, req.nome());
    }

    @PostMapping("/{id}/participantes")
    public ChatConversaDTO adicionar(@PathVariable Long id, @Valid @RequestBody AdicionarParticipantesRequest req) {
        return grupos.adicionar(id, req.usuarioIds());
    }

    @DeleteMapping("/{id}/participantes/{usuarioId}")
    public ChatConversaDTO remover(@PathVariable Long id, @PathVariable Long usuarioId) {
        return grupos.remover(id, usuarioId);
    }

    @PostMapping("/{id}/sair")
    public ResponseEntity<Void> sair(@PathVariable Long id) {
        grupos.sair(id);
        return ResponseEntity.noContent().build();
    }
}
