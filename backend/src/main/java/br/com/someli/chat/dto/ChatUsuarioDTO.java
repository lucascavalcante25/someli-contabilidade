package br.com.someli.chat.dto;

public record ChatUsuarioDTO(Long id, String nome, boolean temFoto, boolean inativo, ChatPresencaDTO presenca) {
}
