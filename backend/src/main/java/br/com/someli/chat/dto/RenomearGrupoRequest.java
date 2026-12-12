package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenomearGrupoRequest(
        @NotBlank(message = "Dê um nome ao grupo") @Size(max = 80, message = "O nome tem no máximo 80 caracteres")
        String nome) {
}
