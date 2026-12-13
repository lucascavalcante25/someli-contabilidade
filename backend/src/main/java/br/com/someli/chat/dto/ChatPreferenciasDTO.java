package br.com.someli.chat.dto;

import java.time.Instant;

public record ChatPreferenciasDTO(Long conversaId, Instant silenciadoAte, boolean fixada, boolean arquivada) {
}
