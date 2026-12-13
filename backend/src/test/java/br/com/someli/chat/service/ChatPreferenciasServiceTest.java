package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatFavorita;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.TipoConversa;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.ChatPreferenciasDTO;
import br.com.someli.chat.dto.PreferenciasConversaRequest;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatFavoritaRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static br.com.someli.chat.service.ChatAcessoTest.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatPreferenciasServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-12T15:00:00Z");

    @Mock private ChatAcesso acesso;
    @Mock private ChatParticipanteRepository participanteRepository;
    @Mock private ChatConversaRepository conversaRepository;
    @Mock private ChatMensagemRepository mensagemRepository;
    @Mock private ChatFavoritaRepository favoritaRepository;
    @Mock private ChatMontador montador;
    @Mock private ChatNotificador notificador;

    private ChatPreferenciasService service;
    private ChatParticipante minha;
    private ChatConversa conversa;

    @BeforeEach
    void setUp() {
        service = new ChatPreferenciasService(acesso, participanteRepository, conversaRepository, mensagemRepository,
                favoritaRepository, montador, notificador, Clock.fixed(AGORA, ZoneOffset.UTC));
        Usuario ana = usuario(1L, "Ana");
        when(acesso.usuarioAtual()).thenReturn(ana);
        minha = new ChatParticipante(10L, 1L, ChatParticipante.MEMBRO);
        when(acesso.exigirParticipante(10L, 1L)).thenReturn(minha);
        when(participanteRepository.save(any(ChatParticipante.class))).thenAnswer(inv -> inv.getArgument(0));
        conversa = new ChatConversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.GRUPO);
        when(conversaRepository.findById(10L)).thenReturn(Optional.of(conversa));
        when(participanteRepository.findByConversaIdAndSaiuEmIsNull(10L)).thenReturn(List.of(minha,
                new ChatParticipante(10L, 2L, ChatParticipante.MEMBRO)));
    }

    private static ChatMensagem msg(Long id, Long conversaId) {
        ChatMensagem m = new ChatMensagem();
        m.setId(id);
        m.setConversaId(conversaId);
        m.setRemetenteId(2L);
        m.setTipo(ChatMensagem.TEXTO);
        m.setTexto("Boleto pago");
        return m;
    }

    @Test
    void silenciar_oitoHoras_semana_sempre_eReativar() {
        ChatPreferenciasDTO r = service.preferencias(10L, new PreferenciasConversaRequest("OITO_HORAS", null, null));
        assertThat(r.silenciadoAte()).isEqualTo(AGORA.plus(Duration.ofHours(8)));
        r = service.preferencias(10L, new PreferenciasConversaRequest("UMA_SEMANA", null, null));
        assertThat(r.silenciadoAte()).isEqualTo(AGORA.plus(Duration.ofDays(7)));
        r = service.preferencias(10L, new PreferenciasConversaRequest("SEMPRE", null, null));
        assertThat(r.silenciadoAte()).isAfter(AGORA.plus(Duration.ofDays(3650)));
        r = service.preferencias(10L, new PreferenciasConversaRequest("NAO", null, null));
        assertThat(r.silenciadoAte()).isNull();
    }

    @Test
    void silenciar_valorDesconhecido_recusa() {
        assertThatThrownBy(() -> service.preferencias(10L, new PreferenciasConversaRequest("MES", null, null)))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void fixar_eArquivar_soMexemNoQueVeio_eAvisamOsOutrosAparelhosDaPessoa() {
        ChatPreferenciasDTO r = service.preferencias(10L, new PreferenciasConversaRequest(null, true, null));
        assertThat(r.fixada()).isTrue();
        assertThat(r.arquivada()).isFalse();
        r = service.preferencias(10L, new PreferenciasConversaRequest(null, null, true));
        assertThat(r.fixada()).isTrue();
        assertThat(r.arquivada()).isTrue();
        verify(notificador, times(2)).paraUsuario(eq(1L), any(ChatEvento.class));
        verify(notificador, never()).paraUsuario(eq(2L), any());
    }

    @Test
    void fixar_maisQueTres_recusa() {
        when(participanteRepository.countByUsuarioIdAndFixadaEmIsNotNullAndSaiuEmIsNull(1L)).thenReturn(3L);
        assertThatThrownBy(() -> service.preferencias(10L, new PreferenciasConversaRequest(null, true, null)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("3 conversas");
    }

    @Test
    void preferencias_foraDaConversa_recusa() {
        doThrow(new AcessoNegadoException("Você não participa desta conversa")).when(acesso).exigirParticipante(10L, 1L);
        assertThatThrownBy(() -> service.preferencias(10L, new PreferenciasConversaRequest("NAO", null, null)))
                .isInstanceOf(AcessoNegadoException.class);
        verify(participanteRepository, never()).save(any());
    }

    @Test
    void fixarMensagem_avisaTodosOsParticipantes() {
        when(mensagemRepository.findById(50L)).thenReturn(Optional.of(msg(50L, 10L)));
        service.fixarMensagem(10L, 50L);
        assertThat(conversa.getMensagemFixadaId()).isEqualTo(50L);
        verify(conversaRepository).save(conversa);
        verify(notificador).paraUsuario(eq(1L), any(ChatEvento.class));
        verify(notificador).paraUsuario(eq(2L), any(ChatEvento.class));
    }

    @Test
    void fixarMensagem_deOutraConversa_apagadaOuDoSistema_recusa() {
        when(mensagemRepository.findById(51L)).thenReturn(Optional.of(msg(51L, 99L)));
        ChatMensagem apagada = msg(52L, 10L);
        apagada.setApagadaEm(AGORA);
        when(mensagemRepository.findById(52L)).thenReturn(Optional.of(apagada));
        ChatMensagem sistema = msg(53L, 10L);
        sistema.setTipo(ChatMensagem.SISTEMA);
        when(mensagemRepository.findById(53L)).thenReturn(Optional.of(sistema));
        for (Long id : List.of(51L, 52L, 53L, 54L)) {
            assertThatThrownBy(() -> service.fixarMensagem(10L, id)).isInstanceOf(RegraNegocioException.class);
        }
        verify(conversaRepository, never()).save(any());
    }

    @Test
    void desafixarMensagem() {
        conversa.setMensagemFixadaId(50L);
        service.fixarMensagem(10L, null);
        assertThat(conversa.getMensagemFixadaId()).isNull();
    }

    @Test
    void fixarMensagem_foraDaConversa_recusa() {
        doThrow(new AcessoNegadoException("Você não participa desta conversa")).when(acesso).exigirParticipante(10L, 1L);
        assertThatThrownBy(() -> service.fixarMensagem(10L, 50L)).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void favoritar_alterna() {
        when(mensagemRepository.findById(50L)).thenReturn(Optional.of(msg(50L, 10L)));
        when(favoritaRepository.findByUsuarioIdAndMensagemId(1L, 50L)).thenReturn(Optional.empty());
        assertThat(service.favoritar(50L)).isTrue();
        ArgumentCaptor<ChatFavorita> salva = ArgumentCaptor.forClass(ChatFavorita.class);
        verify(favoritaRepository).save(salva.capture());
        assertThat(salva.getValue().getUsuarioId()).isEqualTo(1L);

        ChatFavorita existente = new ChatFavorita(1L, 50L, AGORA);
        when(favoritaRepository.findByUsuarioIdAndMensagemId(1L, 50L)).thenReturn(Optional.of(existente));
        assertThat(service.favoritar(50L)).isFalse();
        verify(favoritaRepository).delete(existente);
    }

    @Test
    void favoritar_mensagemDeConversaAlheiaOuInexistente_respondeIgual() {
        when(mensagemRepository.findById(60L)).thenReturn(Optional.of(msg(60L, 99L)));
        doThrow(new AcessoNegadoException("Você não participa desta conversa")).when(acesso).exigirParticipante(99L, 1L);
        when(mensagemRepository.findById(61L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.favoritar(60L)).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> service.favoritar(61L)).isInstanceOf(AcessoNegadoException.class);
        verify(favoritaRepository, never()).save(any());
    }

    @Test
    void favoritas_soDasConversasEmQueAPessoaEsta() {
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L)).thenReturn(List.of(minha));
        when(favoritaRepository.mensagensDoUsuario(eq(1L), any(), any())).thenReturn(List.of(msg(50L, 10L)));
        service.favoritas();
        verify(favoritaRepository).mensagensDoUsuario(eq(1L), org.mockito.ArgumentMatchers.argThat(ids -> ids.size() == 1 && ids.contains(10L)), any());
        verify(montador).mensagens(eq(1L), any());
    }

    @Test
    void favoritas_semConversas_vazio() {
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L)).thenReturn(List.of());
        assertThat(service.favoritas()).isEmpty();
        assertThat(service.idsFavoritas()).isEmpty();
        verify(favoritaRepository, never()).idsDoUsuario(anyLong(), any());
    }

    @Test
    void favoritas_deMensagensLimpas_naoAparecem() {
        minha.setLimpaAteId(50L);
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L)).thenReturn(List.of(minha));
        when(favoritaRepository.mensagensDoUsuario(eq(1L), any(), any())).thenReturn(List.of(msg(51L, 10L), msg(50L, 10L)));
        when(favoritaRepository.idsDoUsuario(eq(1L), any())).thenReturn(List.of(51L, 50L));

        service.favoritas();

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<List<br.com.someli.chat.domain.ChatMensagem>> lista =
                org.mockito.ArgumentCaptor.forClass(List.class);
        verify(montador).mensagens(eq(1L), lista.capture());
        assertThat(lista.getValue()).extracting(br.com.someli.chat.domain.ChatMensagem::getId).containsExactly(51L);
    }
}
