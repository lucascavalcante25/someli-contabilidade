package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.ChatRecibo;
import br.com.someli.chat.domain.TipoConversa;
import br.com.someli.chat.dto.ChatConversaDTO;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.dto.EnviarMensagemRequest;
import br.com.someli.chat.dto.ReciboStatusDTO;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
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
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static br.com.someli.chat.service.ChatAcessoTest.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T15:30:00Z");

    @Mock private ChatAcesso acesso;
    @Mock private ChatConversaRepository conversaRepository;
    @Mock private ChatParticipanteRepository participanteRepository;
    @Mock private ChatMensagemRepository mensagemRepository;
    @Mock private ChatReciboRepository reciboRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ChatPresencaService presencaService;
    @Mock private ChatNotificador notificador;
    @Mock private ChatRateLimiter rateLimiter;
    @Mock private br.com.someli.chat.repository.ChatReacaoRepository reacaoRepository;
    @Mock private br.com.someli.chat.repository.ChatAnexoRepository anexoRepository;
    @Mock private br.com.someli.repository.ClienteRepository clienteRepository;

    private ChatService service;
    private Usuario ana;
    private Usuario bruno;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(AGORA, ZoneOffset.UTC);
        ChatMontador montador = new ChatMontador(usuarioRepository, reciboRepository, mensagemRepository, reacaoRepository, anexoRepository, clienteRepository);
        ChatPublicador publicador = new ChatPublicador(participanteRepository, reciboRepository, mensagemRepository,
                conversaRepository, notificador, montador, clock);
        service = new ChatService(acesso, conversaRepository, participanteRepository, mensagemRepository,
                reciboRepository, usuarioRepository, presencaService, notificador, rateLimiter, montador, publicador,
                clock);
        ana = usuario(1L, "Ana");
        bruno = usuario(2L, "Bruno");
        when(acesso.usuarioAtual()).thenReturn(ana);
        when(acesso.usuario(1L)).thenReturn(ana);
        when(usuarioRepository.findAllById(anyCollection())).thenReturn(List.of(ana, bruno));
        when(participanteRepository.findByConversaIdAndSaiuEmIsNull(10L)).thenReturn(List.of(
                new ChatParticipante(10L, 1L, ChatParticipante.MEMBRO),
                new ChatParticipante(10L, 2L, ChatParticipante.MEMBRO)));
        when(mensagemRepository.save(any(ChatMensagem.class))).thenAnswer(inv -> {
            ChatMensagem m = inv.getArgument(0);
            if (m.getId() == null) m.setId(500L);
            if (m.getEnviadaEm() == null) m.setEnviadaEm(AGORA);
            return m;
        });
        ChatConversa conversa = new ChatConversa();
        conversa.setId(10L);
        conversa.setTipo(TipoConversa.DIRETA);
        when(conversaRepository.findById(10L)).thenReturn(Optional.of(conversa));
    }

    @Test
    void enviar_foraDaConversa_naoGrava() {
        doThrow(new AcessoNegadoException("Você não participa desta conversa"))
                .when(acesso).exigirParticipante(10L, 1L);
        assertThatThrownBy(() -> service.enviar(10L, new EnviarMensagemRequest("oi", "a1")))
                .isInstanceOf(AcessoNegadoException.class);
        verify(mensagemRepository, never()).save(any());
        verify(notificador, never()).paraUsuario(anyLong(), any());
    }

    @Test
    void enviar_semPermissaoDoChat_naoGrava() {
        when(acesso.usuarioAtual()).thenThrow(new AcessoNegadoException("Sem permissão: CHAT_USAR"));
        assertThatThrownBy(() -> service.enviar(10L, new EnviarMensagemRequest("oi", "a1")))
                .isInstanceOf(AcessoNegadoException.class);
        verify(mensagemRepository, never()).save(any());
    }

    @Test
    void enviar_gravaRecibosSoParaOsOutros_eAvisaTodosOsParticipantes() {
        ChatMensagemDTO dto = service.enviar(10L, new EnviarMensagemRequest("  Bom dia  ", "a1"));

        assertThat(dto.id()).isEqualTo(500L);
        assertThat(dto.texto()).isEqualTo("Bom dia");
        assertThat(dto.status()).isEqualTo("ENVIADA");
        assertThat(dto.remetenteNome()).isEqualTo("Ana");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatRecibo>> recibos = ArgumentCaptor.forClass(List.class);
        verify(reciboRepository).saveAll(recibos.capture());
        assertThat(recibos.getValue()).extracting(ChatRecibo::getUsuarioId).containsExactly(2L);

        verify(notificador).paraUsuario(eq(1L), any(ChatEvento.class));
        ArgumentCaptor<ChatEvento> paraBruno = ArgumentCaptor.forClass(ChatEvento.class);
        verify(notificador).paraUsuario(eq(2L), paraBruno.capture());
        assertThat(paraBruno.getValue().tipo()).isEqualTo("MENSAGEM_NOVA");
        assertThat(((ChatMensagemDTO) paraBruno.getValue().dados()).status()).isNull();
        verify(rateLimiter).consumir(1L);
    }

    @Test
    void enviar_mesmoIdDeEnvio_devolveAJaGravada_semDuplicar() {
        ChatMensagem existente = new ChatMensagem();
        existente.setId(77L);
        existente.setConversaId(10L);
        existente.setRemetenteId(1L);
        existente.setTexto("Bom dia");
        existente.setIdEnvio("a1");
        existente.setEnviadaEm(AGORA);
        when(mensagemRepository.findByRemetenteIdAndIdEnvio(1L, "a1")).thenReturn(Optional.of(existente));

        ChatMensagemDTO dto = service.enviar(10L, new EnviarMensagemRequest("Bom dia", "a1"));

        assertThat(dto.id()).isEqualTo(77L);
        verify(mensagemRepository, never()).save(any());
        verify(rateLimiter, never()).consumir(anyLong());
    }

    @Test
    void enviar_acimaDoLimitePorMinuto_recusa() {
        doThrow(new LimiteRequisicoesException("Muitas mensagens")).when(rateLimiter).consumir(1L);
        assertThatThrownBy(() -> service.enviar(10L, new EnviarMensagemRequest("oi", "a2")))
                .isInstanceOf(LimiteRequisicoesException.class);
        verify(mensagemRepository, never()).save(any());
    }

    @Test
    void abrirDireta_reaproveitaAConversaQueJaExiste() {
        ChatConversa existente = new ChatConversa();
        existente.setId(10L);
        existente.setTipo(TipoConversa.DIRETA);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(bruno));
        when(conversaRepository.findByChaveDireta("1:2")).thenReturn(Optional.of(existente));

        ChatConversaDTO dto = service.abrirDireta(2L);

        assertThat(dto.id()).isEqualTo(10L);
        verify(conversaRepository, never()).save(any());
    }

    @Test
    void abrirDireta_criaComOsDoisParticipantes() {
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(bruno));
        when(conversaRepository.findByChaveDireta("1:2")).thenReturn(Optional.empty());
        when(conversaRepository.save(any(ChatConversa.class))).thenAnswer(inv -> {
            ChatConversa c = inv.getArgument(0);
            c.setId(10L);
            return c;
        });

        service.abrirDireta(2L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatParticipante>> participantes = ArgumentCaptor.forClass(List.class);
        verify(participanteRepository).saveAll(participantes.capture());
        assertThat(participantes.getValue()).extracting(ChatParticipante::getUsuarioId).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void abrirDireta_comUsuarioInativoOuConsigoMesmo_recusa() {
        bruno.setAtivo(false);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(bruno));
        assertThatThrownBy(() -> service.abrirDireta(2L)).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.abrirDireta(1L)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void marcarLida_marcaOsRecibos_eAvisaQuemEnviouComLida() {
        ChatRecibo r = new ChatRecibo(400L, 1L);
        when(reciboRepository.findNaoLidosAte(1L, 10L, 400L)).thenReturn(List.of(r));
        ChatMensagem m = new ChatMensagem();
        m.setId(400L);
        m.setConversaId(10L);
        m.setRemetenteId(2L);
        when(mensagemRepository.findAllById(anyCollection())).thenReturn(List.of(m));
        when(reciboRepository.resumirPorMensagem(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{400L, 1L, 1L, 1L}));
        ChatParticipante eu = new ChatParticipante(10L, 1L, ChatParticipante.MEMBRO);
        when(acesso.exigirParticipante(10L, 1L)).thenReturn(eu);

        service.marcarLida(10L, 400L);

        assertThat(r.getLidaEm()).isEqualTo(AGORA);
        assertThat(r.getEntregueEm()).isEqualTo(AGORA);
        assertThat(eu.getUltimaLeituraMensagemId()).isEqualTo(400L);
        ArgumentCaptor<ChatEvento> evento = ArgumentCaptor.forClass(ChatEvento.class);
        verify(notificador).paraUsuario(eq(2L), evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo("RECIBOS");
        ReciboStatusDTO recibos = (ReciboStatusDTO) evento.getValue().dados();
        assertThat(recibos.itens()).containsExactly(new ReciboStatusDTO.Item(400L, "LIDA"));
    }

    @Test
    void marcarEntregues_soMexeNosRecibosDoProprioUsuario() {
        when(reciboRepository.findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(eq(1L), anyList())).thenReturn(List.of());
        service.marcarEntregues(1L, List.of(400L, 401L));
        verify(reciboRepository).findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(1L, List.of(400L, 401L));
        verify(notificador, never()).paraUsuario(anyLong(), any());
    }

    @Test
    void digitando_soAvisaOsOutrosParticipantes() {
        when(acesso.exigirParticipante(10L, 1L)).thenReturn(new ChatParticipante(10L, 1L, ChatParticipante.MEMBRO));
        service.digitando(1L, 10L);
        verify(notificador).paraUsuario(eq(2L), any(ChatEvento.class));
        verify(notificador, never()).paraUsuario(eq(1L), any(ChatEvento.class));
    }

    @Test
    void historico_foraDaConversa_nega() {
        doThrow(new AcessoNegadoException("Você não participa desta conversa"))
                .when(acesso).exigirParticipante(10L, 1L);
        assertThatThrownBy(() -> service.historico(10L, null, null, 30)).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void historico_devolveDaMaisAntigaParaAMaisNova_comStatusDasMinhas() {
        ChatMensagem minha = msg(401L, 1L, "minha");
        ChatMensagem dele = msg(400L, 2L, "dele");
        when(mensagemRepository.findByConversaIdOrderByIdDesc(eq(10L), any())).thenReturn(List.of(minha, dele));
        when(reciboRepository.resumirPorMensagem(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{401L, 1L, 1L, 0L}));
        when(reciboRepository.findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(eq(1L), anyList())).thenReturn(List.of());

        List<ChatMensagemDTO> lista = service.historico(10L, null, null, 30);

        assertThat(lista).extracting(ChatMensagemDTO::id).containsExactly(400L, 401L);
        assertThat(lista.get(1).status()).isEqualTo("ENTREGUE");
        assertThat(lista.get(0).status()).isNull();
    }

    @Test
    void remetenteDesativado_apareceComoInativo() {
        bruno.setAtivo(false);
        when(mensagemRepository.findByConversaIdOrderByIdDesc(eq(10L), any())).thenReturn(List.of(msg(400L, 2L, "oi")));
        when(reciboRepository.findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(eq(1L), anyList())).thenReturn(List.of());
        List<ChatMensagemDTO> lista = service.historico(10L, null, null, 30);
        assertThat(lista.get(0).remetenteInativo()).isTrue();
        assertThat(lista.get(0).remetenteNome()).isEqualTo("Bruno");
    }

    @Test
    void enviar_respondendo_guardaAReferencia() {
        ChatMensagem original = msg(300L, 2L, "Pergunta");
        when(mensagemRepository.findById(300L)).thenReturn(Optional.of(original));
        when(mensagemRepository.findAllById(anyCollection())).thenReturn(List.of(original));

        ChatMensagemDTO dto = service.enviar(10L, new EnviarMensagemRequest("Resposta", "a9", 300L));

        ArgumentCaptor<ChatMensagem> salva = ArgumentCaptor.forClass(ChatMensagem.class);
        verify(mensagemRepository).save(salva.capture());
        assertThat(salva.getValue().getRespostaAId()).isEqualTo(300L);
        assertThat(dto.respostaA().texto()).isEqualTo("Pergunta");
    }

    @Test
    void enviar_respondendoMensagemDeOutraConversa_recusa() {
        ChatMensagem deOutra = msg(300L, 2L, "Outra");
        deOutra.setConversaId(99L);
        when(mensagemRepository.findById(300L)).thenReturn(Optional.of(deOutra));
        assertThatThrownBy(() -> service.enviar(10L, new EnviarMensagemRequest("Resposta", "a9", 300L)))
                .isInstanceOf(RegraNegocioException.class);
        verify(mensagemRepository, never()).save(any());
    }

    @Test
    void buscar_textoCurto_recusa() {
        assertThatThrownBy(() -> service.buscar("a", null)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void buscar_soNasMinhasConversas_eTrataCuringasComoTexto() {
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L)).thenReturn(List.of(
                new ChatParticipante(10L, 1L, ChatParticipante.MEMBRO), new ChatParticipante(11L, 1L, ChatParticipante.MEMBRO)));
        when(mensagemRepository.buscar(anyCollection(), any(), any())).thenReturn(List.of(msg(400L, 2L, "100% pago")));

        List<ChatMensagemDTO> achadas = service.buscar(" 100% ", null);

        assertThat(achadas).extracting(ChatMensagemDTO::id).containsExactly(400L);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Collection<Long>> ids = ArgumentCaptor.forClass(java.util.Collection.class);
        ArgumentCaptor<String> padrao = ArgumentCaptor.forClass(String.class);
        verify(mensagemRepository).buscar(ids.capture(), padrao.capture(), any());
        assertThat(ids.getValue()).containsExactlyInAnyOrder(10L, 11L);
        assertThat(padrao.getValue()).isEqualTo("%100\\%%");
    }

    @Test
    void buscar_numaConversaAlheia_nega() {
        doThrow(new AcessoNegadoException("Você não participa desta conversa")).when(acesso).exigirParticipante(99L, 1L);
        assertThatThrownBy(() -> service.buscar("boleto", 99L)).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void historico_aoRedorDeUmaMensagem_trazAntesEDepois() {
        when(mensagemRepository.findByConversaIdAndIdLessThanEqualOrderByIdDesc(eq(10L), eq(400L), any()))
                .thenReturn(List.of(msg(400L, 2L, "alvo"), msg(399L, 2L, "antes")));
        when(mensagemRepository.findByConversaIdAndIdGreaterThanOrderByIdAsc(eq(10L), eq(400L), any()))
                .thenReturn(List.of(msg(401L, 1L, "depois")));
        when(reciboRepository.findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(eq(1L), anyList())).thenReturn(List.of());

        List<ChatMensagemDTO> lista = service.historicoAoRedor(10L, 400L);

        assertThat(lista).extracting(ChatMensagemDTO::id).containsExactly(399L, 400L, 401L);
    }

    private static ChatMensagem msg(Long id, Long remetente, String texto) {
        ChatMensagem m = new ChatMensagem();
        m.setId(id);
        m.setConversaId(10L);
        m.setRemetenteId(remetente);
        m.setTexto(texto);
        m.setEnviadaEm(AGORA);
        return m;
    }

    private static br.com.someli.domain.Cliente cliente(Long id, String razao, String fantasia) {
        br.com.someli.domain.Cliente c = new br.com.someli.domain.Cliente();
        c.setId(id);
        c.setRazaoSocial(razao);
        c.setNomeFantasia(fantasia);
        return c;
    }

    @Test
    void enviar_citandoClienteSemAlcada_naoGrava() {
        doThrow(new AcessoNegadoException("Sem alçada sobre este cliente")).when(acesso).exigirCliente(77L);
        assertThatThrownBy(() -> service.enviar(10L, new EnviarMensagemRequest("#Padaria", "c1", null, 77L)))
                .isInstanceOf(AcessoNegadoException.class);
        verify(mensagemRepository, never()).save(any());
    }

    @Test
    void enviar_citandoCliente_guardaEMostraOCartao() {
        when(clienteRepository.findAllById(anyCollection())).thenReturn(List.of(cliente(77L, "PADARIA LTDA", "Pão Bom")));
        ChatMensagemDTO dto = service.enviar(10L, new EnviarMensagemRequest("#Pão Bom conferir", "c2", null, 77L));
        ArgumentCaptor<ChatMensagem> salva = ArgumentCaptor.forClass(ChatMensagem.class);
        verify(mensagemRepository).save(salva.capture());
        assertThat(salva.getValue().getClienteId()).isEqualTo(77L);
        assertThat(dto.cliente().id()).isEqualTo(77L);
        assertThat(dto.cliente().nome()).isEqualTo("Pão Bom");
    }

    @Test
    void mensagensDoCliente_semAlcada_recusa() {
        doThrow(new AcessoNegadoException("Sem alçada sobre este cliente")).when(acesso).exigirCliente(77L);
        assertThatThrownBy(() -> service.mensagensDoCliente(77L)).isInstanceOf(AcessoNegadoException.class);
        verify(mensagemRepository, never()).doCliente(anyLong(), anyCollection(), any());
    }

    @Test
    void mensagensDoCliente_soDasConversasDeQuemPede() {
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L)).thenReturn(List.of(
                new ChatParticipante(10L, 1L, ChatParticipante.MEMBRO)));
        ChatMensagem m = msg(400L, 2L, "Pão Bom mandou o extrato");
        m.setClienteId(77L);
        when(mensagemRepository.doCliente(org.mockito.ArgumentMatchers.eq(77L), anyCollection(), any())).thenReturn(List.of(m));
        when(clienteRepository.findAllById(anyCollection())).thenReturn(List.of(cliente(77L, "PADARIA LTDA", null)));

        List<ChatMensagemDTO> lista = service.mensagensDoCliente(77L);

        ArgumentCaptor<java.util.Collection<Long>> conversas = ArgumentCaptor.forClass(java.util.Collection.class);
        verify(mensagemRepository).doCliente(org.mockito.ArgumentMatchers.eq(77L), conversas.capture(), any());
        assertThat(conversas.getValue()).containsExactly(10L);
        assertThat(lista).extracting(d -> d.cliente().nome()).containsExactly("PADARIA LTDA");
    }

    @Test
    void mensagensDoCliente_semConversas_devolveVazio() {
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L)).thenReturn(List.of());
        assertThat(service.mensagensDoCliente(77L)).isEmpty();
        verify(mensagemRepository, never()).doCliente(anyLong(), anyCollection(), any());
    }

    @Test
    void enviar_comMencoes_guardaSoQuemParticipa_eSemAPropriaPessoa() {
        ChatMensagemDTO dto = service.enviar(10L, new EnviarMensagemRequest("@Bruno veja", "m1", null, null,
                List.of(2L, 1L, 99L, 2L)));
        ArgumentCaptor<ChatMensagem> salva = ArgumentCaptor.forClass(ChatMensagem.class);
        verify(mensagemRepository).save(salva.capture());
        assertThat(salva.getValue().getMencaoIds()).containsExactly(2L);
        assertThat(dto.mencoes()).containsExactly(2L);
    }

    @Test
    void enviar_semMencoes_naoGuardaNada() {
        service.enviar(10L, new EnviarMensagemRequest("oi", "m2"));
        ArgumentCaptor<ChatMensagem> salva = ArgumentCaptor.forClass(ChatMensagem.class);
        verify(mensagemRepository).save(salva.capture());
        assertThat(salva.getValue().getMencoes()).isNull();
    }

    // ---------------------------------------------------------------- limpar / apagar conversa (só para mim)

    private ChatParticipante limpaAte(Long conversaId, Long ateId, boolean escondida) {
        ChatParticipante p = new ChatParticipante(conversaId, 1L, ChatParticipante.MEMBRO);
        p.setLimpaAteId(ateId);
        p.setEscondida(escondida);
        return p;
    }

    @Test
    void historico_depoisDeLimpar_soTrazOQueChegouDepois() {
        when(acesso.exigirParticipante(10L, 1L)).thenReturn(limpaAte(10L, 500L, false));
        when(mensagemRepository.findByConversaIdAndIdGreaterThanOrderByIdDesc(eq(10L), eq(500L), any()))
                .thenReturn(List.of(msg(501L, 2L, "nova")));
        when(reciboRepository.findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(eq(1L), anyList())).thenReturn(List.of());

        assertThat(service.historico(10L, null, null, 30)).extracting(ChatMensagemDTO::id).containsExactly(501L);
        verify(mensagemRepository, never()).findByConversaIdOrderByIdDesc(anyLong(), any());
    }

    @Test
    void historico_rolandoParaCimaDepoisDeLimpar_naoPassaDoPontoLimpo() {
        when(acesso.exigirParticipante(10L, 1L)).thenReturn(limpaAte(10L, 500L, false));
        when(mensagemRepository.findByConversaIdAndIdGreaterThanAndIdLessThanOrderByIdDesc(eq(10L), eq(500L), eq(520L), any()))
                .thenReturn(List.of(msg(510L, 2L, "nova")));
        when(reciboRepository.findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(eq(1L), anyList())).thenReturn(List.of());

        assertThat(service.historico(10L, 520L, null, 30)).extracting(ChatMensagemDTO::id).containsExactly(510L);
    }

    @Test
    void historico_aoRedor_escondeOQueFoiLimpo() {
        when(acesso.exigirParticipante(10L, 1L)).thenReturn(limpaAte(10L, 400L, false));
        when(mensagemRepository.findByConversaIdAndIdLessThanEqualOrderByIdDesc(eq(10L), eq(401L), any()))
                .thenReturn(List.of(msg(401L, 2L, "alvo"), msg(400L, 2L, "limpa")));
        when(mensagemRepository.findByConversaIdAndIdGreaterThanOrderByIdAsc(eq(10L), eq(401L), any())).thenReturn(List.of());
        when(reciboRepository.findByUsuarioIdAndMensagemIdInAndEntregueEmIsNull(eq(1L), anyList())).thenReturn(List.of());

        assertThat(service.historicoAoRedor(10L, 401L)).extracting(ChatMensagemDTO::id).containsExactly(401L);
    }

    @Test
    void buscar_naoAchaMensagensLimpas() {
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L)).thenReturn(List.of(limpaAte(10L, 400L, false)));
        when(mensagemRepository.buscar(anyCollection(), any(), any()))
                .thenReturn(List.of(msg(401L, 2L, "boleto novo"), msg(400L, 2L, "boleto velho")));

        assertThat(service.buscar("boleto", null)).extracting(ChatMensagemDTO::id).containsExactly(401L);
    }

    @Test
    void mensagensDoCliente_naoMostraMensagensLimpas() {
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L)).thenReturn(List.of(limpaAte(10L, 400L, false)));
        when(mensagemRepository.doCliente(eq(7L), anyCollection(), any()))
                .thenReturn(List.of(msg(401L, 2L, "nova"), msg(399L, 2L, "velha")));

        assertThat(service.mensagensDoCliente(7L)).extracting(ChatMensagemDTO::id).containsExactly(401L);
    }

    @Test
    void listarConversas_apagadaSaiDaLista_eVoltaQuandoChegaMensagemNova() {
        ChatConversa c10 = conversa(10L);
        ChatConversa c11 = conversa(11L);
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L))
                .thenReturn(List.of(limpaAte(10L, 500L, true), limpaAte(11L, 500L, true)));
        when(conversaRepository.findAllById(anyCollection())).thenReturn(List.of(c10, c11));
        ChatMensagem velha = msg(500L, 2L, "velha");
        ChatMensagem nova = msg(600L, 2L, "nova");
        nova.setConversaId(11L);
        when(mensagemRepository.findUltimasPorConversa(anyCollection())).thenReturn(List.of(velha, nova));

        List<ChatConversaDTO> lista = service.listarConversas();

        assertThat(lista).extracting(ChatConversaDTO::id).containsExactly(11L);
        assertThat(lista.get(0).ultimaMensagem().id()).isEqualTo(600L);
    }

    @Test
    void listarConversas_limpaContinuaNaLista_semAUltimaMensagem() {
        when(participanteRepository.findByUsuarioIdAndSaiuEmIsNull(1L)).thenReturn(List.of(limpaAte(10L, 500L, false)));
        when(conversaRepository.findAllById(anyCollection())).thenReturn(List.of(conversa(10L)));
        when(mensagemRepository.findUltimasPorConversa(anyCollection())).thenReturn(List.of(msg(500L, 2L, "velha")));

        List<ChatConversaDTO> lista = service.listarConversas();

        assertThat(lista).extracting(ChatConversaDTO::id).containsExactly(10L);
        assertThat(lista.get(0).ultimaMensagem()).isNull();
    }

    @Test
    void abrirDireta_deUmaConversaApagada_aTrazDeVoltaParaALista() {
        ChatConversa existente = conversa(10L);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(bruno));
        when(conversaRepository.findByChaveDireta(any())).thenReturn(Optional.of(existente));
        ChatParticipante minha = limpaAte(10L, 500L, true);
        when(participanteRepository.findByConversaIdAndUsuarioIdAndSaiuEmIsNull(10L, 1L)).thenReturn(Optional.of(minha));

        service.abrirDireta(2L);

        assertThat(minha.isEscondida()).isFalse();
        verify(participanteRepository).save(minha);
    }

    private static ChatConversa conversa(Long id) {
        ChatConversa c = new ChatConversa();
        c.setId(id);
        c.setTipo(TipoConversa.DIRETA);
        return c;
    }
}
