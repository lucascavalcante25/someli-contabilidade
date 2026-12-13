package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.ChatReacao;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.chat.repository.ChatReacaoRepository;
import br.com.someli.chat.repository.ChatReciboRepository;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.LimiteRequisicoesException;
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
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static br.com.someli.chat.service.ChatAcessoTest.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatMensagemAcoesServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T15:30:00Z");

    @Mock private ChatAcesso acesso;
    @Mock private ChatMensagemRepository mensagemRepository;
    @Mock private ChatReacaoRepository reacaoRepository;
    @Mock private br.com.someli.chat.repository.ChatAnexoRepository anexoRepository;
    @Mock private br.com.someli.repository.ClienteRepository clienteRepository;
    @Mock private ChatParticipanteRepository participanteRepository;
    @Mock private ChatReciboRepository reciboRepository;
    @Mock private ChatConversaRepository conversaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ChatNotificador notificador;
    @Mock private ChatRateLimiter rateLimiter;
    @Mock private ChatAnexoService anexoService;
    @Mock private ChatHistoricoRegistro historico;

    private ChatMensagemAcoesService service;
    private Usuario ana;
    private ChatMensagem minha;
    private ChatMensagem dele;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(AGORA, ZoneOffset.UTC);
        ChatMontador montador = new ChatMontador(usuarioRepository, reciboRepository, mensagemRepository, reacaoRepository, anexoRepository, clienteRepository);
        ChatPublicador publicador = new ChatPublicador(participanteRepository, reciboRepository, mensagemRepository,
                conversaRepository, notificador, montador, clock);
        service = new ChatMensagemAcoesService(acesso, mensagemRepository, reacaoRepository, publicador, montador,
                rateLimiter, anexoService, historico, clock, 15);
        ana = usuario(1L, "Ana");
        when(acesso.usuarioAtual()).thenReturn(ana);
        when(usuarioRepository.findAllById(anyCollection())).thenReturn(List.of(ana, usuario(2L, "Bruno")));
        when(participanteRepository.findByConversaIdAndSaiuEmIsNull(anyLong())).thenAnswer(inv -> List.of(
                new ChatParticipante(inv.getArgument(0), 1L, ChatParticipante.MEMBRO),
                new ChatParticipante(inv.getArgument(0), 2L, ChatParticipante.MEMBRO)));
        minha = ChatMontadorTest.msg(100L, 1L, "Bom dia");
        minha.setEnviadaEm(AGORA.minus(Duration.ofMinutes(5)));
        dele = ChatMontadorTest.msg(101L, 2L, "Oi");
        when(mensagemRepository.findById(100L)).thenReturn(Optional.of(minha));
        when(mensagemRepository.findById(101L)).thenReturn(Optional.of(dele));
        AtomicLong ids = new AtomicLong(900);
        when(mensagemRepository.save(any(ChatMensagem.class))).thenAnswer(inv -> {
            ChatMensagem m = inv.getArgument(0);
            if (m.getId() == null) m.setId(ids.incrementAndGet());
            return m;
        });
    }

    // ------------------------------------------------------------ reações

    @Test
    void reagir_semReacaoAnterior_grava_eAvisaTodos() {
        service.reagir(101L, "👍");
        ArgumentCaptor<ChatReacao> r = ArgumentCaptor.forClass(ChatReacao.class);
        verify(reacaoRepository).save(r.capture());
        assertThat(r.getValue().getEmoji()).isEqualTo("👍");
        assertThat(r.getValue().getUsuarioId()).isEqualTo(1L);
        verifyAtualizadaPara(1L, 2L);
    }

    @Test
    void reagir_mesmoEmoji_tiraAReacao() {
        when(reacaoRepository.findByMensagemIdAndUsuarioId(101L, 1L)).thenReturn(List.of(new ChatReacao(101L, 1L, "👍")));
        service.reagir(101L, "👍");
        verify(reacaoRepository).deleteAll(any());
        verify(reacaoRepository, never()).save(any());
    }

    @Test
    void reagir_outroEmoji_trocaAReacao() {
        when(reacaoRepository.findByMensagemIdAndUsuarioId(101L, 1L)).thenReturn(List.of(new ChatReacao(101L, 1L, "👍")));
        service.reagir(101L, "❤️");
        verify(reacaoRepository).deleteAll(any());
        verify(reacaoRepository).save(any(ChatReacao.class));
    }

    @Test
    void reagir_comTextoEmVezDeEmoji_recusa() {
        assertThatThrownBy(() -> service.reagir(101L, "abc")).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.reagir(101L, "<b>")).isInstanceOf(RegraNegocioException.class);
        verify(reacaoRepository, never()).save(any());
    }

    @Test
    void reagir_mensagemApagada_recusa() {
        dele.setApagadaEm(AGORA);
        assertThatThrownBy(() -> service.reagir(101L, "👍")).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void reagir_foraDaConversa_nega_semRevelarAMensagem() {
        doThrow(new AcessoNegadoException("Você não participa desta conversa")).when(acesso).exigirParticipante(10L, 1L);
        assertThatThrownBy(() -> service.reagir(101L, "👍")).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> service.reagir(999L, "👍")).isInstanceOf(AcessoNegadoException.class);
        verify(reacaoRepository, never()).save(any());
    }

    // ------------------------------------------------------------ editar

    @Test
    void editar_propriaDentroDoPrazo_gravaTextoEHora() {
        var dto = service.editar(100L, "  Bom dia, pessoal  ");
        assertThat(minha.getTexto()).isEqualTo("Bom dia, pessoal");
        assertThat(minha.getEditadaEm()).isEqualTo(AGORA);
        assertThat(dto.editadaEm()).isEqualTo(AGORA);
        verifyAtualizadaPara(1L, 2L);
    }

    @Test
    void editar_guardaOTextoAnteriorNoArquivo() {
        service.editar(100L, "Bom dia, pessoal");
        verify(historico).editada(minha, "Bom dia", 1L);
    }

    @Test
    void editar_semMudanca_naoGuardaNada() {
        service.editar(100L, "Bom dia");
        verify(historico, never()).editada(any(), any(), anyLong());
    }

    @Test
    void editar_deOutraPessoa_nega() {
        assertThatThrownBy(() -> service.editar(101L, "mudei")).isInstanceOf(AcessoNegadoException.class);
        assertThat(dele.getTexto()).isEqualTo("Oi");
    }

    @Test
    void editar_depoisDoPrazo_recusa() {
        minha.setEnviadaEm(AGORA.minus(Duration.ofMinutes(16)));
        assertThatThrownBy(() -> service.editar(100L, "mudei")).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void editar_apagada_recusa() {
        minha.setApagadaEm(AGORA);
        assertThatThrownBy(() -> service.editar(100L, "mudei")).isInstanceOf(RegraNegocioException.class);
    }

    // ------------------------------------------------------------ apagar

    @Test
    void apagar_propria_limpaTexto_tiraReacoes_eAvisaTodos() {
        var dto = service.apagar(100L);
        assertThat(minha.getApagadaEm()).isEqualTo(AGORA);
        assertThat(minha.getTexto()).isNull();
        assertThat(dto.apagada()).isTrue();
        verify(reacaoRepository).deleteByMensagemId(100L);
        verifyAtualizadaPara(1L, 2L);
    }

    @Test
    void apagar_guardaOTextoNoArquivoAntesDeLimpar() {
        service.apagar(100L);
        verify(historico).apagada(minha, "Bom dia", 1L);
    }

    @Test
    void apagar_deOutraPessoa_nega() {
        assertThatThrownBy(() -> service.apagar(101L)).isInstanceOf(AcessoNegadoException.class);
        assertThat(dele.getApagadaEm()).isNull();
        verify(historico, never()).apagada(any(), any(), anyLong());
    }

    // ------------------------------------------------------------ encaminhar

    @Test
    void encaminhar_criaUmaMensagemMarcadaEmCadaConversa() {
        var lista = service.encaminhar(101L, List.of(20L, 30L, 20L));

        assertThat(lista).hasSize(2);
        assertThat(lista).allSatisfy(m -> {
            assertThat(m.encaminhada()).isTrue();
            assertThat(m.texto()).isEqualTo("Oi");
            assertThat(m.remetenteId()).isEqualTo(1L);
        });
        assertThat(lista).extracting(m -> m.conversaId()).containsExactly(20L, 30L);
        verify(acesso).exigirParticipante(20L, 1L);
        verify(acesso).exigirParticipante(30L, 1L);
        verify(rateLimiter, times(2)).consumir(1L);
    }

    @Test
    void encaminhar_paraConversaDaQualNaoParticipa_naoGravaNada() {
        doThrow(new AcessoNegadoException("Você não participa desta conversa")).when(acesso).exigirParticipante(30L, 1L);
        assertThatThrownBy(() -> service.encaminhar(101L, List.of(20L, 30L))).isInstanceOf(AcessoNegadoException.class);
        verify(mensagemRepository, never()).save(any());
    }

    @Test
    void encaminhar_acimaDoLimite_naoGrava() {
        doThrow(new LimiteRequisicoesException("Muitas mensagens")).when(rateLimiter).consumir(1L);
        assertThatThrownBy(() -> service.encaminhar(101L, List.of(20L))).isInstanceOf(LimiteRequisicoesException.class);
        verify(mensagemRepository, never()).save(any());
    }

    @Test
    void encaminhar_apagada_recusa() {
        dele.setApagadaEm(AGORA);
        assertThatThrownBy(() -> service.encaminhar(101L, List.of(20L))).isInstanceOf(RegraNegocioException.class);
    }

    private void verifyAtualizadaPara(Long... usuarios) {
        for (Long u : usuarios) {
            ArgumentCaptor<ChatEvento> ev = ArgumentCaptor.forClass(ChatEvento.class);
            verify(notificador, org.mockito.Mockito.atLeastOnce()).paraUsuario(eq(u), ev.capture());
            List<String> tipos = new ArrayList<>(ev.getAllValues().stream().map(ChatEvento::tipo).toList());
            assertThat(tipos).contains("MENSAGEM_ATUALIZADA");
        }
    }

    // ------------------------------------------------------------ anexos

    @Test
    void apagar_mensagemComAnexo_tiraOArquivo() {
        minha.setTipo(ChatMensagem.ANEXO);
        service.apagar(100L);
        verify(anexoService).aoApagar(minha);
    }

    @Test
    void encaminhar_anexo_copiaOArquivoParaCadaDestino() {
        minha.setTipo(ChatMensagem.ANEXO);
        List<ChatMensagem> novas = new ArrayList<>();
        org.mockito.Mockito.doAnswer(inv -> { novas.add(inv.getArgument(1)); return null; })
                .when(anexoService).copiar(eq(minha), any(ChatMensagem.class));

        service.encaminhar(100L, List.of(20L, 30L));

        assertThat(novas).extracting(ChatMensagem::getConversaId).containsExactly(20L, 30L);
        assertThat(novas).allSatisfy(n -> {
            assertThat(n.getTipo()).isEqualTo(ChatMensagem.ANEXO);
            assertThat(n.getId()).isNotNull();
            assertThat(n.getEncaminhada()).isTrue();
        });
    }

    @Test
    void encaminhar_texto_naoMexeEmAnexo() {
        service.encaminhar(100L, List.of(20L));
        verify(anexoService, never()).copiar(any(), any());
    }
}
