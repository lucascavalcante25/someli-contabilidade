package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.ChatRecibo;
import br.com.someli.chat.domain.StatusEntrega;
import br.com.someli.chat.domain.TipoConversa;
import br.com.someli.chat.domain.UsuarioPresenca;
import br.com.someli.chat.dto.AtualizarPresencaRequest;
import br.com.someli.chat.dto.ChatConversaDTO;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.dto.ChatParticipanteDTO;
import br.com.someli.chat.dto.ChatUsuarioDTO;
import br.com.someli.chat.dto.EnviarMensagemRequest;
import br.com.someli.chat.dto.MinhaPresencaDTO;
import br.com.someli.chat.dto.ReciboStatusDTO;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.chat.repository.ChatReciboRepository;
import br.com.someli.domain.Perfil;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.UsuarioRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Conversas e mensagens do chat interno. Toda operação começa resolvendo o usuário pelo {@link ChatAcesso}
 * e conferindo que ele participa da conversa. Nunca registra o texto das mensagens em log.
 */
@Service
public class ChatService {

    static final int LIMITE_PADRAO = 30;
    static final int LIMITE_MAXIMO = 100;
    static final int CONTEXTO = 15;
    static final int LIMITE_BUSCA = 50;

    private final ChatAcesso acesso;
    private final ChatConversaRepository conversaRepository;
    private final ChatParticipanteRepository participanteRepository;
    private final ChatMensagemRepository mensagemRepository;
    private final ChatReciboRepository reciboRepository;
    private final UsuarioRepository usuarioRepository;
    private final ChatPresencaService presencaService;
    private final ChatNotificador notificador;
    private final ChatRateLimiter rateLimiter;
    private final ChatMontador montador;
    private final ChatPublicador publicador;
    private final Clock clock;

