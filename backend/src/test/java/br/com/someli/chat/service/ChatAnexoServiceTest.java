package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatAnexo;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.dto.ChatAnexoDTO;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.ChatMensagemDTO;
import br.com.someli.chat.repository.ChatAnexoRepository;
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
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatAnexoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T15:30:00Z");

    @TempDir Path base;

    @Mock private ChatAcesso acesso;
    @Mock private ChatMensagemRepository mensagemRepository;
    @Mock private ChatReacaoRepository reacaoRepository;
    @Mock private ChatAnexoRepository anexoRepository;
    @Mock private br.com.someli.repository.ClienteRepository clienteRepository;
    @Mock private ChatParticipanteRepository participanteRepository;
    @Mock private ChatReciboRepository reciboRepository;
    @Mock private ChatConversaRepository conversaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ChatNotificador notificador;
    @Mock private ChatRateLimiter rateLimiter;
    @Mock private br.com.someli.repository.ClienteDocumentoRepository documentoRepository;
    @Mock private br.com.someli.service.ClienteDocumentoService documentoService;
    @Mock private ChatHistoricoRegistro historico;

    private ChatAnexoService service;
    private ChatArquivos arquivos;
    private final List<ChatAnexo> anexosGravados = new ArrayList<>();
    private final List<ChatMensagem> mensagensGravadas = new ArrayList<>();

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(AGORA, ZoneOffset.UTC);
        arquivos = new ChatArquivos(base.toString(), 1);
        ChatMontador montador = new ChatMontador(usuarioRepository, reciboRepository, mensagemRepository,
                reacaoRepository, anexoRepository, clienteRepository);
        ChatPublicador publicador = new ChatPublicador(participanteRepository, reciboRepository, mensagemRepository,
                conversaRepository, notificador, montador, clock);
        service = new ChatAnexoService(acesso, mensagemRepository, anexoRepository, arquivos, publicador, montador,
                rateLimiter, documentoRepository, documentoService, historico, clock);

        Usuario ana = usuario(1L, "Ana");
        when(acesso.usuarioAtual()).thenReturn(ana);
        when(usuarioRepository.findAllById(anyCollection())).thenReturn(List.of(ana, usuario(2L, "Bruno")));
        when(participanteRepository.findByConversaIdAndSaiuEmIsNull(anyLong())).thenAnswer(inv -> List.of(
                new ChatParticipante(inv.getArgument(0), 1L, ChatParticipante.MEMBRO),
                new ChatParticipante(inv.getArgument(0), 2L, ChatParticipante.MEMBRO)));
        AtomicLong idsMsg = new AtomicLong(900);
        when(mensagemRepository.save(any(ChatMensagem.class))).thenAnswer(inv -> {
            ChatMensagem m = inv.getArgument(0);
            if (m.getId() == null) {
                m.setId(idsMsg.incrementAndGet());
                mensagensGravadas.add(m);
            }
            return m;
        });
        when(mensagemRepository.findById(anyLong())).thenAnswer(inv -> mensagensGravadas.stream()
                .filter(m -> m.getId().equals(inv.getArgument(0))).findFirst());
        AtomicLong idsAnexo = new AtomicLong(50);
        when(anexoRepository.save(any(ChatAnexo.class))).thenAnswer(inv -> {
            ChatAnexo a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId(idsAnexo.incrementAndGet());
                anexosGravados.add(a);
            }
            return a;
        });
        when(anexoRepository.findByMensagemIdIn(anyCollection())).thenAnswer(inv -> {
            Collection<?> ids = inv.getArgument(0);
            return anexosGravados.stream().filter(a -> ids.contains(a.getMensagemId())).toList();
        });
        when(anexoRepository.findByMensagemId(anyLong())).thenAnswer(inv -> anexosGravados.stream()
                .filter(a -> a.getMensagemId().equals(inv.getArgument(0))).toList());
        when(anexoRepository.findById(anyLong())).thenAnswer(inv -> anexosGravados.stream()
                .filter(a -> a.getId().equals(inv.getArgument(0))).findFirst());
    }

    private static byte[] png() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(800, 400, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private static final byte[] WEBM = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 1, 2, 3, 4};

    @Test
    void enviarImagem_gravaArquivo_mensagemDeAnexo_eAvisaTodos() throws Exception {
        ChatMensagemDTO dto = service.enviar(10L, png(), "comprovante.png", "env-1", "  segue  ", null, null);

        assertThat(dto.tipo()).isEqualTo("ANEXO");
        assertThat(dto.texto()).isEqualTo("segue");
        assertThat(dto.status()).isEqualTo("ENVIADA");
        ChatAnexoDTO a = dto.anexo();
        assertThat(a.categoria()).isEqualTo("IMAGEM");
        assertThat(a.nome()).isEqualTo("comprovante.png");
        assertThat(a.largura()).isEqualTo(800);
        assertThat(a.temMiniatura()).isTrue();
        assertThat(anexosGravados).hasSize(1);
        assertThat(anexosGravados.get(0).getMensagemId()).isEqualTo(dto.id());
        assertThat(arquivos.caminho(10L, anexosGravados.get(0).getNomeGerado())).isPresent();

        ArgumentCaptor<ChatEvento> ev = ArgumentCaptor.forClass(ChatEvento.class);
        verify(notificador).paraUsuario(eq(2L), ev.capture());
        assertThat(ev.getValue().tipo()).isEqualTo("MENSAGEM_NOVA");
        assertThat(((ChatMensagemDTO) ev.getValue().dados()).anexo()).isNotNull();
        verify(rateLimiter).consumir(1L);
    }

    @Test
    void enviarAudio_guardaADuracao_eSemLegendaFicaSemTexto() {
        ChatMensagemDTO dto = service.enviar(10L, WEBM, "audio.webm", null, "  ", null, 12);
        assertThat(dto.texto()).isNull();
        assertThat(dto.anexo().categoria()).isEqualTo("AUDIO");
        assertThat(dto.anexo().duracaoSegundos()).isEqualTo(12);
    }

    @Test
    void duracaoEmArquivoQueNaoEAudio_eIgnorada() throws Exception {
        ChatMensagemDTO dto = service.enviar(10L, png(), "a.png", null, null, null, 30);
        assertThat(dto.anexo().duracaoSegundos()).isNull();
    }

    @Test
    void mesmoIdEnvio_naoDuplica() throws Exception {
        ChatMensagemDTO primeira = service.enviar(10L, png(), "a.png", "env-2", null, null, null);
        when(mensagemRepository.findByRemetenteIdAndIdEnvio(1L, "env-2"))
                .thenReturn(Optional.of(mensagensGravadas.get(0)));

        ChatMensagemDTO segunda = service.enviar(10L, png(), "a.png", "env-2", null, null, null);

        assertThat(segunda.id()).isEqualTo(primeira.id());
        assertThat(anexosGravados).hasSize(1);
    }

    @Test
    void semParticipar_recusaAntesDeGravar() throws Exception {
        doThrow(new AcessoNegadoException("Você não participa desta conversa"))
                .when(acesso).exigirParticipante(10L, 1L);
        assertThatThrownBy(() -> service.enviar(10L, png(), "a.png", null, null, null, null))
                .isInstanceOf(AcessoNegadoException.class);
        assertThat(Files.exists(base.resolve("chat").resolve("10"))).isFalse();
        verify(mensagemRepository, never()).save(any());
    }

    @Test
    void acimaDoLimiteDeMensagens_recusaAntesDeGravar() throws Exception {
        doThrow(new LimiteRequisicoesException("Muitas mensagens")).when(rateLimiter).consumir(1L);
        assertThatThrownBy(() -> service.enviar(10L, png(), "a.png", null, null, null, null))
                .isInstanceOf(LimiteRequisicoesException.class);
        assertThat(Files.exists(base.resolve("chat").resolve("10"))).isFalse();
    }

    @Test
    void tipoRecusado_naoGravaMensagem() {
        assertThatThrownBy(() -> service.enviar(10L, "x".getBytes(StandardCharsets.UTF_8), "a.exe", null, null, null, null))
                .isInstanceOf(RegraNegocioException.class);
        verify(mensagemRepository, never()).save(any());
    }

    @Test
    void respostaDeOutraConversa_recusa() throws Exception {
        ChatMensagem outra = ChatMontadorTest.msg(77L, 2L, "oi");
        outra.setConversaId(99L);
        mensagensGravadas.add(outra);
        assertThatThrownBy(() -> service.enviar(10L, png(), "a.png", null, null, 77L, null))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void baixar_participante_recebeOArquivoEAMiniatura() throws Exception {
        ChatMensagemDTO dto = service.enviar(10L, png(), "comprovante.png", null, null, null, null);

        ChatAnexoService.Download d = service.baixar(dto.anexo().id(), false);
        assertThat(d.tipo()).isEqualTo("image/png");
        assertThat(d.nome()).isEqualTo("comprovante.png");
        assertThat(d.inline()).isTrue();
        assertThat(Files.size(d.arquivo())).isGreaterThan(0);

        ChatAnexoService.Download mini = service.baixar(dto.anexo().id(), true);
        assertThat(mini.tipo()).isEqualTo("image/jpeg");
        assertThat(mini.arquivo()).isNotEqualTo(d.arquivo());
    }

    @Test
    void baixar_semParticipar_negado() throws Exception {
        ChatMensagemDTO dto = service.enviar(10L, png(), "a.png", null, null, null, null);
        doThrow(new AcessoNegadoException("Você não participa desta conversa"))
                .when(acesso).exigirParticipante(10L, 1L);
        assertThatThrownBy(() -> service.baixar(dto.anexo().id(), false))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void baixar_anexoInexistente_respondeComoSemAcesso() {
        assertThatThrownBy(() -> service.baixar(999L, false)).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void baixar_mensagemApagada_naoEntregaMais() throws Exception {
        ChatMensagemDTO dto = service.enviar(10L, png(), "a.png", null, null, null, null);
        mensagensGravadas.get(0).setApagadaEm(AGORA);
        assertThatThrownBy(() -> service.baixar(dto.anexo().id(), false))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void pdfEPlanilha_vaoComoDownload_pdfPodeAbrirNaTela() {
        ChatMensagemDTO pdf = service.enviar(10L, "%PDF-1.4".getBytes(StandardCharsets.US_ASCII), "nota.pdf", null, null, null, null);
        ChatMensagemDTO csv = service.enviar(10L, "a;b".getBytes(StandardCharsets.US_ASCII), "lista.csv", null, null, null, null);
        assertThat(service.baixar(pdf.anexo().id(), false).inline()).isTrue();
        assertThat(service.baixar(csv.anexo().id(), false).inline()).isFalse();
    }

    @Test
    void aoApagar_tiraDaConversa_masGuardaOArquivoParaOAdministrador() throws Exception {
        ChatMensagemDTO dto = service.enviar(10L, png(), "a.png", null, null, null, null);
        ChatAnexo a = anexosGravados.get(0);
        Path arquivo = arquivos.caminho(10L, a.getNomeGerado()).orElseThrow();

        service.aoApagar(mensagensGravadas.get(0));

        verify(anexoRepository).deleteAll(List.of(a));
        verify(historico).anexoApagado(a, 1L);
        assertThat(Files.exists(arquivo)).isTrue();
        assertThat(dto.id()).isNotNull();
    }

    @Test
    void copiar_criaArquivoProprioNaConversaDeDestino() throws Exception {
        service.enviar(10L, png(), "a.png", null, null, null, null);
        ChatMensagem original = mensagensGravadas.get(0);
        ChatMensagem nova = ChatMontadorTest.msg(950L, 1L, null);
        nova.setConversaId(20L);

        service.copiar(original, nova);

        assertThat(anexosGravados).hasSize(2);
        ChatAnexo copia = anexosGravados.get(1);
        assertThat(copia.getConversaId()).isEqualTo(20L);
        assertThat(copia.getMensagemId()).isEqualTo(950L);
        assertThat(copia.getNomeGerado()).isNotEqualTo(anexosGravados.get(0).getNomeGerado());
        assertThat(arquivos.caminho(20L, copia.getNomeGerado())).isPresent();
    }

    @Test
    void galeria_exigeParticipar() {
        doThrow(new AcessoNegadoException("Você não participa desta conversa"))
                .when(acesso).exigirParticipante(10L, 1L);
        assertThatThrownBy(() -> service.galeria(10L)).isInstanceOf(AcessoNegadoException.class);
    }

    private br.com.someli.domain.ClienteDocumento documento(Long id, Long clienteId, String nome, byte[] conteudo) throws Exception {
        br.com.someli.domain.Cliente c = new br.com.someli.domain.Cliente();
        c.setId(clienteId);
        br.com.someli.domain.ClienteDocumento d = new br.com.someli.domain.ClienteDocumento();
        d.setId(id);
        d.setCliente(c);
        d.setNomeArquivo(nome);
        Path arquivo = java.nio.file.Files.createTempFile(base, "doc", ".bin");
        java.nio.file.Files.write(arquivo, conteudo);
        when(documentoRepository.findById(id)).thenReturn(Optional.of(d));
        when(documentoService.arquivoNoDisco(d)).thenReturn(Optional.of(arquivo));
        return d;
    }

    @Test
    void enviarDocumento_copiaOArquivoComoAnexo_eLigaOCliente() throws Exception {
        documento(30L, 77L, "extrato março.pdf", "%PDF-1.4 extrato".getBytes());

        ChatMensagemDTO dto = service.enviarDocumento(10L, 30L, "d1", "Segue o extrato");

        assertThat(dto.tipo()).isEqualTo(ChatMensagem.ANEXO);
        assertThat(dto.texto()).isEqualTo("Segue o extrato");
        assertThat(dto.anexo().nome()).isEqualTo("extrato março.pdf");
        assertThat(mensagensGravadas.get(0).getClienteId()).isEqualTo(77L);
        verify(acesso).exigirCliente(77L);
        assertThat(anexosGravados).hasSize(1);
    }

    @Test
    void enviarDocumento_semAlcadaSobreOCliente_naoCopia() throws Exception {
        documento(30L, 77L, "extrato.pdf", "%PDF-1.4".getBytes());
        doThrow(new AcessoNegadoException("Sem alçada sobre este cliente")).when(acesso).exigirCliente(77L);

        assertThatThrownBy(() -> service.enviarDocumento(10L, 30L, "d2", null)).isInstanceOf(AcessoNegadoException.class);
        assertThat(anexosGravados).isEmpty();
        verify(mensagemRepository, never()).save(any());
    }

    @Test
    void enviarDocumento_inexistente_respondeComoSemAcesso() {
        when(documentoRepository.findById(31L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.enviarDocumento(10L, 31L, "d3", null)).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void enviarDocumento_foraDaConversa_naoOlhaODocumento() {
        doThrow(new AcessoNegadoException(ChatAnexoService.NAO_PARTICIPA)).when(acesso).exigirParticipante(10L, 1L);
        assertThatThrownBy(() -> service.enviarDocumento(10L, 30L, "d4", null)).isInstanceOf(AcessoNegadoException.class);
        org.mockito.Mockito.verifyNoInteractions(documentoRepository);
    }

    @Test
    void enviarDocumento_tipoQueOChatNaoAceita_recusa() throws Exception {
        documento(30L, 77L, "script.exe", "MZ".getBytes());
        assertThatThrownBy(() -> service.enviarDocumento(10L, 30L, "d5", null)).isInstanceOf(RegraNegocioException.class);
        assertThat(anexosGravados).isEmpty();
    }

    @Test
    void enviarDocumento_acimaDoLimite_recusaSemLerTudo() throws Exception {
        documento(30L, 77L, "grande.pdf", new byte[2 * 1024 * 1024]);
        assertThatThrownBy(() -> service.enviarDocumento(10L, 30L, "d6", null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("no máximo 1 MB");
    }

    @Test
    void galeria_naoMostraAnexosDeMensagensLimpas() {
        br.com.someli.chat.domain.ChatParticipante minha =
                new br.com.someli.chat.domain.ChatParticipante(10L, 1L, br.com.someli.chat.domain.ChatParticipante.MEMBRO);
        minha.setLimpaAteId(100L);
        when(acesso.exigirParticipante(10L, 1L)).thenReturn(minha);
        ChatAnexo velho = new ChatAnexo();
        velho.setId(1L);
        velho.setMensagemId(100L);
        velho.setNomeOriginal("velho.pdf");
        velho.setTamanho(10L);
        velho.setTipo("application/pdf");
        ChatAnexo novo = new ChatAnexo();
        novo.setId(2L);
        novo.setMensagemId(101L);
        novo.setNomeOriginal("novo.pdf");
        novo.setTamanho(10L);
        novo.setTipo("application/pdf");
        when(anexoRepository.galeria(eq(10L), any())).thenReturn(List.of(novo, velho));

        assertThat(service.galeria(10L)).extracting(br.com.someli.chat.dto.ChatAnexoDTO::id).containsExactly(2L);
    }
}
