package br.com.someli.chat.dto;

import br.com.someli.chat.domain.StatusPresenca;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AtualizarPresencaRequest(
        @NotNull(message = "Escolha um status") StatusPresenca status,
        @Size(max = 140, message = "A frase de status tem no máximo 140 caracteres") String frase,
        Boolean ocultarVistoPorUltimo,
        Boolean somAtivo) {
}