    public ChatService(ChatAcesso acesso,
                       ChatConversaRepository conversaRepository,
                       ChatParticipanteRepository participanteRepository,
                       ChatMensagemRepository mensagemRepository,
                       ChatReciboRepository reciboRepository,
                       UsuarioRepository usuarioRepository,
                       ChatPresencaService presencaService,
                       ChatNotificador notificador,
                       ChatRateLimiter rateLimiter,
                       ChatMontador montador,
                       ChatPublicador publicador,
                       Clock clock) {
        this.acesso = acesso;
        this.conversaRepository = conversaRepository;
        this.participanteRepository = participanteRepository;
        this.mensagemRepository = mensagemRepository;
        this.reciboRepository = reciboRepository;
        this.usuarioRepository = usuarioRepository;
        this.presencaService = presencaService;
        this.notificador = notificador;
        this.rateLimiter = rateLimiter;
        this.montador = montador;
        this.publicador = publicador;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- pessoas e presença

    @Transactional(readOnly = true)
    public List<ChatUsuarioDTO> listarUsuarios() {
        Usuario eu = acesso.usuarioAtual();
        UsuarioPresenca minha = presencaService.carregar(eu.getId());
        return usuarioRepository.findAll().stream()
                .filter(u -> Boolean.TRUE.equals(u.getAtivo()))
                .filter(u -> !"CLIENTE".equalsIgnoreCase(u.getTipoUsuario()) && u.getPerfil() != Perfil.CLIENTE)
                .filter(u -> !u.getId().equals(eu.getId()))
                .sorted(Comparator.comparing(u -> u.getNome() == null ? "" : u.getNome(), String.CASE_INSENSITIVE_ORDER))
                .map(u -> new ChatUsuarioDTO(u.getId(), u.getNome(), temFoto(u), false,
                        presencaService.verComo(minha, u.getId())))
                .toList();
    }

    public MinhaPresencaDTO minhaPresenca() {
        return presencaService.minha(acesso.usuarioAtual().getId());
    }

    @Transactional
    public MinhaPresencaDTO atualizarMinhaPresenca(AtualizarPresencaRequest req) {
        return presencaService.atualizar(acesso.usuarioAtual().getId(), req);
    }

    // ---------------------------------------------------------------- conversas

    @Transactional(readOnly = true)
    public List<ChatConversaDTO> listarConversas() {
        Usuario eu = acesso.usuarioAtual();
        List<ChatParticipante> minhas = participanteRepository.findByUsuarioIdAndSaiuEmIsNull(eu.getId());
        if (minhas.isEmpty()) {
            return List.of();
        }
        Map<Long, ChatParticipante> minhaParticipacao = minhas.stream()
                .collect(Collectors.toMap(ChatParticipante::getConversaId, Function.identity()));
        Set<Long> ids = minhaParticipacao.keySet();

        List<ChatConversa> conversas = conversaRepository.findAllById(ids);
        Map<Long, List<ChatParticipante>> participantesPorConversa = participanteRepository
                .findByConversaIdInAndSaiuEmIsNull(ids).stream()
                .collect(Collectors.groupingBy(ChatParticipante::getConversaId));
        // Última mensagem só se a pessoa ainda a vê (não limpou). Apagada sem mensagem nova sai da lista.
        Map<Long, ChatMensagem> ultimas = mensagemRepository.findUltimasPorConversa(ids).stream()
                .filter(m -> minhaParticipacao.get(m.getConversaId()).ve(m.getId()))
                .collect(Collectors.toMap(ChatMensagem::getConversaId, Function.identity()));
        Map<Long, Object[]> naoLidas = new HashMap<>();
        for (Object[] linha : reciboRepository.contarNaoLidasPorConversa(eu.getId())) {
            naoLidas.put((Long) linha[0], linha);
        }

        Set<Long> usuarioIds = new HashSet<>();
        participantesPorConversa.values().forEach(l -> l.forEach(p -> usuarioIds.add(p.getUsuarioId())));
        ultimas.values().forEach(m -> usuarioIds.add(m.getRemetenteId()));
        Map<Long, Usuario> usuarios = montador.usuarios(usuarioIds);
        Map<Long, ChatMensagemDTO> ultimasDto = montador.mensagens(eu.getId(), new ArrayList<>(ultimas.values())).stream()
                .collect(Collectors.toMap(ChatMensagemDTO::conversaId, Function.identity()));

        return conversas.stream()
                .filter(c -> !minhaParticipacao.get(c.getId()).isEscondida() || ultimas.containsKey(c.getId()))
                .map(c -> {
                    Object[] nl = naoLidas.get(c.getId());
                    return montador.conversa(c, participantesPorConversa.getOrDefault(c.getId(), List.of()), usuarios,
                            ultimasDto.get(c.getId()),
                            nl == null ? 0 : (Long) nl[1], nl == null ? null : (Long) nl[2],
                            minhaParticipacao.get(c.getId()));
                })
                .sorted(Comparator.comparing(
                        (ChatConversaDTO c) -> c.ultimaMensagemEm() == null ? Instant.EPOCH : c.ultimaMensagemEm())
                        .reversed())
                .toList();
    }

    @Transactional
    public ChatConversaDTO abrirDireta(Long outroId) {
        Usuario eu = acesso.usuarioAtual();
        if (outroId == null || outroId.equals(eu.getId())) {
            throw new RegraNegocioException("Escolha outra pessoa para conversar");
        }
        Usuario outro = usuarioRepository.findById(outroId)
                .orElseThrow(() -> new RegraNegocioException("Usuário não encontrado"));
        if (!Boolean.TRUE.equals(outro.getAtivo()) || "CLIENTE".equalsIgnoreCase(outro.getTipoUsuario())) {
            throw new RegraNegocioException("Este usuário não está disponível no chat");
        }
        String chave = ChatConversa.chaveDireta(eu.getId(), outroId);
        ChatConversa conversa = conversaRepository.findByChaveDireta(chave).orElseGet(() -> {
            ChatConversa nova = new ChatConversa();
            nova.setTipo(TipoConversa.DIRETA);
            nova.setChaveDireta(chave);
            nova.setCriadoPorId(eu.getId());
            ChatConversa salva = conversaRepository.save(nova);
            participanteRepository.saveAll(List.of(
                    new ChatParticipante(salva.getId(), eu.getId(), ChatParticipante.MEMBRO),
                    new ChatParticipante(salva.getId(), outroId, ChatParticipante.MEMBRO)));
            return salva;
        });
        // Abrir de novo uma conversa que a pessoa apagou a traz de volta para a lista (vazia).
        participanteRepository.findByConversaIdAndUsuarioIdAndSaiuEmIsNull(conversa.getId(), eu.getId())
                .filter(ChatParticipante::isEscondida)
                .ifPresent(minha -> {
                    minha.setEscondida(false);
                    participanteRepository.save(minha);
                });
        Map<Long, Usuario> usuarios = new HashMap<>();
        usuarios.put(eu.getId(), eu);
        usuarios.put(outro.getId(), outro);
        List<ChatParticipante> participantes = List.of(
                new ChatParticipante(conversa.getId(), eu.getId(), ChatParticipante.MEMBRO),
                new ChatParticipante(conversa.getId(), outroId, ChatParticipante.MEMBRO));
        return montador.conversa(conversa, participantes, usuarios, null, 0, null, null);
    }

    // ---------------------------------------------------------------- mensagens

    /**
     * Histórico paginado, da mais antiga para a mais nova. Sem cursores: página mais recente;
     * antesDe: rolar para cima; depoisDe: o que chegou enquanto a conexão caiu.
     * Buscar o histórico também conta como "entregue" para quem lê.
     */
    @Transactional
    public List<ChatMensagemDTO> historico(Long conversaId, Long antesDe, Long depoisDe, Integer limite) {
        Usuario eu = acesso.usuarioAtual();
        ChatParticipante minha = acesso.exigirParticipante(conversaId, eu.getId());
        Long limpa = minha == null ? null : minha.getLimpaAteId();
        int tamanho = limite == null || limite <= 0 ? LIMITE_PADRAO : Math.min(limite, LIMITE_MAXIMO);
        PageRequest pagina = PageRequest.of(0, tamanho);

        List<ChatMensagem> mensagens;
        if (depoisDe != null) {
            long desde = limpa == null ? depoisDe : Math.max(depoisDe, limpa);
            mensagens = mensagemRepository.findByConversaIdAndIdGreaterThanOrderByIdAsc(conversaId, desde, pagina);
        } else {
            List<ChatMensagem> desc;
            if (limpa != null) {
                // Limpou a conversa: nunca devolve o que ficou para trás do ponto limpo.
                desc = antesDe != null
                        ? mensagemRepository.findByConversaIdAndIdGreaterThanAndIdLessThanOrderByIdDesc(conversaId, limpa, antesDe, pagina)
                        : mensagemRepository.findByConversaIdAndIdGreaterThanOrderByIdDesc(conversaId, limpa, pagina);
            } else {
                desc = antesDe != null
                        ? mensagemRepository.findByConversaIdAndIdLessThanOrderByIdDesc(conversaId, antesDe, pagina)
                        : mensagemRepository.findByConversaIdOrderByIdDesc(conversaId, pagina);
            }
            mensagens = new ArrayList<>(desc);
            mensagens.sort(Comparator.comparing(ChatMensagem::getId));
        }
        if (mensagens.isEmpty()) {
            return List.of();
        }

        List<Long> dosOutros = mensagens.stream()
                .filter(m -> !m.getRemetenteId().equals(eu.getId()))
                .map(ChatMensagem::getId)
                .toList();
        if (!dosOutros.isEmpty()) {
            marcarEntregues(eu.getId(), dosOutros);
        }

        return montador.mensagens(eu.getId(), mensagens);
    }

    /** Página em volta de uma mensagem (resultado de busca): até 15 antes, ela, e até 15 depois. */
    @Transactional
    public List<ChatMensagemDTO> historicoAoRedor(Long conversaId, Long mensagemId) {
        Usuario eu = acesso.usuarioAtual();
        ChatParticipante minha = acesso.exigirParticipante(conversaId, eu.getId());
        List<ChatMensagem> mensagens = new ArrayList<>(mensagemRepository
                .findByConversaIdAndIdLessThanEqualOrderByIdDesc(conversaId, mensagemId, PageRequest.of(0, CONTEXTO + 1)));
        mensagens.addAll(mensagemRepository
                .findByConversaIdAndIdGreaterThanOrderByIdAsc(conversaId, mensagemId, PageRequest.of(0, CONTEXTO)));
        if (minha != null) {
            mensagens.removeIf(m -> !minha.ve(m.getId()));
        }
        mensagens.sort(Comparator.comparing(ChatMensagem::getId));
        List<Long> dosOutros = mensagens.stream()
                .filter(m -> !m.getRemetenteId().equals(eu.getId()))
                .map(ChatMensagem::getId)
                .toList();
        if (!dosOutros.isEmpty()) {
            marcarEntregues(eu.getId(), dosOutros);
        }
        return montador.mensagens(eu.getId(), mensagens);
    }

    /**
     * Busca no texto das mensagens das conversas de que o usuário participa (ou só numa delas).
     * Mensagens apagadas e avisos do sistema ficam de fora. O termo não vai para o log.
     */
    @Transactional(readOnly = true)
    public List<ChatMensagemDTO> buscar(String termo, Long conversaId) {
        Usuario eu = acesso.usuarioAtual();
        String q = termo == null ? "" : termo.strip();
        if (q.length() < 2) {
            throw new RegraNegocioException("Digite ao menos 2 letras para buscar");
        }
        if (q.length() > 100) {
            throw new RegraNegocioException("A busca tem no máximo 100 caracteres");
        }
        Map<Long, ChatParticipante> minhas = new HashMap<>();
        if (conversaId != null) {
            ChatParticipante p = acesso.exigirParticipante(conversaId, eu.getId());
            minhas.put(conversaId, p == null ? new ChatParticipante(conversaId, eu.getId(), null) : p);
        } else {
            participanteRepository.findByUsuarioIdAndSaiuEmIsNull(eu.getId())
                    .forEach(p -> minhas.put(p.getConversaId(), p));
        }
        Collection<Long> conversas = minhas.keySet();
        if (conversas.isEmpty()) {
            return List.of();
        }
        String padrao = "%" + q.toLowerCase(java.util.Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        List<ChatMensagem> achadas = visiveis(minhas,
                mensagemRepository.buscar(conversas, padrao, PageRequest.of(0, LIMITE_BUSCA)));
        return montador.mensagens(eu.getId(), achadas);
    }

    @Transactional
    public ChatMensagemDTO enviar(Long conversaId, EnviarMensagemRequest req) {
        Usuario eu = acesso.usuarioAtual();
        acesso.exigirParticipante(conversaId, eu.getId());

        String idEnvio = req.idEnvio() == null || req.idEnvio().isBlank() ? null : req.idEnvio();
        if (idEnvio != null) {
            var jaGravada = mensagemRepository.findByRemetenteIdAndIdEnvio(eu.getId(), idEnvio);
            if (jaGravada.isPresent()) {
                ChatMensagem m = jaGravada.get();
                return montador.mensagem(eu.getId(), m);
            }
        }
        String texto = req.texto() == null ? "" : req.texto().strip();
        if (texto.isEmpty()) {
            throw new RegraNegocioException("Escreva a mensagem");
        }
        if (req.respostaAId() != null) {
            boolean mesmaConversa = mensagemRepository.findById(req.respostaAId())
                    .map(r -> r.getConversaId().equals(conversaId))
                    .orElse(false);
            if (!mesmaConversa) {
                throw new RegraNegocioException("A mensagem respondida não é desta conversa");
            }
        }
        if (req.clienteId() != null) {
            acesso.exigirCliente(req.clienteId());
        }
        rateLimiter.consumir(eu.getId());

        ChatMensagem m = new ChatMensagem();
        m.setConversaId(conversaId);
        m.setRemetenteId(eu.getId());
        m.setClienteId(req.clienteId());
        m.setMencaoIds(mencionaveis(conversaId, eu.getId(), req.mencoes()));
        m.setTipo(ChatMensagem.TEXTO);
        m.setTexto(texto);
        m.setIdEnvio(idEnvio);
        m.setRespostaAId(req.respostaAId());
        m.setEnviadaEm(Instant.now(clock));
        ChatMensagemDTO enviada = publicador.publicar(m);
        if (req.respostaAId() == null) {
            return enviada;
        }
        // A prévia da resposta vem montada para quem enviou.
        return montador.mensagem(eu.getId(), m).comStatus(enviada.status());
    }

    /** Menções válidas: só quem participa da conversa, sem repetir e sem a própria pessoa. */
    private List<Long> mencionaveis(Long conversaId, Long euId, List<Long> pedidas) {
        if (pedidas == null || pedidas.isEmpty()) {
            return List.of();
        }
        java.util.Set<Long> participantes = participanteRepository.findByConversaIdAndSaiuEmIsNull(conversaId).stream()
                .map(ChatParticipante::getUsuarioId)
                .collect(java.util.stream.Collectors.toSet());
        return pedidas.stream().filter(java.util.Objects::nonNull).distinct()
                .filter(id -> !id.equals(euId) && participantes.contains(id))
                .toList();
    }

    /**
     * "Conversas" da ficha do cliente: o que foi falado dele nas conversas de que a pessoa participa.
     * Exige alçada sobre o cliente; conversa alheia nunca aparece, mesmo com alçada.
     */
    @Transactional(readOnly = true)
    public List<ChatMensagemDTO> mensagensDoCliente(Long clienteId) {
        Usuario eu = acesso.usuarioAtual();
        acesso.exigirCliente(clienteId);
        Map<Long, ChatParticipante> minhas = participanteRepository.findByUsuarioIdAndSaiuEmIsNull(eu.getId()).stream()
                .collect(Collectors.toMap(ChatParticipante::getConversaId, Function.identity()));
        if (minhas.isEmpty()) {
            return List.of();
        }
        List<ChatMensagem> lista = visiveis(minhas,
                mensagemRepository.doCliente(clienteId, minhas.keySet(), PageRequest.of(0, LIMITE_BUSCA)));
        return montador.mensagens(eu.getId(), lista);
    }

    /** Tira o que a pessoa limpou ("Limpar conversa" / "Apagar conversa"). */
    static List<ChatMensagem> visiveis(Map<Long, ChatParticipante> minhas, List<ChatMensagem> mensagens) {
        return mensagens.stream()
                .filter(m -> {
                    ChatParticipante p = minhas.get(m.getConversaId());
                    return p == null || p.ve(m.getId());
                })
                .toList();
    }

    @Transactional
    public void marcarEntreguesDoAtual(List<Long> mensagemIds) {
        marcarEntregues(acesso.usuarioAtual().getId(), mensagemIds);
    }

    /** Confirmação vinda do WebSocket: revalida o usuário (pode ter sido desativado depois de conectar). */
    @Transactional
    public void marcarEntreguesPeloSocket(Long usuarioId, List<Long> mensagemIds) {
        marcarEntregues(acesso.usuario(usuarioId).getId(), mensagemIds);
    }

    /** Confirmação de que a mensagem chegou ao aparelho. Só mexe nos recibos do próprio usuário. */
    @Transactional
    public void marcarEntregues(Long usuarioId, List<Long> mensagemIds) {
        if (mensagemIds == null || mensagemIds.isEmpty()) {
            return;
        }
        List<ChatRecibo> pendentes = reciboRepository
                .findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(usuarioId, mensagemIds);
        if (pendentes.isEmpty()) {
            return;
        }
        Instant agora = Instant.now(clock);
        pendentes.forEach(r -> r.setEntregueEm(agora));
        reciboRepository.saveAll(pendentes);
        avisarRemetentes(pendentes.stream().map(ChatRecibo::getMensagemId).toList());
    }

    @Transactional
    public void marcarLida(Long conversaId, Long ateMensagemId) {
        Usuario eu = acesso.usuarioAtual();
        ChatParticipante participacao = acesso.exigirParticipante(conversaId, eu.getId());
        Instant agora = Instant.now(clock);

        List<ChatRecibo> naoLidos = reciboRepository.findNaoLidosAte(eu.getId(), conversaId, ateMensagemId);
        for (ChatRecibo r : naoLidos) {
            if (r.getEntregueEm() == null) {
                r.setEntregueEm(agora);
            }
            r.setLidaEm(agora);
        }
        if (!naoLidos.isEmpty()) {
            reciboRepository.saveAll(naoLidos);
        }
        if (participacao.getUltimaLeituraMensagemId() == null || participacao.getUltimaLeituraMensagemId() < ateMensagemId) {
            participacao.setUltimaLeituraMensagemId(ateMensagemId);
            participacao.setUltimaLeituraEm(agora);
            participanteRepository.save(participacao);
        }
        // Outras abas do mesmo usuário zeram o contador.
        notificador.paraUsuario(eu.getId(), new ChatEvento("LEITURA",
                Map.of("conversaId", conversaId, "ateMensagemId", ateMensagemId)));
        if (!naoLidos.isEmpty()) {
            avisarRemetentes(naoLidos.stream().map(ChatRecibo::getMensagemId).toList());
        }
    }

    /** "Digitando…": não grava nada, só avisa os outros participantes. */
    public void digitando(Long usuarioId, Long conversaId) {
        Usuario eu = acesso.usuario(usuarioId);
        acesso.exigirParticipante(conversaId, eu.getId());
        Map<String, Object> dados = Map.of("conversaId", conversaId, "usuarioId", eu.getId(),
                "nome", eu.getNome() == null ? "" : eu.getNome());
        for (ChatParticipante p : participanteRepository.findByConversaIdAndSaiuEmIsNull(conversaId)) {
            if (!p.getUsuarioId().equals(eu.getId())) {
                notificador.paraUsuario(p.getUsuarioId(), new ChatEvento("DIGITANDO", dados));
            }
        }
    }

    // ---------------------------------------------------------------- apoio

    private void avisarRemetentes(Collection<Long> mensagemIds) {
        Set<Long> ids = new HashSet<>(mensagemIds);
        Map<Long, StatusEntrega> status = montador.resumir(ids);
        Map<Long, Map<Long, List<ReciboStatusDTO.Item>>> porRemetenteEConversa = new LinkedHashMap<>();
        for (ChatMensagem m : mensagemRepository.findAllById(ids)) {
            StatusEntrega s = status.getOrDefault(m.getId(), StatusEntrega.ENVIADA);
            porRemetenteEConversa
                    .computeIfAbsent(m.getRemetenteId(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(m.getConversaId(), k -> new ArrayList<>())
                    .add(new ReciboStatusDTO.Item(m.getId(), s.name()));
        }
        porRemetenteEConversa.forEach((remetente, porConversa) -> porConversa.forEach((conversaId, itens) ->
                notificador.paraUsuario(remetente, new ChatEvento("RECIBOS", new ReciboStatusDTO(conversaId, itens)))));
    }

    private static boolean temFoto(Usuario u) {
        return ChatMontador.temFoto(u);
    }
}
