package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AdicionarParticipantesRequest(
        @NotEmpty(message = "Escolha ao menos uma pessoa") @Size(max = 50, message = "No máximo 50 pessoas por vez")
        List<@NotNull Long> usuarioIds) {
}
