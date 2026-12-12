package br.com.someli.chat.dto;

import java.util.List;

/** Um emoji e quem reagiu com ele, na ordem em que reagiram. */
public record ChatReacaoDTO(String emoji, List<Long> usuarioIds) {
}
