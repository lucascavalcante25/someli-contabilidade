package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.Usuario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Limpar e apagar conversa, sempre só para quem pede: nada é excluído do banco, os outros
 * participantes continuam vendo tudo e o administrador vê o histórico inteiro no arquivo do chat. Limpar esconde o histórico até a última mensagem;
 * apagar também tira a conversa da lista até chegar mensagem nova.
 */
@Service
public class ChatLimpezaService {

    private final ChatAcesso acesso;
    private final ChatParticipanteRepository participanteRepository;
    private final ChatMensagemRepository mensagemRepository;
    private final ChatService chatService;
    private final ChatNotificador notificador;
    private final ChatHistoricoRegistro historico;

    public ChatLimpezaService(ChatAcesso acesso,
                              ChatParticipanteRepository participanteRepository,
                              ChatMensagemRepository mensagemRepository,
                              ChatService chatService,
                              ChatNotificador notificador,
                              ChatHistoricoRegistro historico) {
        this.acesso = acesso;
        this.participanteRepository = participanteRepository;
        this.mensagemRepository = mensagemRepository;
        this.chatService = chatService;
        this.notificador = notificador;
        this.historico = historico;
    }

    @Transactional
    public void limpar(Long conversaId, boolean apagar) {
        Usuario eu = acesso.usuarioAtual();
        ChatParticipante minha = acesso.exigirParticipante(conversaId, eu.getId());
        Long ultimaId = mensagemRepository.findTopByConversaIdOrderByIdDesc(conversaId)
                .map(ChatMensagem::getId)
                .orElse(null);
        if (ultimaId != null) {
            minha.setLimpaAteId(ultimaId);
        }
        if (apagar) {
            minha.setEscondida(true);
            minha.setFixadaEm(null);
            minha.setArquivadaEm(null);
        }
        participanteRepository.save(minha);
        historico.conversa(conversaId, eu.getId(), apagar, ultimaId);
        if (ultimaId != null) {
            // O que ficou escondido não deve continuar contando como não lido.
            chatService.marcarLida(conversaId, ultimaId);
        }
        // Outras abas e aparelhos da mesma pessoa.
        notificador.paraUsuario(eu.getId(), new ChatEvento("CONVERSA_LIMPA", Map.of(
                "conversaId", conversaId, "ateId", ultimaId == null ? 0L : ultimaId, "apagada", apagar)));
    }
}
