package br.com.someli.chat.controller;

import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.dto.EditarMensagemRequest;
import br.com.someli.chat.dto.EncaminharRequest;
import br.com.someli.chat.dto.ReagirRequest;
import br.com.someli.chat.service.ChatMensagemAcoesService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Ações sobre uma mensagem. Só traduz HTTP: autorização e regras ficam no ChatMensagemAcoesService. */
@RestController
@RequestMapping("/chat/mensagens/{id}")
public class ChatMensagemController {

    private final ChatMensagemAcoesService acoes;

    public ChatMensagemController(ChatMensagemAcoesService acoes) {
        this.acoes = acoes;
    }

    @PostMapping("/reacoes")
    public ChatMensagemDTO reagir(@PathVariable Long id, @Valid @RequestBody ReagirRequest req) {
        return acoes.reagir(id, req.emoji());
    }

    @PutMapping
    public ChatMensagemDTO editar(@PathVariable Long id, @Valid @RequestBody EditarMensagemRequest req) {
        return acoes.editar(id, req.texto());
    }

    @DeleteMapping
    public ChatMensagemDTO apagar(@PathVariable Long id) {
        return acoes.apagar(id);
    }

    @PostMapping("/encaminhar")
    public List<ChatMensagemDTO> encaminhar(@PathVariable Long id, @Valid @RequestBody EncaminharRequest req) {
        return acoes.encaminhar(id, req.conversaIds());
    }
}
