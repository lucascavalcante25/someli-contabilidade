package br.com.someli.chat.dto;

/** anexoId para arquivo ainda na conversa; historicoId para arquivo de mensagem apagada. */
public record ChatArquivoAnexoDTO(Long anexoId, Long historicoId, String nome, String tipo, Long tamanho,
                                  boolean apagado) {
}
