package br.com.someli.chat.service;

import br.com.someli.chat.domain.ChatAnexo;
import br.com.someli.chat.repository.ChatAnexoRepository;
import br.com.someli.chat.repository.ChatMensagemRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatRetencaoServiceTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T06:00:00Z");
    private final Clock clock = Clock.fixed(AGORA, ZoneOffset.UTC);

    @Mock private ChatAnexoRepository anexoRepository;
    @Mock private ChatMensagemRepository mensagemRepository;
    @Mock private ChatArquivos arquivos;

    private static ChatAnexo anexo(long id) {
        ChatAnexo a = new ChatAnexo();
        a.setId(id);
        a.setConversaId(10L);
        a.setNomeGerado("a" + id + ".png");
        a.setMiniatura("a" + id + "_m.jpg");
        return a;
    }

    @Test
    void desligado_porPadrao_naoApagaNada() {
        new ChatRetencaoService(anexoRepository, mensagemRepository, arquivos, clock, 0, 0).limpar();
        verifyNoInteractions(anexoRepository, mensagemRepository, arquivos);
    }

    @Test
    void anexosMaisAntigosQueOPrazo_saemDoDiscoEDoBanco_mensagemFica() {
        ChatAnexo velho = anexo(1);
        Instant limite = AGORA.minus(Duration.ofDays(90));
        when(anexoRepository.findTop500ByEnviadoEmBeforeOrderByIdAsc(limite)).thenReturn(List.of(velho), List.of());

        int apagados = new ChatRetencaoService(anexoRepository, mensagemRepository, arquivos, clock, 90, 0).limpar();

        assertThat(apagados).isEqualTo(1);
        verify(arquivos).apagar(10L, "a1.png", "a1_m.jpg");
        verify(anexoRepository).deleteAll(List.of(velho));
        verify(mensagemRepository, never()).apagarAntesDe(any());
    }

    @Test
    void mensagensMaisAntigasQueOPrazo_levamOsAnexosJunto() {
        Instant limite = AGORA.minus(Duration.ofDays(365));
        when(anexoRepository.findTop500ByEnviadoEmBeforeOrderByIdAsc(limite)).thenReturn(List.of(anexo(2)), List.of());
        when(mensagemRepository.apagarAntesDe(limite)).thenReturn(7);

        new ChatRetencaoService(anexoRepository, mensagemRepository, arquivos, clock, 0, 365).limpar();

        verify(arquivos).apagar(10L, "a2.png", "a2_m.jpg");
        verify(mensagemRepository).apagarAntesDe(limite);
    }
}
