package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.ChatReacao;
import br.com.someli.chat.domain.StatusEntrega;
import br.com.someli.chat.dto.ChatConversaDTO;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.dto.ChatParticipanteDTO;
import br.com.someli.chat.dto.ChatReacaoDTO;
import br.com.someli.chat.dto.ChatRespostaDTO;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatReacaoRepository;
import br.com.someli.chat.repository.ChatReciboRepository;
import br.com.someli.domain.Usuario;
import br.com.someli.repository.UsuarioRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Monta os DTOs do chat a partir das entidades: nome do remetente (com "inativo"), status das minhas
 * mensagens, prévia da mensagem respondida e reações agrupadas. Não decide acesso: quem chama já conferiu.
 */
@Component
public class ChatMontador {

    static final int TAMANHO_PREVIA = 200;
    static final String USUARIO_REMOVIDO = "Usuário removido";

    private final UsuarioRepository usuarioRepository;
    private final ChatReciboRepository reciboRepository;
    private final ChatMensagemRepository mensagemRepository;
    private final ChatReacaoRepository reacaoRepository;

    public ChatMontador(UsuarioRepository usuarioRepository,
                        ChatReciboRepository reciboRepository,
                        ChatMensagemRepository mensagemRepository,
                        ChatReacaoRepository reacaoRepository) {
        this.usuarioRepository = usuarioRepository;
        this.reciboRepository = reciboRepository;
        this.mensagemRepository = mensagemRepository;
        this.reacaoRepository = reacaoRepository;
    }

    public ChatMensagemDTO mensagem(Long euId, ChatMensagem m) {
        return mensagens(euId, List.of(m)).get(0);
    }

