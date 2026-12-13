package br.com.someli.chat.dto;

import java.util.List;

/** Uma página do histórico completo, da mais antiga para a mais nova; maisAntigas indica que há página anterior. */
public record ChatArquivoDetalheDTO(ChatArquivoConversaDTO conversa, List<ChatArquivoMensagemDTO> mensagens,
                                    List<ChatArquivoEventoDTO> eventos, boolean maisAntigas) {
}
