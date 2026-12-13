package br.com.someli.dto;

import java.time.LocalDateTime;

/** Situação da busca de NF-e de entrada do cliente na SEFAZ. */
public record NfeEntradaStatusDTO(boolean agendamentoLigado, boolean temCertificado, boolean ativo,
                                  LocalDateTime ultimaConsulta, LocalDateTime proximaConsulta,
                                  String ultimoStatus, String ultimaMensagem) {
}
