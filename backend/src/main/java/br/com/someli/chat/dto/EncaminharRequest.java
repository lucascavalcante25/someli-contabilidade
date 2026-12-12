package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record EncaminharRequest(
        @NotEmpty(message = "Escolha para onde encaminhar") @Size(max = 5, message = "Encaminhe para no máximo 5 conversas")
        List<@NotNull Long> conversaIds) {
}
