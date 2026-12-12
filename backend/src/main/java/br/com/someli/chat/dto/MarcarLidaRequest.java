package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotNull;

public record MarcarLidaRequest(@NotNull(message = "Informe a última mensagem lida") Long ateMensagemId) {
}
