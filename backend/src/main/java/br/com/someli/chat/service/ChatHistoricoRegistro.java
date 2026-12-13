package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatAnexo;
import br.com.someli.chat.domain.ChatHistorico;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.repository.ChatHistoricoRepository;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/** Grava no arquivo do chat o que vai sumir da tela: chamado dentro da mesma transação da ação. */
@Component
public class ChatHistoricoRegistro {

    private final ChatHistoricoRepository repository;
    private final Clock clock;

    public ChatHistoricoRegistro(ChatHistoricoRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Texto como estava antes da edição. */
    public void editada(ChatMensagem m, String textoAnterior, Long usuarioId) {
        repository.save(new ChatHistorico(m.getConversaId(), m.getId(), usuarioId, ChatHistorico.EDITADA,
                textoAnterior, agora()));
    }

    /** Texto da mensagem apagada para todos. */
    public void apagada(ChatMensagem m, String textoAnterior, Long usuarioId) {
        repository.save(new ChatHistorico(m.getConversaId(), m.getId(), usuarioId, ChatHistorico.APAGADA,
                textoAnterior, agora()));
    }

    /** Arquivo de mensagem apagada: o arquivo fica no disco e passa a ser achado por aqui. */
    public void anexoApagado(ChatAnexo a, Long usuarioId) {
        ChatHistorico h = new ChatHistorico(a.getConversaId(), a.getMensagemId(), usuarioId,
                ChatHistorico.ANEXO_APAGADO, null, agora());
        h.setAnexoNomeOriginal(a.getNomeOriginal());
        h.setAnexoNomeGerado(a.getNomeGerado());
        h.setAnexoTipo(a.getTipo());
        h.setAnexoTamanho(a.getTamanho());
        repository.save(h);
    }

    /** Quem limpou ou apagou a conversa (só para si); mensagemId guarda até qual mensagem. */
    public void conversa(Long conversaId, Long usuarioId, boolean apagada, Long ateMensagemId) {
        repository.save(new ChatHistorico(conversaId, ateMensagemId, usuarioId,
                apagada ? ChatHistorico.CONVERSA_APAGADA : ChatHistorico.CONVERSA_LIMPA, null, agora()));
    }

    private Instant agora() {
        return Instant.now(clock);
    }
}
