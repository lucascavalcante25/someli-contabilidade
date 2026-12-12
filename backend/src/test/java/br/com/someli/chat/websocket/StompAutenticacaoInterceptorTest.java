package br.com.someli.chat.websocket;

import br.com.someli.chat.service.ChatAcesso;
import br.com.someli.domain.Usuario;
import br.com.someli.exception.AcessoNegadoException;
import br.com.someli.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import java.security.Principal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StompAutenticacaoInterceptorTest {

    @Mock private JwtService jwtService;
    @Mock private ChatAcesso acesso;
    private final MessageChannel canal = mock(MessageChannel.class);
    private StompAutenticacaoInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new StompAutenticacaoInterceptor(jwtService, acesso);
    }

    @Test
    void connectSemToken_recusa() {
        assertThatThrownBy(() -> interceptor.preSend(connect(null), canal)).isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void connectComTokenInvalido_recusa() {
        when(jwtService.tokenValido("ruim")).thenReturn(false);
        assertThatThrownBy(() -> interceptor.preSend(connect("Bearer ruim"), canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void connectDeUsuarioDesativadoOuSemPermissao_recusa() {
        when(jwtService.tokenValido("bom")).thenReturn(true);
        when(jwtService.extrairCpf("bom")).thenReturn("52998224725");
        when(acesso.usuarioPorCpf("52998224725")).thenThrow(new AcessoNegadoException("Usuário inativo"));
        assertThatThrownBy(() -> interceptor.preSend(connect("Bearer bom"), canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void connectValido_identificaPeloIdDoUsuario() {
        Usuario u = new Usuario();
        u.setId(7L);
        when(jwtService.tokenValido("bom")).thenReturn(true);
        when(jwtService.extrairCpf("bom")).thenReturn("52998224725");
        when(acesso.usuarioPorCpf("52998224725")).thenReturn(u);

        Message<?> saida = interceptor.preSend(connect("Bearer bom"), canal);

        Principal user = StompHeaderAccessor.wrap(saida).getUser();
        assertThat(user).isNotNull();
        assertThat(user.getName()).isEqualTo("7");
    }

    @Test
    void subscribeSemConexaoAutenticada_recusa() {
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/user/queue/chat", null), canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void subscribeForaDaFilaPropria_recusa() {
        Principal p = new ChatPrincipal(7L);
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/qualquer", p), canal))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/user/8/queue/chat", p), canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void subscribeNaFilaPropria_passa() {
        Principal p = new ChatPrincipal(7L);
        assertThat(interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/user/queue/chat", p), canal)).isNotNull();
    }

    @Test
    void sendSoParaDestinosDaAplicacao() {
        Principal p = new ChatPrincipal(7L);
        assertThat(interceptor.preSend(frame(StompCommand.SEND, "/app/chat.digitando", p), canal)).isNotNull();
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SEND, "/user/8/queue/chat", p), canal))
                .isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SEND, "/app/chat.digitando", null), canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    private static Message<byte[]> connect(String authorization) {
        StompHeaderAccessor acc = StompHeaderAccessor.create(StompCommand.CONNECT);
        if (authorization != null) {
            acc.addNativeHeader("Authorization", authorization);
        }
        acc.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], acc.getMessageHeaders());
    }

    private static Message<byte[]> frame(StompCommand cmd, String destino, Principal user) {
        StompHeaderAccessor acc = StompHeaderAccessor.create(cmd);
        acc.setDestination(destino);
        acc.setUser(user);
        acc.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], acc.getMessageHeaders());
    }
}
