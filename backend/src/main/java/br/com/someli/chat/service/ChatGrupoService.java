package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.TipoConversa;
import br.com.someli.chat.dto.ChatConversaDTO;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.CriarGrupoRequest;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Grupos livres: quem cria é dono; só o dono renomeia, adiciona e remove; qualquer um sai.
 * Grupos de setor são mantidos pelo ChatSetorService e não aceitam essas mudanças manuais.
 * Quem entra num grupo vê o histórico inteiro dele (documentado em docs/CHAT_INTERNO.md).
 */
@Service
public class ChatGrupoService {

    private final ChatAcesso acesso;
    private final ChatConversaRepository conversaRepository;
    private final ChatParticipanteRepository participanteRepository;
    private final UsuarioRepository usuarioRepository;
    private final ChatPublicador publicador;
    private final ChatMontador montador;
    private final ChatNotificador notificador;
    private final Clock clock;

    public ChatGrupoService(ChatAcesso acesso,
                            ChatConversaRepository conversaRepository,
                            ChatParticipanteRepository participanteRepository,
                            UsuarioRepository usuarioRepository,
                            ChatPublicador publicador,
                            ChatMontador montador,
                            ChatNotificador notificador,
                            Clock clock) {
        this.acesso = acesso;
        this.conversaRepository = conversaRepository;
        this.participanteRepository = participanteRepository;
        this.usuarioRepository = usuarioRepository;
        this.publicador = publicador;
        this.montador = montador;
        this.notificador = notificador;
        this.clock = clock;
    }

    @Transactional
    public ChatConversaDTO criar(CriarGrupoRequest req) {
        Usuario eu = acesso.usuarioAtual();
        String nome = nomeValido(req.nome());
        List<Usuario> outros = pessoasValidas(req.participantes(), eu);
        if (outros.isEmpty()) {
            throw new RegraNegocioException("Escolha ao menos uma pessoa além de você");
        }

        ChatConversa grupo = new ChatConversa();
        grupo.setTipo(TipoConversa.GRUPO);
        grupo.setNome(nome);
        grupo.setCriadoPorId(eu.getId());
        grupo.setUltimaMensagemEm(Instant.now(clock));
        ChatConversa salvo = conversaRepository.save(grupo);

        List<ChatParticipante> participantes = new ArrayList<>();
        participantes.add(new ChatParticipante(salvo.getId(), eu.getId(), ChatParticipante.DONO));
        outros.forEach(u -> participantes.add(new ChatParticipante(salvo.getId(), u.getId(), ChatParticipante.MEMBRO)));
        participanteRepository.saveAll(participantes);

        avisarConversa(salvo, participantes);
        sistema(salvo, eu, eu.getNome() + " criou o grupo \"" + nome + "\"");
        return montador.conversa(salvo, participantes);
    }

    @Transactional
    public ChatConversaDTO renomear(Long conversaId, String nome) {
        Usuario eu = acesso.usuarioAtual();
        ChatConversa grupo = grupoEditavel(conversaId, eu);
        String novo = nomeValido(nome);
        if (!novo.equals(grupo.getNome())) {
            grupo.setNome(novo);
            conversaRepository.save(grupo);
            sistema(grupo, eu, eu.getNome() + " mudou o nome do grupo para \"" + novo + "\"");
        }
        List<ChatParticipante> ativos = participanteRepository.findByConversaIdAndSaiuEmIsNull(conversaId);
        avisarConversa(grupo, ativos);
        return montador.conversa(grupo, ativos);
    }

    @Transactional
    public ChatConversaDTO adicionar(Long conversaId, List<Long> usuarioIds) {
        Usuario eu = acesso.usuarioAtual();
        ChatConversa grupo = grupoEditavel(conversaId, eu);
        Instant agora = Instant.now(clock);
        List<Usuario> novos = new ArrayList<>();
        for (Usuario u : pessoasValidas(usuarioIds, eu)) {
            Optional<ChatParticipante> existente = participanteRepository.findByConversaIdAndUsuarioId(conversaId, u.getId());
            if (existente.isPresent() && existente.get().getSaiuEm() == null) {
                continue;
            }
            ChatParticipante p = existente.orElseGet(() -> new ChatParticipante(conversaId, u.getId(), ChatParticipante.MEMBRO));
            p.setSaiuEm(null);
            p.setPapel(ChatParticipante.MEMBRO);
            p.setEntrouEm(agora);
            participanteRepository.save(p);
            novos.add(u);
        }
        List<ChatParticipante> ativos = participanteRepository.findByConversaIdAndSaiuEmIsNull(conversaId);
        if (!novos.isEmpty()) {
            avisarConversa(grupo, ativos);
            sistema(grupo, eu, eu.getNome() + " adicionou " + juntar(novos));
        }
        return montador.conversa(grupo, ativos);
    }

