package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatAnexo;
import br.com.someli.chat.domain.ChatConversa;
import br.com.someli.chat.domain.ChatHistorico;
import br.com.someli.chat.domain.ChatMensagem;
import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.domain.TipoConversa;
import br.com.someli.chat.dto.ChatArquivoConversaDTO;
import br.com.someli.chat.dto.ChatArquivoDetalheDTO;
import br.com.someli.chat.dto.ChatArquivoMensagemDTO;
import br.com.someli.chat.repository.ChatAnexoRepository;
import br.com.someli.chat.repository.ChatConversaRepository;
import br.com.someli.chat.repository.ChatHistoricoRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.exception.RegraNegocioException;
import br.com.someli.repository.UsuarioRepository;
import br.com.someli.service.AuditLogService;
import br.com.someli.service.AuthorizationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static br.com.someli.chat.service.ChatAcessoTest.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatArquivoServiceTest {

    private static final Instant T = Instant.parse("2026-12-13T12:00:00Z");

    @Mock private AuthorizationService authorizationService;
    @Mock private AuditLogService auditLog;
    @Mock private ChatConversaRepository conversaRepository;
    @Mock private ChatParticipanteRepository participanteRepository;
    @Mock private ChatMensagemRepository mensagemRepository;
    @Mock private ChatAnexoRepository anexoRepository;
    @Mock private ChatHistoricoRepository historicoRepository;
    @Mock private UsuarioRepository usuarioRepository;

    @TempDir Path base;
    private ChatArquivos arquivos;
    private ChatArquivoService service;

    @BeforeEach
    void setUp() {
        arquivos = new ChatArquivos(base.toString(), 1);
        service = new ChatArquivoService(authorizationService, auditLog, conversaRepository, participanteRepository,
                mensagemRepository, anexoRepository, historicoRepository, usuarioRepository, arquivos);
        when(usuarioRepository.findAllById(anyCollection()))
                .thenReturn(List.of(usuario(1L, "Ana"), usuario(2L, "Bruno")));
        ChatConversa direta = conversa(10L, TipoConversa.DIRETA, null, T);
        ChatConversa grupo = conversa(20L, TipoConversa.GRUPO, "Fiscal", T.minusSeconds(60));
        when(conversaRepository.findAll()).thenReturn(List.of(grupo, direta));
        when(conversaRepository.findById(10L)).thenReturn(Optional.of(direta));
        when(participanteRepository.findByConversaIdIn(anyCollection())).thenReturn(List.of(
                new ChatParticipante(10L, 1L, ChatParticipante.MEMBRO),
                new ChatParticipante(10L, 2L, ChatParticipante.MEMBRO),
                new ChatParticipante(20L, 1L, ChatParticipante.MEMBRO)));
        when(historicoRepository.conversasComHistorico()).thenReturn(List.of(10L));
    }

    private static ChatConversa conversa(Long id, TipoConversa tipo, String nome, Instant ultima) {
        ChatConversa c = new ChatConversa();
        c.setId(id);
        c.setTipo(tipo);
        c.setNome(nome);
        c.setUltimaMensagemEm(ultima);
        return c;
    }

    @Test
    void semPermissao_nadaEhLido() {
        doThrow(new AcessoNegadoException("Sem permissão: CHAT_ARQUIVO_VER"))
                .when(authorizationService).requirePermission(PermissaoCodigo.CHAT_ARQUIVO_VER);

        assertThatThrownBy(() -> service.conversas(null)).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> service.detalhe(10L, null)).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> service.baixarAnexo(5L)).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> service.baixarApagado(7L)).isInstanceOf(AcessoNegadoException.class);

        verifyNoInteractions(conversaRepository, mensagemRepository, anexoRepository, historicoRepository, auditLog);
    }

    @Test
    void conversas_todasDoEscritorio_maisRecentesPrimeiro_comNomesEMarcaDeHistorico() {
        List<ChatArquivoConversaDTO> lista = service.conversas(null);

        assertThat(lista).extracting(ChatArquivoConversaDTO::id).containsExactly(10L, 20L);
        assertThat(lista.get(0).nome()).isEqualTo("Ana e Bruno");
        assertThat(lista.get(0).temHistorico()).isTrue();
        assertThat(lista.get(1).nome()).isEqualTo("Fiscal");
        assertThat(lista.get(1).temHistorico()).isFalse();
    }

    @Test
    void conversas_buscaPeloNomeDeQuemParticipa() {
        assertThat(service.conversas("brun")).extracting(ChatArquivoConversaDTO::id).containsExactly(10L);
        assertThat(service.conversas("FISC")).extracting(ChatArquivoConversaDTO::id).containsExactly(20L);
    }

    @Test
    void detalhe_mostraTudo_inclusiveOQueFoiEditadoEApagado_eRegistraNaAuditoria() {
        ChatMensagem editada = ChatMontadorTest.msg(100L, 1L, "Bom dia, pessoal");
        editada.setConversaId(10L);
        editada.setEditadaEm(T);
        ChatMensagem apagada = ChatMontadorTest.msg(101L, 2L, null);
        apagada.setConversaId(10L);
        apagada.setTipo(ChatMensagem.ANEXO);
        apagada.setApagadaEm(T);
        when(mensagemRepository.findByConversaIdOrderByIdDesc(eq(10L), any()))
                .thenReturn(List.of(apagada, editada));
        ChatHistorico antes = new ChatHistorico(10L, 100L, 1L, ChatHistorico.EDITADA, "Bom dia", T);
        ChatHistorico texto = new ChatHistorico(10L, 101L, 2L, ChatHistorico.APAGADA, "segue a nota", T);
        ChatHistorico arquivo = new ChatHistorico(10L, 101L, 2L, ChatHistorico.ANEXO_APAGADO, null, T);
        arquivo.setId(7L);
        arquivo.setAnexoNomeOriginal("nota.pdf");
        arquivo.setAnexoTipo("application/pdf");
        arquivo.setAnexoTamanho(1234L);
        when(historicoRepository.findByMensagemIdInAndAcaoInOrderByIdAsc(anyCollection(), anyCollection()))
                .thenReturn(List.of(antes, texto, arquivo));
        ChatHistorico limpou = new ChatHistorico(10L, 101L, 2L, ChatHistorico.CONVERSA_APAGADA, null, T);
        when(historicoRepository.findByConversaIdAndAcaoInOrderByIdAsc(eq(10L), anyCollection()))
                .thenReturn(List.of(limpou));

        ChatArquivoDetalheDTO d = service.detalhe(10L, null);

        assertThat(d.mensagens()).extracting(ChatArquivoMensagemDTO::id).containsExactly(100L, 101L);
        ChatArquivoMensagemDTO m0 = d.mensagens().get(0);
        assertThat(m0.texto()).isEqualTo("Bom dia, pessoal");
        assertThat(m0.versoes()).singleElement().satisfies(v -> {
            assertThat(v.acao()).isEqualTo(ChatHistorico.EDITADA);
            assertThat(v.texto()).isEqualTo("Bom dia");
        });
        ChatArquivoMensagemDTO m1 = d.mensagens().get(1);
        assertThat(m1.apagadaEm()).isEqualTo(T);
        assertThat(m1.versoes()).singleElement().satisfies(v -> assertThat(v.texto()).isEqualTo("segue a nota"));
        assertThat(m1.anexos()).singleElement().satisfies(a -> {
            assertThat(a.historicoId()).isEqualTo(7L);
            assertThat(a.nome()).isEqualTo("nota.pdf");
            assertThat(a.apagado()).isTrue();
        });
        assertThat(d.eventos()).singleElement().satisfies(e -> {
            assertThat(e.usuarioNome()).isEqualTo("Bruno");
            assertThat(e.acao()).isEqualTo(ChatHistorico.CONVERSA_APAGADA);
        });
        assertThat(d.maisAntigas()).isFalse();
        verify(auditLog).registrar(eq("CHAT_ARQUIVO_CONSULTAR"), eq("chat_conversa"), eq("10"), isNull(), any());
    }

    @Test
    void detalhe_conversaInexistente_recusaSemAuditar() {
        when(conversaRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detalhe(99L, null)).isInstanceOf(RegraNegocioException.class);
        verify(auditLog, never()).registrar(any(), any(), any(), any(), any());
    }

    @Test
    void baixarApagado_devolveOArquivoGuardado_eAudita() throws Exception {
        ChatArquivos.Gravado g = arquivos.gravar(10L, "%PDF-1.4 teste".getBytes(), "nota.pdf");
        ChatHistorico h = new ChatHistorico(10L, 101L, 2L, ChatHistorico.ANEXO_APAGADO, null, T);
        h.setId(7L);
        h.setAnexoNomeOriginal("nota.pdf");
        h.setAnexoNomeGerado(g.nomeGerado());
        h.setAnexoTipo("application/pdf");
        when(historicoRepository.findById(7L)).thenReturn(Optional.of(h));

        ChatAnexoService.Download d = service.baixarApagado(7L);

        assertThat(Files.exists(d.arquivo())).isTrue();
        assertThat(d.nome()).isEqualTo("nota.pdf");
        assertThat(d.inline()).isFalse();
        verify(auditLog).registrar(eq("CHAT_ARQUIVO_BAIXAR"), eq("chat_historico"), eq("7"), isNull(), isNull());
    }

    @Test
    void baixarApagado_registroQueNaoEhArquivo_recusa() {
        ChatHistorico h = new ChatHistorico(10L, 100L, 1L, ChatHistorico.EDITADA, "x", T);
        when(historicoRepository.findById(8L)).thenReturn(Optional.of(h));
        assertThatThrownBy(() -> service.baixarApagado(8L)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void baixarAnexo_ativo_devolveSempreComoDownload_eAudita() throws Exception {
        ChatArquivos.Gravado g = arquivos.gravar(10L, "%PDF-1.4 teste".getBytes(), "nota.pdf");
        ChatAnexo a = new ChatAnexo();
        a.setConversaId(10L);
        a.setNomeGerado(g.nomeGerado());
        a.setNomeOriginal("nota.pdf");
        a.setTipo("application/pdf");
        when(anexoRepository.findById(5L)).thenReturn(Optional.of(a));

        ChatAnexoService.Download d = service.baixarAnexo(5L);

        assertThat(d.inline()).isFalse();
        verify(auditLog).registrar(eq("CHAT_ARQUIVO_BAIXAR"), eq("chat_anexo"), eq("5"), isNull(), isNull());
    }

    @Test
    void baixarAnexo_inexistente_recusa() {
        when(anexoRepository.findById(anyLong())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.baixarAnexo(6L)).isInstanceOf(RegraNegocioException.class);
    }

    /** Bug encontrado no app real: transação só leitura impedia gravar o log de auditoria. */
    @Test
    void metodosQueAuditam_naoUsamTransacaoSoLeitura() throws Exception {
        for (var m : List.of(
                ChatArquivoService.class.getMethod("detalhe", Long.class, Long.class),
                ChatArquivoService.class.getMethod("baixarAnexo", Long.class),
                ChatArquivoService.class.getMethod("baixarApagado", Long.class))) {
            var tx = m.getAnnotation(org.springframework.transaction.annotation.Transactional.class);
            assertThat(tx).as(m.getName()).isNotNull();
            assertThat(tx.readOnly()).as(m.getName()).isFalse();
        }
    }
}
