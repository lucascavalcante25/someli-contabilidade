package br.com.someli.chat.dto;

import java.time.Instant;
import java.util.List;

public record ChatArquivoMensagemDTO(Long id, String remetenteNome, String tipo, String texto, Instant enviadaEm,
                                     Instant editadaEm, Instant apagadaEm, boolean encaminhada,
                                     List<ChatArquivoVersaoDTO> versoes, List<ChatArquivoAnexoDTO> anexos) {
}
