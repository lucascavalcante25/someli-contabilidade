package br.com.someli.chat.dto;

import java.time.Instant;

/** Texto que saiu da conversa: o anterior a uma edição (EDITADA) ou o de uma mensagem apagada (APAGADA). */
public record ChatArquivoVersaoDTO(String acao, String texto, String usuarioNome, Instant em) {
}
