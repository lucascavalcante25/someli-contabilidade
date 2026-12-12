package br.com.someli.chat.dto;

/** Prévia da mensagem citada numa resposta. texto vem cortado e nulo se a original foi apagada. */
public record ChatRespostaDTO(Long id, Long remetenteId, String remetenteNome, String texto, boolean apagada) {
}
