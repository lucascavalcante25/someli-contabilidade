package br.com.someli.chat.websocket;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

import java.util.Arrays;

/**
 * STOMP sobre WebSocket em /ws. Broker simples em memória: a API roda numa única instância
 * (para várias instâncias seria preciso um broker externo, ver docs/CHAT_INTERNO.md).
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAutenticacaoInterceptor autenticacao;
    private final String[] origens;

    public WebSocketConfig(StompAutenticacaoInterceptor autenticacao,
                           @Value("${ALLOWED_ORIGINS:http://localhost:4200,http://localhost:5173,http://localhost:5174,http://127.0.0.1:4200,https://someli-contabilidade.vercel.app}") String allowedOrigins) {
        this.autenticacao = autenticacao;
        this.origens = Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .toArray(String[]::new);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOrigins(origens);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("chat-heartbeat-");
        scheduler.initialize();
        // Batimento a cada 10 s: derruba conexões mortas e mantém o proxy aberto.
        registry.enableSimpleBroker("/queue").setHeartbeatValue(new long[]{10_000, 10_000}).setTaskScheduler(scheduler);
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(autenticacao);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.setMessageSizeLimit(64 * 1024);
    }
}
