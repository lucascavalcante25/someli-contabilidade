package br.com.someli.chat.dto;

import java.time.Instant;

/** Alguém limpou (CONVERSA_LIMPA) ou apagou (CONVERSA_APAGADA) a conversa só para si, até ateMensagemId. */
public record ChatArquivoEventoDTO(String acao, String usuarioNome, Instant em, Long ateMensagemId) {
}
