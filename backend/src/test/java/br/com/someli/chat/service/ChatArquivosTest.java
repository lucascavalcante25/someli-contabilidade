package br.com.someli.chat.service;

import br.com.someli.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatArquivosTest {

    @TempDir
    Path base;

    ChatArquivos arquivos;

    @BeforeEach
    void setUp() {
        arquivos = new ChatArquivos(base.toString(), 1);
    }

    private static byte[] png(int largura, int altura) throws Exception {
        BufferedImage img = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void imagem_gravaComNomeGerado_medidasEMiniatura() throws Exception {
        ChatArquivos.Gravado g = arquivos.gravar(7L, png(1200, 600), "../../etc/Foto do <cliente>.PNG");

        assertThat(g.tipo()).isEqualTo("image/png");
        assertThat(g.categoria()).isEqualTo("IMAGEM");
        assertThat(g.nomeOriginal()).isEqualTo("Foto do _cliente_.PNG");
        assertThat(g.nomeGerado()).matches("[0-9a-f]{32}\\.png");
        assertThat(g.largura()).isEqualTo(1200);
        assertThat(g.altura()).isEqualTo(600);
        assertThat(g.miniatura()).isNotNull();
        Path mini = arquivos.caminho(7L, g.miniatura()).orElseThrow();
        BufferedImage m = ImageIO.read(mini.toFile());
        assertThat(m.getWidth()).isEqualTo(ChatArquivos.LADO_MINIATURA);
        assertThat(arquivos.caminho(7L, g.nomeGerado())).isPresent();
        assertThat(arquivos.caminho(7L, g.nomeGerado()).get()).startsWith(base.resolve("chat").resolve("7"));
    }

    @Test
    void extensaoDeImagemComConteudoQueNaoEImagem_recusa() {
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> arquivos.gravar(7L, html, "foto.png"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("não corresponde");
    }

    @Test
    void tipoForaDaLista_recusa() {
        assertThatThrownBy(() -> arquivos.gravar(7L, new byte[]{1, 2, 3}, "virus.exe"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Tipo não permitido");
        assertThatThrownBy(() -> arquivos.gravar(7L, new byte[]{1, 2, 3}, "pagina.html"))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> arquivos.gravar(7L, new byte[]{1, 2, 3}, "sem-extensao"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void acimaDoLimite_recusa() {
        byte[] grande = new byte[1024 * 1024 + 1];
        assertThatThrownBy(() -> arquivos.gravar(7L, grande, "planilha.csv"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("1 MB");
    }

    @Test
    void vazio_recusa() {
        assertThatThrownBy(() -> arquivos.gravar(7L, new byte[0], "a.txt"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void pdf_confereAssinatura() throws Exception {
        ChatArquivos.Gravado g = arquivos.gravar(7L, "%PDF-1.7 conteudo".getBytes(StandardCharsets.US_ASCII), "nota.pdf");
        assertThat(g.categoria()).isEqualTo("ARQUIVO");
        assertThat(g.tipo()).isEqualTo("application/pdf");
        assertThatThrownBy(() -> arquivos.gravar(7L, "nada".getBytes(StandardCharsets.US_ASCII), "nota.pdf"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void audioGravadoNoNavegador_webmEM4a() throws Exception {
        byte[] webm = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 1, 2, 3, 4, 5, 6, 7, 8};
        ChatArquivos.Gravado g = arquivos.gravar(7L, webm, "audio.webm");
        assertThat(g.categoria()).isEqualTo("AUDIO");
        assertThat(g.tipo()).isEqualTo("audio/webm");

        byte[] m4a = {0, 0, 0, 0x20, 'f', 't', 'y', 'p', 'M', '4', 'A', ' '};
        assertThat(arquivos.gravar(7L, m4a, "audio.m4a").tipo()).isEqualTo("audio/mp4");

        assertThatThrownBy(() -> arquivos.gravar(7L, "texto".getBytes(StandardCharsets.US_ASCII), "audio.webm"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void caminho_naoSaiDaPastaDaConversa() {
        assertThat(arquivos.caminho(7L, "../8/abc.png")).isEmpty();
        assertThat(arquivos.caminho(7L, "naoexiste.png")).isEmpty();
    }

    @Test
    void copiarEApagar() throws Exception {
        ChatArquivos.Gravado g = arquivos.gravar(7L, png(100, 100), "a.png");
        ChatArquivos.Gravado copia = arquivos.copiar(7L, g, 9L);
        assertThat(copia.nomeGerado()).isNotEqualTo(g.nomeGerado());
        assertThat(arquivos.caminho(9L, copia.nomeGerado())).isPresent();
        assertThat(arquivos.caminho(9L, copia.miniatura())).isPresent();

        arquivos.apagar(7L, g.nomeGerado(), g.miniatura());
        assertThat(arquivos.caminho(7L, g.nomeGerado())).isEmpty();
        assertThat(Files.exists(base.resolve("chat").resolve("9").resolve(copia.nomeGerado()))).isTrue();
    }
}
