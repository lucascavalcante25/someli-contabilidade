package br.com.someli.chat.dto;

import java.util.List;

/** Mudança dos checks das mensagens de quem enviou. */
public record ReciboStatusDTO(Long conversaId, List<Item> itens) {
    public record Item(Long mensagemId, String status) {
    }
}
