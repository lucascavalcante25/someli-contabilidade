package br.com.someli.chat.dto;

public record ChatParticipanteDTO(Long usuarioId, String nome, boolean temFoto, boolean inativo, String papel) {
}
