package br.com.someli.chat.dto;

import jakarta.validation.constraints.Positive;

/** mensagemId nulo desafixa. */
public record FixarMensagemRequest(@Positive Long mensagemId) {
}
