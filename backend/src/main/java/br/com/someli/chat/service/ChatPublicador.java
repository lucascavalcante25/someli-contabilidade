package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.ChatRecibo;
import br.com.someli.chat.domain.StatusEntrega;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.chat.repository.ChatReciboRepository;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Grava uma mensagem nova e avisa os participantes; avisa também quando uma mensagem muda
 * (edição, exclusão, reação). Mensagem de sistema não gera recibo, então não conta como não lida.
 */
@Component
public class ChatPublicador {

    private final ChatParticipanteRepository participanteRepository;
    private final ChatReciboRepository reciboRepository;
    private final ChatMensagemRepository mensagemRepository;
    private final ChatConversaRepository conversaRepository;
    private final ChatNotificador notificador;
    private final ChatMontador montador;
    private final Clock clock;

    public ChatPublicador(ChatParticipanteRepository participanteRepository,
                          ChatReciboRepository reciboRepository,
                          ChatMensagemRepository mensagemRepository,
                          ChatConversaRepository conversaRepository,
                          ChatNotificador notificador,
                          ChatMontador montador,
                          Clock clock) {
        this.participanteRepository = participanteRepository;
        this.reciboRepository = reciboRepository;
        this.mensagemRepository = mensagemRepository;
        this.conversaRepository = conversaRepository;
        this.notificador = notificador;
        this.montador = montador;
        this.clock = clock;
    }

    /** Devolve a mensagem como o remetente a vê (status ENVIADA, ou nulo se for de sistema). */
    public ChatMensagemDTO publicar(ChatMensagem m) {
        return publicar(m, salva -> { });
    }

    /** aposGravar roda com a mensagem já com id e antes do aviso (ex.: gravar o anexo dela). */
    public ChatMensagemDTO publicar(ChatMensagem m, Consumer<ChatMensagem> aposGravar) {
        Instant agora = Instant.now(clock);
        if (m.getEnviadaEm() == null) {
            m.setEnviadaEm(agora);
        }
        ChatMensagem salva = mensagemRepository.save(m);
        aposGravar.accept(salva);
        boolean sistema = ChatMensagem.SISTEMA.equals(salva.getTipo());

        List<ChatParticipante> participantes = participanteRepository.findByConversaIdAndSaiuEmIsNull(salva.getConversaId());
        if (!sistema) {
            List<ChatRecibo> recibos = participantes.stream()
                    .filter(p -> !p.getUsuarioId().equals(salva.getRemetenteId()))
                    .map(p -> new ChatRecibo(salva.getId(), p.getUsuarioId()))
                    .toList();
            reciboRepository.saveAll(recibos);
        }
        conversaRepository.findById(salva.getConversaId()).ifPresent(c -> {
            c.setUltimaMensagemEm(salva.getEnviadaEm());
            conversaRepository.save(c);
        });

        ChatMensagemDTO paraOsOutros = montador.mensagens(null, List.of(salva)).get(0);
        ChatMensagemDTO paraMim = sistema ? paraOsOutros : paraOsOutros.comStatus(StatusEntrega.ENVIADA.name());
        for (ChatParticipante p : participantes) {
            boolean souEu = p.getUsuarioId().equals(salva.getRemetenteId());
            notificador.paraUsuario(p.getUsuarioId(), new ChatEvento("MENSAGEM_NOVA", souEu ? paraMim : paraOsOutros));
        }
        return paraMim;
    }

    /** Edição, exclusão ou reação: todos recebem a mensagem nova; o front mantém o status que já conhecia. */
    public ChatMensagemDTO atualizada(ChatMensagem m, Long euId) {
        ChatMensagemDTO dto = montador.mensagens(null, List.of(m)).get(0);
        for (ChatParticipante p : participanteRepository.findByConversaIdAndSaiuEmIsNull(m.getConversaId())) {
            notificador.paraUsuario(p.getUsuarioId(), new ChatEvento("MENSAGEM_ATUALIZADA", dto));
        }
        return montador.mensagem(euId, m);
    }
}
