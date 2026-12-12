package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.TipoConversa;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.Perfil;
import br.com.someli.domain.SetorResponsabilidade;
import br.com.someli.domain.Usuario;
import br.com.someli.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Grupos automáticos por setor. Quem está no grupo vem do perfil: FISCAL e SUPERVISOR_FISCAL no Fiscal,
 * DEPARTAMENTO_PESSOAL e SUPERVISOR_DP no Departamento Pessoal, CONTABIL e CONTADOR no Contábil,
 * FINANCEIRO no Financeiro; ADMIN, SOCIO e GERENTE entram em todos. Roda ao subir e de tempos em tempos.
 */
@Service
public class ChatSetorService {

    static final List<String> SETORES = List.of(SetorResponsabilidade.FISCAL, SetorResponsabilidade.DEPARTAMENTO_PESSOAL,
            SetorResponsabilidade.CONTABIL, SetorResponsabilidade.FINANCEIRO);

    private final ChatAcesso acesso;
    private final ChatConversaRepository conversaRepository;
    private final ChatParticipanteRepository participanteRepository;
    private final UsuarioRepository usuarioRepository;
    private final ChatNotificador notificador;
    private final Clock clock;

    public ChatSetorService(ChatAcesso acesso,
                            ChatConversaRepository conversaRepository,
                            ChatParticipanteRepository participanteRepository,
                            UsuarioRepository usuarioRepository,
                            ChatNotificador notificador,
                            Clock clock) {
        this.acesso = acesso;
        this.conversaRepository = conversaRepository;
        this.participanteRepository = participanteRepository;
        this.usuarioRepository = usuarioRepository;
        this.notificador = notificador;
        this.clock = clock;
    }

    public static List<String> setoresDo(Perfil perfil) {
        if (perfil == null) {
            return List.of();
        }
        return switch (perfil) {
            case FISCAL, SUPERVISOR_FISCAL -> List.of(SetorResponsabilidade.FISCAL);
            case DEPARTAMENTO_PESSOAL, SUPERVISOR_DP -> List.of(SetorResponsabilidade.DEPARTAMENTO_PESSOAL);
            case CONTABIL, CONTADOR -> List.of(SetorResponsabilidade.CONTABIL);
            case FINANCEIRO -> List.of(SetorResponsabilidade.FINANCEIRO);
            case ADMIN, SOCIO, GERENTE -> SETORES;
            default -> List.of();
        };
    }

    /** Devolve quantas participações mudaram (para o log do agendador; sem nomes). */
    @Transactional
    public int sincronizarTodos() {
        List<Usuario> elegiveis = usuarioRepository.findAll().stream().filter(acesso::podeUsar).toList();
        int mudancas = 0;
        for (String setor : SETORES) {
            Set<Long> esperados = elegiveis.stream()
                    .filter(u -> setoresDo(u.getPerfil()).contains(setor))
                    .map(Usuario::getId)
                    .collect(Collectors.toCollection(HashSet::new));
            mudancas += sincronizar(setor, esperados);
        }
        return mudancas;
    }

    private int sincronizar(String setor, Set<Long> esperados) {
        ChatConversa grupo = conversaRepository.findBySetor(setor).orElse(null);
        if (grupo == null) {
            if (esperados.isEmpty()) {
                return 0;
            }
            grupo = new ChatConversa();
            grupo.setTipo(TipoConversa.GRUPO);
            grupo.setSetor(setor);
            grupo.setNome(SetorResponsabilidade.label(setor));
            grupo.setUltimaMensagemEm(Instant.now(clock));
            grupo = conversaRepository.save(grupo);
        }
        Long conversaId = grupo.getId();
        Instant agora = Instant.now(clock);
        Map<Long, ChatParticipante> atuais = participanteRepository.findByConversaId(conversaId).stream()
                .collect(Collectors.toMap(ChatParticipante::getUsuarioId, Function.identity(), (a, b) -> a, LinkedHashMap::new));

        int mudancas = 0;
        for (Long id : esperados) {
            ChatParticipante p = atuais.get(id);
            if (p != null && p.getSaiuEm() == null) {
                continue;
            }
            if (p == null) {
                p = new ChatParticipante(conversaId, id, ChatParticipante.MEMBRO);
            }
            p.setSaiuEm(null);
            p.setEntrouEm(agora);
            participanteRepository.save(p);
            mudancas++;
        }
        for (ChatParticipante p : atuais.values()) {
            if (p.getSaiuEm() == null && !esperados.contains(p.getUsuarioId())) {
                p.setSaiuEm(agora);
                participanteRepository.save(p);
                notificador.paraUsuario(p.getUsuarioId(),
                        new ChatEvento("CONVERSA_REMOVIDA", Map.of("conversaId", conversaId)));
                mudancas++;
            }
        }
        if (mudancas > 0) {
            // Quem ficou no grupo recarrega a lista de conversas (novo grupo ou participantes mudaram).
            for (Long id : esperados) {
                notificador.paraUsuario(id, new ChatEvento("CONVERSAS_MUDARAM", Map.of("conversaId", conversaId)));
            }
        }
        return mudancas;
    }
}
