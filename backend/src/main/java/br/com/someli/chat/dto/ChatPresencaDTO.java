package br.com.someli.chat.dto;

import java.time.Instant;

/**
 * Presença de um usuário como outra pessoa a enxerga.
 * status: DISPONIVEL, OCUPADO, AUSENTE ou OFFLINE (invisível também aparece como OFFLINE).
 * vistoPorUltimo vem nulo quando está online ou quando a privacidade esconde.
 */
public record ChatPresencaDTO(Long usuarioId, String status, String frase, boolean online, Instant vistoPorUltimo) {
}
