package br.com.someli.chat.service;

import br.com.someli.chat.domain.StatusPresenca;
import br.com.someli.chat.domain.UsuarioPresenca;
import br.com.someli.chat.dto.AtualizarPresencaRequest;
import br.com.someli.chat.dto.ChatEvento;
import br.com.someli.chat.dto.ChatPresencaDTO;
import br.com.someli.chat.repository.UsuarioPresencaRepository;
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
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatPresencaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T15:30:00Z");

    @Mock private UsuarioPresencaRepository repository;
    @Mock private ChatNotificador notificador;

    private final Map<Long, UsuarioPresenca> banco = new HashMap<>();
    private ChatPresencaService service;

    @BeforeEach
    void setUp() {
        service = new ChatPresencaService(repository, notificador, Clock.fixed(AGORA, ZoneOffset.UTC), 5);
        when(repository.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(banco.get((Long) inv.getArgument(0))));
        when(repository.save(any(UsuarioPresenca.class))).thenAnswer(inv -> {
            UsuarioPresenca p = inv.getArgument(0);
            banco.put(p.getUsuarioId(), p);
            return p;
        });
    }

    @Test
    void conectado_apareceDisponivelEOnline_semVistoPorUltimo() {
        service.conectou(2L, "s1");
        ChatPresencaDTO dto = service.verComo(1L, 2L);
        assertThat(dto.online()).isTrue();
        assertThat(dto.status()).isEqualTo("DISPONIVEL");
        assertThat(dto.vistoPorUltimo()).isNull();
    }

    @Test
    void desconectarAUltimaSessao_gravaVistoPorUltimo() {
        service.conectou(2L, "s1");
        service.conectou(2L, "s2");
        service.desconectou(2L, "s1");
        assertThat(service.verComo(1L, 2L).online()).isTrue();

        service.desconectou(2L, "s2");
        ChatPresencaDTO dto = service.verComo(1L, 2L);
        assertThat(dto.online()).isFalse();
        assertThat(dto.status()).isEqualTo("OFFLINE");
        assertThat(dto.vistoPorUltimo()).isEqualTo(AGORA);
    }

    @Test
    void invisivel_apareceOffline_eNaoAtualizaVistoPorUltimo() {
        UsuarioPresenca p = new UsuarioPresenca(2L);
        p.setStatus(StatusPresenca.INVISIVEL);
        p.setVistoPorUltimo(Instant.parse("2026-12-10T10:00:00Z"));
        banco.put(2L, p);

        service.conectou(2L, "s1");
        ChatPresencaDTO dto = service.verComo(1L, 2L);
        assertThat(dto.online()).isFalse();
        assertThat(dto.status()).isEqualTo("OFFLINE");
        assertThat(dto.vistoPorUltimo()).isEqualTo(Instant.parse("2026-12-10T10:00:00Z"));

        service.desconectou(2L, "s1");
        assertThat(banco.get(2L).getVistoPorUltimo()).isEqualTo(Instant.parse("2026-12-10T10:00:00Z"));
    }

    @Test
    void quemEscondeOVisto_naoMostraOProprio() {
        UsuarioPresenca p = new UsuarioPresenca(2L);
        p.setOcultarVistoPorUltimo(true);
        p.setVistoPorUltimo(Instant.parse("2026-12-10T10:00:00Z"));
        banco.put(2L, p);
        assertThat(service.verComo(1L, 2L).vistoPorUltimo()).isNull();
    }

    @Test
    void quemEscondeOVisto_tambemNaoVeODosOutros() {
        UsuarioPresenca observador = new UsuarioPresenca(1L);
        observador.setOcultarVistoPorUltimo(true);
        banco.put(1L, observador);
        UsuarioPresenca alvo = new UsuarioPresenca(2L);
        alvo.setVistoPorUltimo(Instant.parse("2026-12-10T10:00:00Z"));
        banco.put(2L, alvo);
        assertThat(service.verComo(1L, 2L).vistoPorUltimo()).isNull();
    }

    @Test
    void semInteracao_ficaAusente_eVoltaAoMexer() {
        service.conectou(2L, "s1");
        service.atividade(2L, false);
        assertThat(service.verComo(1L, 2L).status()).isEqualTo("AUSENTE");
        service.atividade(2L, true);
        assertThat(service.verComo(1L, 2L).status()).isEqualTo("DISPONIVEL");
    }

    @Test
    void ocupadoEscolhido_naoViraDisponivelAoMexer() {
        service.conectou(2L, "s1");
        service.atualizar(2L, new AtualizarPresencaRequest(StatusPresenca.OCUPADO, "Fechando a folha", null, null));
        service.atividade(2L, false);
        service.atividade(2L, true);
        ChatPresencaDTO dto = service.verComo(1L, 2L);
        assertThat(dto.status()).isEqualTo("OCUPADO");
        assertThat(dto.frase()).isEqualTo("Fechando a folha");
        assertThat(service.silenciaSons(2L)).isTrue();
    }

    @Test
    void mudarStatus_avisaQuemEstaConectado() {
        service.conectou(1L, "a");
        service.conectou(2L, "b");
        service.atualizar(2L, new AtualizarPresencaRequest(StatusPresenca.AUSENTE, null, null, null));
        ArgumentCaptor<ChatEvento> evento = ArgumentCaptor.forClass(ChatEvento.class);
        verify(notificador, atLeastOnce()).paraUsuario(eq(1L), evento.capture());
        assertThat(evento.getAllValues()).anySatisfy(e -> {
            assertThat(e.tipo()).isEqualTo("PRESENCA");
            assertThat(((ChatPresencaDTO) e.dados()).status()).isEqualTo("AUSENTE");
        });
    }

    @Test
    void fraseEmBranco_viraNula() {
        service.atualizar(2L, new AtualizarPresencaRequest(StatusPresenca.DISPONIVEL, "   ", true, false));
        assertThat(banco.get(2L).getFrase()).isNull();
        assertThat(service.minha(2L).ocultarVistoPorUltimo()).isTrue();
        assertThat(service.minha(2L).somAtivo()).isFalse();
        assertThat(service.minha(2L).ausenteAposMinutos()).isEqualTo(5);
    }
}
