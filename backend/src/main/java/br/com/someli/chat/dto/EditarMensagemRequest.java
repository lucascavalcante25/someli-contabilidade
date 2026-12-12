package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EditarMensagemRequest(
        @NotBlank(message = "Escreva a mensagem") @Size(max = 4000, message = "A mensagem tem no máximo 4000 caracteres")
        String texto) {
}
