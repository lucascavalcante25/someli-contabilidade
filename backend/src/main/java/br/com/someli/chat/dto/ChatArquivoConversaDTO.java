package br.com.someli.chat.dto;

import java.time.Instant;
import java.util.List;

/** Conversa na tela do arquivo do chat (só administrador). */
public record ChatArquivoConversaDTO(Long id, String tipo, String nome, List<String> participantes,
                                     Instant ultimaMensagemEm, boolean temHistorico) {
}
