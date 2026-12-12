package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record MarcarEntreguesRequest(@NotNull @Size(max = 500) List<Long> mensagemIds) {
}
