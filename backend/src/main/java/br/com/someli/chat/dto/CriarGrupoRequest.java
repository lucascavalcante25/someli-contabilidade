package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CriarGrupoRequest(
        @NotBlank(message = "Dê um nome ao grupo") @Size(max = 80, message = "O nome tem no máximo 80 caracteres")
        String nome,
        @NotEmpty(message = "Escolha ao menos uma pessoa") @Size(max = 50, message = "No máximo 50 pessoas por vez")
        List<@NotNull Long> participantes) {
}
