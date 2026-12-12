package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.Perfil;
import br.com.someli.domain.Usuario;
import br.com.someli.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static br.com.someli.chat.service.ChatAcessoTest.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatSetorServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T15:30:00Z");

    @Mock private ChatAcesso acesso;
    @Mock private ChatConversaRepository conversaRepository;
    @Mock private ChatParticipanteRepository participanteRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ChatNotificador notificador;

    private ChatSetorService service;
    private final List<ChatParticipante> participantes = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new ChatSetorService(acesso, conversaRepository, participanteRepository, usuarioRepository,
                notificador, Clock.fixed(AGORA, ZoneOffset.UTC));
        when(acesso.podeUsar(any())).thenReturn(true);
        when(conversaRepository.findBySetor(anyString())).thenReturn(Optional.empty());
        when(conversaRepository.save(any(ChatConversa.class))).thenAnswer(inv -> {
            ChatConversa c = inv.getArgument(0);
            if (c.getId() == null) c.setId(80L + c.getSetor().length());
            return c;
        });
        when(participanteRepository.findByConversaId(any())).thenAnswer(inv -> participantes.stream()
                .filter(p -> p.getConversaId().equals(inv.getArgument(0))).toList());
        when(participanteRepository.save(any(ChatParticipante.class))).thenAnswer(inv -> {
            ChatParticipante p = inv.getArgument(0);
            if (!participantes.contains(p)) participantes.add(p);
            return p;
        });
    }

    @Test
    void setoresDoPerfil() {
        assertThat(ChatSetorService.setoresDo(Perfil.FISCAL)).containsExactly("FISCAL");
        assertThat(ChatSetorService.setoresDo(Perfil.SUPERVISOR_DP)).containsExactly("DEPARTAMENTO_PESSOAL");
        assertThat(ChatSetorService.setoresDo(Perfil.GERENTE)).hasSize(4);
        assertThat(ChatSetorService.setoresDo(Perfil.ATENDIMENTO)).isEmpty();
        assertThat(ChatSetorService.setoresDo(null)).isEmpty();
    }

    @Test
    void criaOGrupoDoSetorComQuemEDoSetorEOsGestores_eNaoCriaGrupoVazio() {
        Usuario fiscal = usuario(1L, "Ana");
        Usuario gerente = usuario(2L, "Gil");
        gerente.setPerfil(Perfil.GERENTE);
        Usuario atendimento = usuario(3L, "Téo");
        atendimento.setPerfil(Perfil.ATENDIMENTO);
        when(usuarioRepository.findAll()).thenReturn(List.of(fiscal, gerente, atendimento));

        service.sincronizarTodos();

        ArgumentCaptor<ChatConversa> criadas = ArgumentCaptor.forClass(ChatConversa.class);
        verify(conversaRepository, org.mockito.Mockito.atLeastOnce()).save(criadas.capture());
        List<ChatConversa> grupos = criadas.getAllValues();
        // O gerente entra em todos os setores; o fiscal só no Fiscal.
        assertThat(grupos).extracting(ChatConversa::getSetor)
                .containsExactlyInAnyOrder("FISCAL", "DEPARTAMENTO_PESSOAL", "CONTABIL", "FINANCEIRO");
        ChatConversa fiscalGrupo = grupos.stream().filter(g -> "FISCAL".equals(g.getSetor())).findFirst().orElseThrow();
        assertThat(fiscalGrupo.getNome()).isEqualTo("Fiscal");
        assertThat(participantes.stream().filter(p -> p.getConversaId().equals(fiscalGrupo.getId())))
                .extracting(ChatParticipante::getUsuarioId).containsExactlyInAnyOrder(1L, 2L);
        assertThat(participantes).extracting(ChatParticipante::getUsuarioId).doesNotContain(3L);
    }

    @Test
    void semNinguemDoSetor_naoCriaGrupo() {
        Usuario atendimento = usuario(3L, "Téo");
        atendimento.setPerfil(Perfil.ATENDIMENTO);
        when(usuarioRepository.findAll()).thenReturn(List.of(atendimento));
        service.sincronizarTodos();
        verify(conversaRepository, never()).save(any());
    }

    @Test
    void quemMudouDeSetorOuFoiDesativado_sai_eQuemVoltou_reentra() {
        ChatConversa fiscal = new ChatConversa();
        fiscal.setId(90L);
        fiscal.setSetor("FISCAL");
        when(conversaRepository.findBySetor("FISCAL")).thenReturn(Optional.of(fiscal));
        Usuario ana = usuario(1L, "Ana");
        ana.setPerfil(Perfil.CONTABIL);
        Usuario bruno = usuario(2L, "Bruno");
        Usuario carla = usuario(3L, "Carla");
        carla.setAtivo(false);
        when(acesso.podeUsar(carla)).thenReturn(false);
        when(usuarioRepository.findAll()).thenReturn(List.of(ana, bruno, carla));
        ChatParticipante pAna = new ChatParticipante(90L, 1L, ChatParticipante.MEMBRO);
        ChatParticipante pBruno = new ChatParticipante(90L, 2L, ChatParticipante.MEMBRO);
        pBruno.setSaiuEm(AGORA.minusSeconds(3600));
        ChatParticipante pCarla = new ChatParticipante(90L, 3L, ChatParticipante.MEMBRO);
        participantes.addAll(List.of(pAna, pBruno, pCarla));

        service.sincronizarTodos();

        assertThat(pAna.getSaiuEm()).isEqualTo(AGORA);
        assertThat(pCarla.getSaiuEm()).isEqualTo(AGORA);
        assertThat(pBruno.getSaiuEm()).isNull();
        ArgumentCaptor<br.com.someli.chat.dto.ChatEvento> ev = ArgumentCaptor.forClass(br.com.someli.chat.dto.ChatEvento.class);
        verify(notificador, org.mockito.Mockito.atLeastOnce()).paraUsuario(eq(1L), ev.capture());
        assertThat(ev.getAllValues()).extracting(br.com.someli.chat.dto.ChatEvento::tipo).contains("CONVERSA_REMOVIDA");
    }
}
