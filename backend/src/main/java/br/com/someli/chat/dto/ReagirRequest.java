package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Mesmo emoji de novo tira a reação; outro emoji troca. */
public record ReagirRequest(@NotBlank(message = "Escolha um emoji") @Size(max = 16) String emoji) {
}
