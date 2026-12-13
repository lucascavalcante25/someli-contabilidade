package br.com.someli.chat.dto;

import java.time.Instant;
import java.util.List;

public record ChatConversaDTO(Long id, String tipo, String nome, String setor, boolean temFoto,
                              List<ChatParticipanteDTO> participantes, ChatMensagemDTO ultimaMensagem,
                              long naoLidas, Long primeiraNaoLidaId, Instant silenciadoAte,
                              Instant ultimaMensagemEm, boolean fixada, boolean arquivada,
                              ChatRespostaDTO mensagemFixada) {
}