    /** Mensagens na mesma ordem recebida. euId decide de quais mensagens o status é mostrado. */
    public List<ChatMensagemDTO> mensagens(Long euId, List<ChatMensagem> lista) {
        if (lista.isEmpty()) {
            return List.of();
        }
        Set<Long> respostaIds = lista.stream().map(ChatMensagem::getRespostaAId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, ChatMensagem> respondidas = new HashMap<>();
        if (!respostaIds.isEmpty()) {
            mensagemRepository.findAllById(respostaIds).forEach(r -> respondidas.put(r.getId(), r));
        }
        Set<Long> usuarioIds = new HashSet<>();
        lista.forEach(m -> usuarioIds.add(m.getRemetenteId()));
        respondidas.values().forEach(r -> usuarioIds.add(r.getRemetenteId()));
        Map<Long, Usuario> usuarios = usuarios(usuarioIds);
        Map<Long, List<ChatReacaoDTO>> reacoes = reacoes(lista.stream().map(ChatMensagem::getId).toList());
        Map<Long, String> status = euId == null ? Map.of() : statusDasMinhas(euId, lista);

        List<ChatMensagemDTO> saida = new ArrayList<>(lista.size());
        for (ChatMensagem m : lista) {
            ChatMensagem r = m.getRespostaAId() == null ? null : respondidas.get(m.getRespostaAId());
            saida.add(dto(m, usuarios, status.get(m.getId()), r, reacoes.getOrDefault(m.getId(), List.of())));
        }
        return saida;
    }

    public Map<Long, Usuario> usuarios(Collection<Long> ids) {
        Map<Long, Usuario> mapa = new HashMap<>();
        if (ids.isEmpty()) {
            return mapa;
        }
        for (Usuario u : usuarioRepository.findAllById(ids)) {
            mapa.put(u.getId(), u);
        }
        return mapa;
    }

    public Map<Long, StatusEntrega> resumir(Collection<Long> mensagemIds) {
        Map<Long, StatusEntrega> status = new HashMap<>();
        if (mensagemIds.isEmpty()) {
            return status;
        }
        for (Object[] linha : reciboRepository.resumirPorMensagem(mensagemIds)) {
            status.put((Long) linha[0], StatusEntrega.de((Long) linha[1], (Long) linha[2], (Long) linha[3]));
        }
        return status;
    }

    public Map<Long, String> statusDasMinhas(Long euId, Collection<ChatMensagem> mensagens) {
        List<Long> minhas = mensagens.stream()
                .filter(m -> m.getRemetenteId().equals(euId) && !ChatMensagem.SISTEMA.equals(m.getTipo()))
                .map(ChatMensagem::getId)
                .toList();
        Map<Long, String> saida = new HashMap<>();
        if (minhas.isEmpty()) {
            return saida;
        }
        Map<Long, StatusEntrega> resumo = resumir(minhas);
        for (Long id : minhas) {
            saida.put(id, resumo.getOrDefault(id, StatusEntrega.ENVIADA).name());
        }
        return saida;
    }

    public ChatConversaDTO conversa(ChatConversa c, List<ChatParticipante> participantes, Map<Long, Usuario> usuarios,
                                    ChatMensagemDTO ultima, long naoLidas, Long primeiraNaoLida,
                                    ChatParticipante minha) {
        List<ChatParticipanteDTO> pessoas = participantes.stream()
                .map(p -> {
                    Usuario u = usuarios.get(p.getUsuarioId());
                    return new ChatParticipanteDTO(p.getUsuarioId(), u == null ? USUARIO_REMOVIDO : u.getNome(),
                            u != null && temFoto(u), u == null || !Boolean.TRUE.equals(u.getAtivo()), p.getPapel());
                })
                .toList();
        return new ChatConversaDTO(c.getId(), c.getTipo().name(), c.getNome(), c.getSetor(),
                c.getFotoUrl() != null && !c.getFotoUrl().isBlank(), pessoas, ultima, naoLidas, primeiraNaoLida,
                minha == null ? null : minha.getSilenciadoAte(), c.getUltimaMensagemEm());
    }

    /** Conversa para quem já participa, sem contador de não lidas (o front mantém o que já sabe). */
    public ChatConversaDTO conversa(ChatConversa c, List<ChatParticipante> participantes) {
        Map<Long, Usuario> usuarios = usuarios(participantes.stream().map(ChatParticipante::getUsuarioId).toList());
        return conversa(c, participantes, usuarios, null, 0, null, null);
    }

    public static boolean temFoto(Usuario u) {
        return u.getFotoUrl() != null && !u.getFotoUrl().isBlank();
    }

    public static String nome(Usuario u) {
        return u == null || u.getNome() == null ? USUARIO_REMOVIDO : u.getNome();
    }

    private Map<Long, List<ChatReacaoDTO>> reacoes(List<Long> mensagemIds) {
        Map<Long, Map<String, List<Long>>> porMensagem = new HashMap<>();
        for (ChatReacao r : reacaoRepository.findByMensagemIdInOrderByIdAsc(mensagemIds)) {
            porMensagem.computeIfAbsent(r.getMensagemId(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(r.getEmoji(), k -> new ArrayList<>())
                    .add(r.getUsuarioId());
        }
        Map<Long, List<ChatReacaoDTO>> saida = new HashMap<>();
        porMensagem.forEach((id, porEmoji) -> saida.put(id, porEmoji.entrySet().stream()
                .map(e -> new ChatReacaoDTO(e.getKey(), List.copyOf(e.getValue())))
                .toList()));
        return saida;
    }

    private ChatMensagemDTO dto(ChatMensagem m, Map<Long, Usuario> usuarios, String status, ChatMensagem respondida,
                                List<ChatReacaoDTO> reacoes) {
        Usuario remetente = usuarios.get(m.getRemetenteId());
        boolean apagada = m.getApagadaEm() != null;
        ChatRespostaDTO resposta = null;
        if (respondida != null) {
            boolean respApagada = respondida.getApagadaEm() != null;
            resposta = new ChatRespostaDTO(respondida.getId(), respondida.getRemetenteId(),
                    nome(usuarios.get(respondida.getRemetenteId())),
                    respApagada ? null : previa(respondida.getTexto()), respApagada);
        }
        return new ChatMensagemDTO(m.getId(), m.getConversaId(), m.getRemetenteId(), nome(remetente),
                remetente == null || !Boolean.TRUE.equals(remetente.getAtivo()),
                m.getTipo(), apagada ? null : m.getTexto(), m.getEnviadaEm(), m.getEditadaEm(), apagada,
                m.getIdEnvio(), status, apagada ? null : resposta, Boolean.TRUE.equals(m.getEncaminhada()),
                apagada ? List.of() : reacoes);
    }

    private static String previa(String texto) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= TAMANHO_PREVIA ? texto : texto.substring(0, TAMANHO_PREVIA);
    }
}
