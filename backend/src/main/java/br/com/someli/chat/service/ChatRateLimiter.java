package br.com.someli.chat.service;

import br.com.someli.exception.LimiteRequisicoesException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/** Limite de mensagens por minuto por usuário, contra loop no navegador ou abuso. */
@Component
public class ChatRateLimiter {

    static final long JANELA_MS = 60_000L;

    private final Clock clock;
    private final int limite;
    private final ConcurrentHashMap<Long, Deque<Long>> envios = new ConcurrentHashMap<>();

    @Autowired
    public ChatRateLimiter(Clock clock, @Value("${app.chat.mensagens-por-minuto:30}") int limite) {
        this.clock = clock;
        this.limite = limite;
    }

    public void consumir(Long usuarioId) {
        long agora = clock.millis();
        long corte = agora - JANELA_MS;
        Deque<Long> fila = envios.computeIfAbsent(usuarioId, id -> new ArrayDeque<>());
        synchronized (fila) {
            while (!fila.isEmpty() && fila.peekFirst() <= corte) {
                fila.removeFirst();
            }
            if (fila.size() >= limite) {
                throw new LimiteRequisicoesException("Muitas mensagens em pouco tempo. Espere um minuto e tente de novo.");
            }
            fila.addLast(agora);
        }
    }
}
