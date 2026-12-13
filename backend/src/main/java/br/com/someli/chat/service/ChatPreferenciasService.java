package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatFavorita;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.dto.ChatConversaDTO;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.dto.ChatPreferenciasDTO;
import br.com.someli.chat.dto.PreferenciasConversaRequest;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatFavoritaRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Preferências de cada pessoa numa conversa (silenciar, fixar, arquivar), mensagem fixada no topo
 * (vale para todos) e mensagens favoritas (só de quem marcou). Toda ação exige participar da conversa.
 */
@Service
public class ChatPreferenciasService {

    static final int MAX_FIXADAS = 3;
    static final int LIMITE_FAVORITAS = 200;
    /** "Sempre": silenciado até uma data bem distante. */
    static final Instant SEMPRE = Instant.parse("9999-12-31T00:00:00Z");

    private final ChatAcesso acesso;
    private final ChatParticipanteRepository participanteRepository;
    private final ChatConversaRepository conversaRepository;
    private final ChatMensagemRepository mensagemRepository;
    private final ChatFavoritaRepository favoritaRepository;
    private final ChatMontador montador;
    private final ChatNotificador notificador;
    private final Clock clock;

    public ChatPreferenciasService(ChatAcesso acesso,
                                   ChatParticipanteRepository participanteRepository,
                                   ChatConversaRepository conversaRepository,
                                   ChatMensagemRepository mensagemRepository,
                                   ChatFavoritaRepository favoritaRepository,
                                   ChatMontador montador,
                                   ChatNotificador notificador,
                                   Clock clock) {
        this.acesso = acesso;
        this.participanteRepository = participanteRepository;
        this.conversaRepository = conversaRepository;
        this.mensagemRepository = mensagemRepository;
        this.favoritaRepository = favoritaRepository;
        this.montador = montador;
        this.notificador = notificador;
        this.clock = clock;
    }

    @Transactional
    public ChatPreferenciasDTO preferencias(Long conversaId, PreferenciasConversaRequest req) {
        Usuario eu = acesso.usuarioAtual();
        ChatParticipante p = acesso.exigirParticipante(conversaId, eu.getId());
        Instant agora = Instant.now(clock);
        if (req.silenciar() != null) {
            p.setSilenciadoAte(switch (req.silenciar()) {
                case "OITO_HORAS" -> agora.plus(Duration.ofHours(8));
                case "UMA_SEMANA" -> agora.plus(Duration.ofDays(7));
                case "SEMPRE" -> SEMPRE;
                case "NAO" -> null;
                default -> throw new RegraNegocioException("Opção de silenciar inválida");
            });
        }
        if (req.fixada() != null) {
            if (req.fixada() && p.getFixadaEm() == null) {
                if (participanteRepository.countByUsuarioIdAndFixadaEmIsNotNullAndSaiuEmIsNull(eu.getId()) >= MAX_FIXADAS) {
                    throw new RegraNegocioException("Você pode fixar até " + MAX_FIXADAS + " conversas");
                }
                p.setFixadaEm(agora);
            } else if (!req.fixada()) {
                p.setFixadaEm(null);
            }
        }
        if (req.arquivada() != null) {
            p.setArquivadaEm(req.arquivada() ? (p.getArquivadaEm() == null ? agora : p.getArquivadaEm()) : null);
        }
        participanteRepository.save(p);
        ChatPreferenciasDTO dto = new ChatPreferenciasDTO(conversaId, p.getSilenciadoAte(), p.getFixadaEm() != null,
                p.getArquivadaEm() != null);
        // Outros aparelhos da mesma pessoa (celular e computador) ficam iguais.
        notificador.paraUsuario(eu.getId(), new ChatEvento("PREFERENCIAS", dto));
        return dto;
    }

    /** Fixa (ou desafixa, com null) uma mensagem no topo da conversa, para todos os participantes. */
    @Transactional
    public void fixarMensagem(Long conversaId, Long mensagemId) {
        Usuario eu = acesso.usuarioAtual();
        acesso.exigirParticipante(conversaId, eu.getId());
        ChatConversa c = conversaRepository.findById(conversaId)
                .orElseThrow(() -> new AcessoNegadoException("Você não participa desta conversa"));
        if (mensagemId != null) {
            ChatMensagem m = mensagemRepository.findById(mensagemId)
                    .filter(x -> x.getConversaId().equals(conversaId))
                    .orElseThrow(() -> new RegraNegocioException("A mensagem não é desta conversa"));
            if (m.getApagadaEm() != null || ChatMensagem.SISTEMA.equals(m.getTipo())) {
                throw new RegraNegocioException("Esta mensagem não pode ser fixada");
            }
        }
        c.setMensagemFixadaId(mensagemId);
        conversaRepository.save(c);
        List<ChatParticipante> participantes = participanteRepository.findByConversaIdAndSaiuEmIsNull(conversaId);
        ChatConversaDTO dto = montador.conversa(c, participantes);
        for (ChatParticipante p : participantes) {
            notificador.paraUsuario(p.getUsuarioId(), new ChatEvento("MENSAGEM_FIXADA", dto));
        }
    }

    /** Marca ou desmarca a estrela. Devolve se ficou favorita. */
    @Transactional
    public boolean favoritar(Long mensagemId) {
        Usuario eu = acesso.usuarioAtual();
        ChatMensagem m = mensagemRepository.findById(mensagemId)
                .orElseThrow(() -> new AcessoNegadoException("Você não participa desta conversa"));
        acesso.exigirParticipante(m.getConversaId(), eu.getId());
        var existente = favoritaRepository.findByUsuarioIdAndMensagemId(eu.getId(), mensagemId);
        if (existente.isPresent()) {
            favoritaRepository.delete(existente.get());
            return false;
        }
        if (m.getApagadaEm() != null || ChatMensagem.SISTEMA.equals(m.getTipo())) {
            throw new RegraNegocioException("Esta mensagem não pode ser favoritada");
        }
        favoritaRepository.save(new ChatFavorita(eu.getId(), mensagemId, Instant.now(clock)));
        return true;
    }

    @Transactional(readOnly = true)
    public List<ChatMensagemDTO> favoritas() {
        Usuario eu = acesso.usuarioAtual();
        Map<Long, ChatParticipante> minhas = minhasConversas(eu.getId());
        if (minhas.isEmpty()) {
            return List.of();
        }
        return montador.mensagens(eu.getId(), ChatService.visiveis(minhas,
                favoritaRepository.mensagensDoUsuario(eu.getId(), minhas.keySet(), PageRequest.of(0, LIMITE_FAVORITAS))));
    }

    @Transactional(readOnly = true)
    public List<Long> idsFavoritas() {
        Usuario eu = acesso.usuarioAtual();
        Map<Long, ChatParticipante> minhas = minhasConversas(eu.getId());
        return minhas.isEmpty() ? List.of() : favoritaRepository.idsDoUsuario(eu.getId(), minhas.keySet());
    }

    private Map<Long, ChatParticipante> minhasConversas(Long usuarioId) {
        return participanteRepository.findByUsuarioIdAndSaiuEmIsNull(usuarioId).stream()
                .collect(java.util.stream.Collectors.toMap(ChatParticipante::getConversaId, p -> p));
    }
}
