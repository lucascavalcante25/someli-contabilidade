package br.com.someli.config;

import br.com.someli.security.JwtAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/auth/preview").permitAll()
                        .requestMatchers(HttpMethod.GET, "/auth/avatar").permitAll()
                        // Pedido de documento: sem login; protegido por token de 256 bits, validade e limites de envio
                        .requestMatchers("/publico/solicitacoes/**").permitAll()
                        // Stub Asaas: gateway externo chama sem JWT (validar token em produção — ver docs/ASAAS_COBRANCA.md)
                        .requestMatchers(HttpMethod.POST, "/webhooks/asaas").permitAll()
                        .requestMatchers("/actuator/**", "/management/**").permitAll()
                        // Handshake do WebSocket do chat: o navegador não manda cabeçalho Authorization no upgrade.
                        // A autenticação é feita no frame CONNECT com o JWT (StompAutenticacaoInterceptor), que recusa
                        // a conexão sem token válido; as origens permitidas são as mesmas do CORS (WebSocketConfig).
                        .requestMatchers(HttpMethod.GET, "/ws").permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
