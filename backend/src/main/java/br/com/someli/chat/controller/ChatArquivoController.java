package br.com.someli.chat.controller;

import br.com.someli.chat.dto.ChatArquivoConversaDTO;
import br.com.someli.chat.dto.ChatArquivoDetalheDTO;
import br.com.someli.chat.service.ChatArquivoService;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Arquivo do chat (só administrador). Autorização e auditoria ficam no ChatArquivoService. */
@RestController
public class ChatArquivoController {

    private final ChatArquivoService arquivo;

    public ChatArquivoController(ChatArquivoService arquivo) {
        this.arquivo = arquivo;
    }

    @GetMapping("/admin/chat/conversas")
    public List<ChatArquivoConversaDTO> conversas(@RequestParam(required = false) String busca) {
        return arquivo.conversas(busca);
    }

    @GetMapping("/admin/chat/conversas/{id}")
    public ChatArquivoDetalheDTO detalhe(@PathVariable Long id, @RequestParam(required = false) Long antesDe) {
        return arquivo.detalhe(id, antesDe);
    }

    @GetMapping("/admin/chat/anexos/{id}")
    public ResponseEntity<Resource> baixarAnexo(@PathVariable Long id) {
        return ChatAnexoController.arquivo(arquivo.baixarAnexo(id), CacheControl.noStore());
    }

    @GetMapping("/admin/chat/historico/{id}/arquivo")
    public ResponseEntity<Resource> baixarApagado(@PathVariable Long id) {
        return ChatAnexoController.arquivo(arquivo.baixarApagado(id), CacheControl.noStore());
    }
}
