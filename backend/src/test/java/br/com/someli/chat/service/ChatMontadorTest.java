package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatReacao;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatReacaoRepository;
import br.com.someli.chat.repository.ChatReciboRepository;
import br.com.someli.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.List;

import static br.com.someli.chat.service.ChatAcessoTest.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatMontadorTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ChatReciboRepository reciboRepository;
    @Mock private ChatMensagemRepository mensagemRepository;
    @Mock private ChatReacaoRepository reacaoRepository;
    @Mock private br.com.someli.chat.repository.ChatAnexoRepository anexoRepository;
    @Mock private br.com.someli.repository.ClienteRepository clienteRepository;

    private ChatMontador montador;

    @BeforeEach
    void setUp() {
        montador = new ChatMontador(usuarioRepository, reciboRepository, mensagemRepository, reacaoRepository, anexoRepository, clienteRepository);
        when(usuarioRepository.findAllById(anyCollection())).thenReturn(List.of(usuario(1L, "Ana"), usuario(2L, "Bruno")));
    }

    @Test
    void agrupaReacoesPorEmoji_naOrdemEmQueChegaram() {
        ChatMensagem m = msg(10L, 2L, "oi");
        when(reacaoRepository.findByMensagemIdInOrderByIdAsc(anyCollection())).thenReturn(List.of(
                new ChatReacao(10L, 1L, "👍"), new ChatReacao(10L, 3L, "❤️"), new ChatReacao(10L, 2L, "👍")));

        ChatMensagemDTO dto = montador.mensagens(1L, List.of(m)).get(0);

        assertThat(dto.reacoes()).hasSize(2);
        assertThat(dto.reacoes().get(0).emoji()).isEqualTo("👍");
        assertThat(dto.reacoes().get(0).usuarioIds()).containsExactly(1L, 2L);
        assertThat(dto.reacoes().get(1).usuarioIds()).containsExactly(3L);
    }

    @Test
    void respostaMostraPreviaCortada_eEscondeTextoDeMensagemApagada() {
        ChatMensagem original = msg(5L, 2L, "x".repeat(300));
        ChatMensagem apagada = msg(6L, 2L, null);
        apagada.setApagadaEm(Instant.now());
        ChatMensagem r1 = msg(10L, 1L, "respondendo");
        r1.setRespostaAId(5L);
        ChatMensagem r2 = msg(11L, 1L, "respondendo de novo");
        r2.setRespostaAId(6L);
        when(mensagemRepository.findAllById(anyCollection())).thenReturn(List.of(original, apagada));

        List<ChatMensagemDTO> lista = montador.mensagens(2L, List.of(r1, r2));

        assertThat(lista.get(0).respostaA().remetenteNome()).isEqualTo("Bruno");
        assertThat(lista.get(0).respostaA().texto()).hasSize(ChatMontador.TAMANHO_PREVIA);
        assertThat(lista.get(1).respostaA().apagada()).isTrue();
        assertThat(lista.get(1).respostaA().texto()).isNull();
    }

    @Test
    void mensagemApagada_naoMostraTexto_nemReacoes() {
        ChatMensagem m = msg(10L, 2L, "segredo");
        m.setApagadaEm(Instant.now());
        when(reacaoRepository.findByMensagemIdInOrderByIdAsc(anyCollection()))
                .thenReturn(List.of(new ChatReacao(10L, 1L, "👍")));

        ChatMensagemDTO dto = montador.mensagens(1L, List.of(m)).get(0);

        assertThat(dto.apagada()).isTrue();
        assertThat(dto.texto()).isNull();
        assertThat(dto.reacoes()).isEmpty();
    }

    static ChatMensagem msg(Long id, Long remetente, String texto) {
        ChatMensagem m = new ChatMensagem();
        m.setId(id);
        m.setConversaId(10L);
        m.setRemetenteId(remetente);
        m.setTexto(texto);
        m.setEnviadaEm(Instant.parse("2026-12-11T15:30:00Z"));
        return m;
    }

    @Test
    void mensagemApagada_naoMostraOCliente() {
        ChatMensagem m = msg(5L, 1L, null);
        m.setClienteId(77L);
        m.setApagadaEm(java.time.Instant.now());
        assertThat(montador.mensagem(1L, m).cliente()).isNull();
    }

    @Test
    void clienteApagadoDoCadastro_naoQuebraAMensagem() {
        ChatMensagem m = msg(5L, 1L, "oi");
        m.setClienteId(77L);
        when(clienteRepository.findAllById(anyCollection())).thenReturn(List.of());
        assertThat(montador.mensagem(1L, m).cliente()).isNull();
    }

    @Test
    void mensagemFixadaQueALimpezaEscondeu_naoApareceParaQuemLimpou() {
        br.com.someli.chat.domain.ChatConversa c = new br.com.someli.chat.domain.ChatConversa();
        c.setId(10L);
        c.setTipo(br.com.someli.chat.domain.TipoConversa.DIRETA);
        c.setMensagemFixadaId(100L);
        ChatMensagem fixada = new ChatMensagem();
        fixada.setId(100L);
        fixada.setConversaId(10L);
        fixada.setRemetenteId(2L);
        fixada.setTexto("prazo");
        when(mensagemRepository.findById(100L)).thenReturn(java.util.Optional.of(fixada));
        br.com.someli.chat.domain.ChatParticipante minha =
                new br.com.someli.chat.domain.ChatParticipante(10L, 1L, br.com.someli.chat.domain.ChatParticipante.MEMBRO);
        br.com.someli.chat.domain.ChatParticipante dele =
                new br.com.someli.chat.domain.ChatParticipante(10L, 2L, br.com.someli.chat.domain.ChatParticipante.MEMBRO);

        assertThat(montador.conversa(c, List.of(minha, dele), java.util.Map.of(), null, 0, null, minha).mensagemFixada())
                .isNotNull();
        minha.setLimpaAteId(100L);
        assertThat(montador.conversa(c, List.of(minha, dele), java.util.Map.of(), null, 0, null, minha).mensagemFixada())
                .isNull();
    }
}
