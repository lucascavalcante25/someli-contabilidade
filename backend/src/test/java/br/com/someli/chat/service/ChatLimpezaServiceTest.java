package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatLimpezaServiceTest {

    @Mock private ChatAcesso acesso;
    @Mock private ChatParticipanteRepository participanteRepository;
    @Mock private ChatMensagemRepository mensagemRepository;
    @Mock private ChatService chatService;
    @Mock private ChatNotificador notificador;
    @Mock private ChatHistoricoRegistro historico;

    private ChatLimpezaService service;
    private ChatParticipante minha;

    @BeforeEach
    void setUp() {
        service = new ChatLimpezaService(acesso, participanteRepository, mensagemRepository, chatService, notificador, historico);
        Usuario ana = new Usuario();
        ana.setId(1L);
        when(acesso.usuarioAtual()).thenReturn(ana);
        minha = new ChatParticipante(10L, 1L, ChatParticipante.MEMBRO);
        minha.setFixadaEm(Instant.parse("2026-12-10T10:00:00Z"));
        minha.setArquivadaEm(Instant.parse("2026-12-10T10:00:00Z"));
        when(acesso.exigirParticipante(10L, 1L)).thenReturn(minha);
        ChatMensagem ultima = new ChatMensagem();
        ultima.setId(500L);
        ultima.setConversaId(10L);
        when(mensagemRepository.findTopByConversaIdOrderByIdDesc(10L)).thenReturn(Optional.of(ultima));
    }

    @Test
    void limpar_escondeOHistoricoSoParaMim_eMantemAConversaNaLista() {
        service.limpar(10L, false);

        assertThat(minha.getLimpaAteId()).isEqualTo(500L);
        assertThat(minha.isEscondida()).isFalse();
        assertThat(minha.getFixadaEm()).isNotNull();
        verify(participanteRepository).save(minha);
        verify(chatService).marcarLida(10L, 500L);
        verify(historico).conversa(10L, 1L, false, 500L);
        ArgumentCaptor<ChatEvento> evento = ArgumentCaptor.forClass(ChatEvento.class);
        verify(notificador).paraUsuario(org.mockito.ArgumentMatchers.eq(1L), evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo("CONVERSA_LIMPA");
        assertThat(evento.getValue().dados()).isEqualTo(Map.of("conversaId", 10L, "ateId", 500L, "apagada", false));
    }

    @Test
    void apagar_limpa_tiraDaLista_eDesfazFixarEArquivar() {
        service.limpar(10L, true);

        assertThat(minha.getLimpaAteId()).isEqualTo(500L);
        assertThat(minha.isEscondida()).isTrue();
        assertThat(minha.getFixadaEm()).isNull();
        assertThat(minha.getArquivadaEm()).isNull();
        verify(participanteRepository).save(minha);
    }

    @Test
    void conversaSemMensagens_apagarSoEsconde() {
        when(mensagemRepository.findTopByConversaIdOrderByIdDesc(10L)).thenReturn(Optional.empty());

        service.limpar(10L, true);

        assertThat(minha.getLimpaAteId()).isNull();
        assertThat(minha.isEscondida()).isTrue();
        verify(chatService, never()).marcarLida(anyLong(), anyLong());
    }

    @Test
    void conversaAlheia_naoMexeEmNada() {
        doThrow(new AcessoNegadoException("Você não participa desta conversa")).when(acesso).exigirParticipante(99L, 1L);

        assertThatThrownBy(() -> service.limpar(99L, true)).isInstanceOf(AcessoNegadoException.class);
        verify(participanteRepository, never()).save(any());
        verify(notificador, never()).paraUsuario(anyLong(), any());
    }

    @Test
    void participante_veSoOQueChegouDepoisDeLimpar() {
        minha.setLimpaAteId(500L);
        assertThat(minha.ve(500L)).isFalse();
        assertThat(minha.ve(501L)).isTrue();
        assertThat(new ChatParticipante(10L, 2L, ChatParticipante.MEMBRO).ve(1L)).isTrue();
    }
}
