package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.TipoConversa;
import br.com.someli.chat.dto.ChatConversaDTO;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.CriarGrupoRequest;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.chat.repository.ChatReacaoRepository;
import br.com.someli.chat.repository.ChatReciboRepository;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatGrupoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T15:30:00Z");

    @Mock private ChatAcesso acesso;
    @Mock private ChatConversaRepository conversaRepository;
    @Mock private ChatParticipanteRepository participanteRepository;
    @Mock private ChatMensagemRepository mensagemRepository;
    @Mock private ChatReciboRepository reciboRepository;
    @Mock private ChatReacaoRepository reacaoRepository;
    @Mock private br.com.someli.chat.repository.ChatAnexoRepository anexoRepository;
    @Mock private br.com.someli.repository.ClienteRepository clienteRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ChatNotificador notificador;

    private ChatGrupoService service;
    private Usuario ana;
    private Usuario bruno;
    private Usuario carla;
    private ChatConversa grupo;
    private List<ChatParticipante> membros;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(AGORA, ZoneOffset.UTC);
        ChatMontador montador = new ChatMontador(usuarioRepository, reciboRepository, mensagemRepository, reacaoRepository, anexoRepository, clienteRepository);
        ChatPublicador publicador = new ChatPublicador(participanteRepository, reciboRepository, mensagemRepository,
                conversaRepository, notificador, montador, clock);
        service = new ChatGrupoService(acesso, conversaRepository, participanteRepository, usuarioRepository,
                publicador, montador, notificador, clock);
        ana = usuario(1L, "Ana");
        bruno = usuario(2L, "Bruno");
        carla = usuario(3L, "Carla");
        when(acesso.usuarioAtual()).thenReturn(ana);
        when(acesso.podeUsar(any())).thenReturn(true);
        for (Usuario u : List.of(ana, bruno, carla)) {
            when(usuarioRepository.findById(u.getId())).thenReturn(Optional.of(u));
        }
        when(usuarioRepository.findAllById(anyCollection())).thenReturn(List.of(ana, bruno, carla));

        grupo = new ChatConversa();
        grupo.setId(50L);
        grupo.setTipo(TipoConversa.GRUPO);
        grupo.setNome("Fechamento");
        when(conversaRepository.findById(50L)).thenReturn(Optional.of(grupo));
        when(conversaRepository.save(any(ChatConversa.class))).thenAnswer(inv -> {
            ChatConversa c = inv.getArgument(0);
            if (c.getId() == null) c.setId(50L);
            return c;
        });
        ChatParticipante donoAna = new ChatParticipante(50L, 1L, ChatParticipante.DONO);
        donoAna.setEntrouEm(AGORA.minusSeconds(100));
        ChatParticipante membroBruno = new ChatParticipante(50L, 2L, ChatParticipante.MEMBRO);
        membroBruno.setEntrouEm(AGORA.minusSeconds(50));
        membros = new ArrayList<>(List.of(donoAna, membroBruno));
        when(acesso.exigirParticipante(50L, 1L)).thenReturn(donoAna);
        when(participanteRepository.findByConversaIdAndSaiuEmIsNull(50L))
                .thenAnswer(inv -> membros.stream().filter(p -> p.getSaiuEm() == null).toList());
        when(participanteRepository.findByConversaIdAndUsuarioId(eq(50L), any()))
                .thenAnswer(inv -> membros.stream().filter(p -> p.getUsuarioId().equals(inv.getArgument(1))).findFirst());
        when(participanteRepository.save(any(ChatParticipante.class))).thenAnswer(inv -> {
            ChatParticipante p = inv.getArgument(0);
            if (!membros.contains(p)) membros.add(p);
            return p;
        });
        when(mensagemRepository.save(any(ChatMensagem.class))).thenAnswer(inv -> {
            ChatMensagem m = inv.getArgument(0);
            if (m.getId() == null) m.setId(700L);
            return m;
        });
    }

    @Test
    void criar_quemCriaEDono_osOutrosMembros_eRegistraMensagemDeSistema() {
        when(participanteRepository.findByConversaIdAndSaiuEmIsNull(50L)).thenReturn(List.of());
        ChatConversaDTO dto = service.criar(new CriarGrupoRequest("  Fechamento  ", List.of(2L, 3L, 2L, 1L)));

        assertThat(dto.nome()).isEqualTo("Fechamento");
        assertThat(dto.tipo()).isEqualTo("GRUPO");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatParticipante>> salvos = ArgumentCaptor.forClass(List.class);
        verify(participanteRepository).saveAll(salvos.capture());
        assertThat(salvos.getValue()).extracting(ChatParticipante::getUsuarioId).containsExactly(1L, 2L, 3L);
        assertThat(salvos.getValue().get(0).getPapel()).isEqualTo(ChatParticipante.DONO);
        assertThat(salvos.getValue().get(1).getPapel()).isEqualTo(ChatParticipante.MEMBRO);

        ArgumentCaptor<ChatMensagem> sistema = ArgumentCaptor.forClass(ChatMensagem.class);
        verify(mensagemRepository).save(sistema.capture());
        assertThat(sistema.getValue().getTipo()).isEqualTo(ChatMensagem.SISTEMA);
        assertThat(sistema.getValue().getTexto()).isEqualTo("Ana criou o grupo \"Fechamento\"");
    }

    @Test
    void criar_comPessoaQueNaoPodeUsarOChat_recusa() {
        when(acesso.podeUsar(carla)).thenReturn(false);
        assertThatThrownBy(() -> service.criar(new CriarGrupoRequest("Fechamento", List.of(2L, 3L))))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("Carla");
        verify(conversaRepository, never()).save(any());
    }

    @Test
    void criar_soConsigoMesmo_recusa() {
        assertThatThrownBy(() -> service.criar(new CriarGrupoRequest("Eu", List.of(1L))))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void renomear_soODono() {
        service.renomear(50L, "Fechamento 2026");
        assertThat(grupo.getNome()).isEqualTo("Fechamento 2026");

        when(acesso.exigirParticipante(50L, 1L)).thenReturn(new ChatParticipante(50L, 1L, ChatParticipante.MEMBRO));
        assertThatThrownBy(() -> service.renomear(50L, "Outro")).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void grupoDeSetor_naoSeRenomeia_nemSeSai_nemSeMexeNosMembros() {
        grupo.setSetor("FISCAL");
        assertThatThrownBy(() -> service.renomear(50L, "X")).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.sair(50L)).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.adicionar(50L, List.of(3L))).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.remover(50L, 2L)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void conversaDireta_naoEGrupo() {
        grupo.setTipo(TipoConversa.DIRETA);
        assertThatThrownBy(() -> service.adicionar(50L, List.of(3L))).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void adicionar_reativaQuemTinhaSaido_eIgnoraQuemJaEsta() {
        ChatParticipante carlaAntiga = new ChatParticipante(50L, 3L, ChatParticipante.MEMBRO);
        carlaAntiga.setSaiuEm(AGORA.minusSeconds(500));
        membros.add(carlaAntiga);

        service.adicionar(50L, List.of(2L, 3L));

        assertThat(carlaAntiga.getSaiuEm()).isNull();
        assertThat(carlaAntiga.getEntrouEm()).isEqualTo(AGORA);
        ArgumentCaptor<ChatMensagem> sistema = ArgumentCaptor.forClass(ChatMensagem.class);
        verify(mensagemRepository).save(sistema.capture());
        assertThat(sistema.getValue().getTexto()).isEqualTo("Ana adicionou Carla");
        verify(notificador, org.mockito.Mockito.atLeastOnce()).paraUsuario(eq(3L), any(ChatEvento.class));
    }

    @Test
    void adicionar_porQuemNaoEDono_nega() {
        when(acesso.exigirParticipante(50L, 1L)).thenReturn(new ChatParticipante(50L, 1L, ChatParticipante.MEMBRO));
        assertThatThrownBy(() -> service.adicionar(50L, List.of(3L))).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void remover_marcaASaida_eAvisaQuemSaiu() {
        service.remover(50L, 2L);

        assertThat(membros.get(1).getSaiuEm()).isEqualTo(AGORA);
        ArgumentCaptor<ChatEvento> ev = ArgumentCaptor.forClass(ChatEvento.class);
        verify(notificador, org.mockito.Mockito.atLeastOnce()).paraUsuario(eq(2L), ev.capture());
        assertThat(ev.getAllValues()).extracting(ChatEvento::tipo).contains("CONVERSA_REMOVIDA");
    }

    @Test
    void remover_aSiMesmo_recusa() {
        assertThatThrownBy(() -> service.remover(50L, 1L)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void sair_ultimoDono_passaODonoParaQuemEstaHaMaisTempo() {
        service.sair(50L);

        assertThat(membros.get(0).getSaiuEm()).isEqualTo(AGORA);
        assertThat(membros.get(1).getPapel()).isEqualTo(ChatParticipante.DONO);
    }
}
