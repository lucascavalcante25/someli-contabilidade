package br.com.someli.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bug de produção (10/12/2026): os XMLs da busca de 21:37 apareciam em Docs com upload às 00:37.
 * O container roda em UTC e o prePersist usava LocalDateTime.now() do sistema.
 */
class ClienteDocumentoDataUploadTest {

    @Test
    void dataUpload_usaHorarioDeBrasilia_mesmoComServidorEmUtc() {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            ClienteDocumento doc = new ClienteDocumento();
            doc.prePersist();
            LocalDateTime brasilia = LocalDateTime.now(ZoneId.of("America/Sao_Paulo"));
            assertThat(Duration.between(doc.getDataUpload(), brasilia).abs()).isLessThan(Duration.ofMinutes(1));
        } finally {
            TimeZone.setDefault(original);
        }
    }
}
