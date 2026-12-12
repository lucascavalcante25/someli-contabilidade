package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotNull;

public record AbrirDiretaRequest(@NotNull(message = "Escolha com quem conversar") Long usuarioId) {
}
