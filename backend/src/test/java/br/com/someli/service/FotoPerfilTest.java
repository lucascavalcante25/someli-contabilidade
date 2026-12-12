package br.com.someli.service;

import br.com.someli.exception.RegraNegocioException;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FotoPerfilTest {

    @Test
    void imagemRetangular_viraJpegQuadradoDoTamanhoPadrao() throws Exception {
        byte[] png = imagem(800, 400, "png");

        byte[] saida = FotoPerfil.processar(png);

        BufferedImage lida = ImageIO.read(new ByteArrayInputStream(saida));
        assertThat(lida.getWidth()).isEqualTo(FotoPerfil.LADO);
        assertThat(lida.getHeight()).isEqualTo(FotoPerfil.LADO);
        // JPEG começa com FF D8
        assertThat(saida[0] & 0xFF).isEqualTo(0xFF);
        assertThat(saida[1] & 0xFF).isEqualTo(0xD8);
    }

    @Test
    void imagemPequena_naoEhAmpliadaAlemDoQuadrado() throws Exception {
        byte[] saida = FotoPerfil.processar(imagem(100, 60, "jpg"));
        BufferedImage lida = ImageIO.read(new ByteArrayInputStream(saida));
        assertThat(lida.getWidth()).isEqualTo(60);
        assertThat(lida.getHeight()).isEqualTo(60);
    }

    @Test
    void conteudoQueNaoEhImagem_recusaMesmoComExtensaoDeFoto() {
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> FotoPerfil.processar(html))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("imagem");
    }

    @Test
    void arquivoGrandeDemais_recusa() {
        assertThatThrownBy(() -> FotoPerfil.processar(new byte[(int) FotoPerfil.TAMANHO_MAXIMO + 1]))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("MB");
    }

    private static byte[] imagem(int w, int h, String formato) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, formato, out);
        return out.toByteArray();
    }
}
