package br.com.someli.chat.dto;

import java.time.Instant;
import java.util.List;

/** status (ENVIADA/ENTREGUE/LIDA) só vem preenchido para quem enviou. */
public record ChatMensagemDTO(Long id, Long conversaId, Long remetenteId, String remetenteNome,
                              boolean remetenteInativo, String tipo, String texto, Instant enviadaEm,
                              Instant editadaEm, boolean apagada, String idEnvio, String status,
                              ChatRespostaDTO respostaA, boolean encaminhada, List<ChatReacaoDTO> reacoes,
                              ChatAnexoDTO anexo, ChatClienteDTO cliente, List<Long> mencoes) {

    public ChatMensagemDTO comStatus(String novo) {
        return new ChatMensagemDTO(id, conversaId, remetenteId, remetenteNome, remetenteInativo, tipo, texto,
                enviadaEm, editadaEm, apagada, idEnvio, novo, respostaA, encaminhada, reacoes, anexo, cliente, mencoes);
    }
}
