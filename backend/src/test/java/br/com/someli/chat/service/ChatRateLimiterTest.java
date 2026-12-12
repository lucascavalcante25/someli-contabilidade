package br.com.someli.chat.service;

import br.com.someli.exception.LimiteRequisicoesException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatRateLimiterTest {

    @Test
    void acimaDoLimiteNoMinuto_recusa_eLiberaNoMinutoSeguinte() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-11T12:00:00Z"));
        ChatRateLimiter limiter = new ChatRateLimiter(clock, 3);
        limiter.consumir(1L);
        limiter.consumir(1L);
        limiter.consumir(1L);
        assertThatThrownBy(() -> limiter.consumir(1L)).isInstanceOf(LimiteRequisicoesException.class);
        assertThatCode(() -> limiter.consumir(2L)).doesNotThrowAnyException();

        clock.agora = clock.agora.plusSeconds(61);
        assertThatCode(() -> limiter.consumir(1L)).doesNotThrowAnyException();
    }

    static final class MutableClock extends Clock {
        Instant agora;

        MutableClock(Instant agora) {
            this.agora = agora;
        }

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }
}
