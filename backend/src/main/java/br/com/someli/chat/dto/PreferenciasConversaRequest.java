package br.com.someli.chat.dto;

import jakarta.validation.constraints.Pattern;

/**
 * Preferências de quem pede, numa conversa. Só muda o que vier preenchido.
 * silenciar: OITO_HORAS, UMA_SEMANA, SEMPRE ou NAO (reativa o som).
 */
public record PreferenciasConversaRequest(
        @Pattern(regexp = "^[A-Z_]{1,20}$", message = "Opção de silenciar inválida") String silenciar,
        Boolean fixada,
        Boolean arquivada) {
}
