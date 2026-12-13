package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Documento da aba Docs do cliente para enviar numa conversa. */
public record EnviarDocumentoRequest(
        @NotNull(message = "Escolha o documento") @Positive Long documentoId,
        @Size(max = 40) @Pattern(regexp = "^[A-Za-z0-9-]*$", message = "Identificador de envio inválido")
        String idEnvio,
        @Size(max = 4000, message = "A legenda tem no máximo 4000 caracteres")
        String legenda) {
}