    @Transactional
    public ChatConversaDTO remover(Long conversaId, Long usuarioId) {
        Usuario eu = acesso.usuarioAtual();
        ChatConversa grupo = grupoEditavel(conversaId, eu);
        if (eu.getId().equals(usuarioId)) {
            throw new RegraNegocioException("Para deixar o grupo, use Sair do grupo");
        }
        ChatParticipante p = participanteRepository.findByConversaIdAndUsuarioId(conversaId, usuarioId)
                .filter(x -> x.getSaiuEm() == null)
                .orElseThrow(() -> new RegraNegocioException("Esta pessoa não está no grupo"));
        p.setSaiuEm(Instant.now(clock));
        participanteRepository.save(p);
        notificador.paraUsuario(usuarioId, new ChatEvento("CONVERSA_REMOVIDA", Map.of("conversaId", conversaId)));

        Usuario removido = usuarioRepository.findById(usuarioId).orElse(null);
        sistema(grupo, eu, eu.getNome() + " removeu " + ChatMontador.nome(removido));
        List<ChatParticipante> ativos = participanteRepository.findByConversaIdAndSaiuEmIsNull(conversaId);
        avisarConversa(grupo, ativos);
        return montador.conversa(grupo, ativos);
    }

    @Transactional
    public void sair(Long conversaId) {
        Usuario eu = acesso.usuarioAtual();
        ChatParticipante minha = acesso.exigirParticipante(conversaId, eu.getId());
        ChatConversa grupo = grupoLivre(conversaId);
        minha.setSaiuEm(Instant.now(clock));
        participanteRepository.save(minha);

        List<ChatParticipante> restantes = participanteRepository.findByConversaIdAndSaiuEmIsNull(conversaId).stream()
                .filter(p -> !p.getUsuarioId().equals(eu.getId()))
                .toList();
        boolean temDono = restantes.stream().anyMatch(p -> ChatParticipante.DONO.equals(p.getPapel()));
        if (!temDono && !restantes.isEmpty()) {
            ChatParticipante maisAntigo = restantes.stream()
                    .min(Comparator.comparing(ChatParticipante::getEntrouEm, Comparator.nullsLast(Comparator.naturalOrder())))
                    .orElseThrow();
            maisAntigo.setPapel(ChatParticipante.DONO);
            participanteRepository.save(maisAntigo);
        }
        notificador.paraUsuario(eu.getId(), new ChatEvento("CONVERSA_REMOVIDA", Map.of("conversaId", conversaId)));
        if (!restantes.isEmpty()) {
            sistema(grupo, eu, eu.getNome() + " saiu do grupo");
            avisarConversa(grupo, restantes);
        }
    }

    // ---------------------------------------------------------------- apoio

    private ChatConversa grupoEditavel(Long conversaId, Usuario eu) {
        ChatParticipante minha = acesso.exigirParticipante(conversaId, eu.getId());
        ChatConversa grupo = grupoLivre(conversaId);
        if (!ChatParticipante.DONO.equals(minha.getPapel())) {
            throw new AcessoNegadoException("Só o dono do grupo pode fazer isso");
        }
        return grupo;
    }

    private ChatConversa grupoLivre(Long conversaId) {
        ChatConversa c = conversaRepository.findById(conversaId)
                .orElseThrow(() -> new AcessoNegadoException("Você não participa desta conversa"));
        if (c.getTipo() != TipoConversa.GRUPO) {
            throw new RegraNegocioException("Esta conversa não é um grupo");
        }
        if (c.getSetor() != null) {
            throw new RegraNegocioException("O grupo do setor é mantido automaticamente pelo perfil de cada pessoa");
        }
        return c;
    }

    private List<Usuario> pessoasValidas(List<Long> ids, Usuario eu) {
        List<Usuario> saida = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            if (id == null || id.equals(eu.getId())) {
                continue;
            }
            Usuario u = usuarioRepository.findById(id)
                    .orElseThrow(() -> new RegraNegocioException("Usuário não encontrado"));
            if (!acesso.podeUsar(u)) {
                throw new RegraNegocioException(ChatMontador.nome(u) + " não pode usar o chat");
            }
            saida.add(u);
        }
        return saida;
    }

    private static String nomeValido(String nome) {
        String n = nome == null ? "" : nome.strip().replaceAll("\\s+", " ");
        if (n.isEmpty()) {
            throw new RegraNegocioException("Dê um nome ao grupo");
        }
        if (n.length() > 80) {
            throw new RegraNegocioException("O nome tem no máximo 80 caracteres");
        }
        return n;
    }

    private static String juntar(List<Usuario> usuarios) {
        List<String> nomes = usuarios.stream().map(ChatMontador::nome).collect(Collectors.toList());
        if (nomes.size() == 1) {
            return nomes.get(0);
        }
        return String.join(", ", nomes.subList(0, nomes.size() - 1)) + " e " + nomes.get(nomes.size() - 1);
    }

    private void sistema(ChatConversa grupo, Usuario autor, String texto) {
        ChatMensagem m = new ChatMensagem();
        m.setConversaId(grupo.getId());
        m.setRemetenteId(autor.getId());
        m.setTipo(ChatMensagem.SISTEMA);
        m.setTexto(texto);
        publicador.publicar(m);
    }

    /** Lista de participantes e nome atualizados para quem está no grupo. */
    private void avisarConversa(ChatConversa grupo, List<ChatParticipante> ativos) {
        ChatConversaDTO dto = montador.conversa(grupo, ativos);
        for (ChatParticipante p : ativos) {
            notificador.paraUsuario(p.getUsuarioId(), new ChatEvento("CONVERSA_ATUALIZADA", dto));
        }
    }
}
