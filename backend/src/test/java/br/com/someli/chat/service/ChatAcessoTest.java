package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatParticipante;
import br.com.someli.chat.repository.ChatParticipanteRepository;
import br.com.someli.domain.Perfil;
import br.com.someli.domain.PermissaoCodigo;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.repository.UsuarioRepository;
import br.com.someli.service.AuthorizationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatAcessoTest {

    @Mock private AuthorizationService authorizationService;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ChatParticipanteRepository participanteRepository;
    @Mock private br.com.someli.repository.ClienteRepository clienteRepository;

    private ChatAcesso acesso;
    private Usuario ana;

    @BeforeEach
    void setUp() {
        acesso = new ChatAcesso(authorizationService, usuarioRepository, participanteRepository, clienteRepository);
        ana = usuario(3L, "Ana");
    }

    @Test
    void semPermissaoDoChat_nega() {
        when(authorizationService.currentUser()).thenReturn(ana);
        when(authorizationService.hasPermission(ana, PermissaoCodigo.CHAT_USAR)).thenReturn(false);
        assertThatThrownBy(() -> acesso.usuarioAtual()).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void usuarioDoPortalDoCliente_nega() {
        ana.setTipoUsuario("CLIENTE");
        when(authorizationService.currentUser()).thenReturn(ana);
        assertThatThrownBy(() -> acesso.usuarioAtual()).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void usuarioInternoComPermissao_passa() {
        when(authorizationService.currentUser()).thenReturn(ana);
        when(authorizationService.hasPermission(ana, PermissaoCodigo.CHAT_USAR)).thenReturn(true);
        assertThat(acesso.usuarioAtual()).isSameAs(ana);
    }

    @Test
    void podeUsar_respondeSemLancar() {
        when(authorizationService.hasPermission(ana, PermissaoCodigo.CHAT_USAR)).thenReturn(true);
        org.assertj.core.api.Assertions.assertThat(acesso.podeUsar(ana)).isTrue();
        ana.setAtivo(false);
        org.assertj.core.api.Assertions.assertThat(acesso.podeUsar(ana)).isFalse();
        org.assertj.core.api.Assertions.assertThat(acesso.podeUsar(null)).isFalse();
    }

    @Test
    void peloIdDoWebSocket_usuarioInativo_nega() {
        ana.setAtivo(false);
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(ana));
        assertThatThrownBy(() -> acesso.usuario(3L)).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void foraDaConversa_nega() {
        when(participanteRepository.findByConversaIdAndUsuarioIdAndSaiuEmIsNull(10L, 3L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> acesso.exigirParticipante(10L, 3L))
                .isInstanceOf(AcessoNegadoException.class)
                .hasMessageContaining("conversa");
    }

    @Test
    void participante_passa() {
        ChatParticipante p = new ChatParticipante(10L, 3L, ChatParticipante.MEMBRO);
        when(participanteRepository.findByConversaIdAndUsuarioIdAndSaiuEmIsNull(10L, 3L)).thenReturn(Optional.of(p));
        assertThat(acesso.exigirParticipante(10L, 3L)).isSameAs(p);
    }

    static Usuario usuario(Long id, String nome) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNome(nome);
        u.setPerfil(Perfil.FISCAL);
        u.setAtivo(true);
        u.setTipoUsuario("INTERNO");
        return u;
    }

    @Test
    void exigirCliente_semAlcada_recusa_semRevelarSeExiste() {
        org.mockito.Mockito.doThrow(new AcessoNegadoException("Sem alçada sobre este cliente"))
                .when(authorizationService).requireCompanyAccess(77L);
        assertThatThrownBy(() -> acesso.exigirCliente(77L)).isInstanceOf(AcessoNegadoException.class);
        org.mockito.Mockito.verifyNoInteractions(clienteRepository);
    }

    @Test
    void exigirCliente_inexistente_recusa() {
        when(clienteRepository.existsById(77L)).thenReturn(false);
        assertThatThrownBy(() -> acesso.exigirCliente(77L))
                .isInstanceOf(br.com.someli.exception.RegraNegocioException.class)
                .hasMessage("Cliente não encontrado");
    }

    @Test
    void exigirCliente_comAlcada_passa() {
        when(clienteRepository.existsById(77L)).thenReturn(true);
        acesso.exigirCliente(77L);
        org.mockito.Mockito.verify(authorizationService).requireCompanyAccess(77L);
    }
}
