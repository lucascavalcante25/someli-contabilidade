package br.com.someli.service;

import br.com.someli.exception.RegraNegocioException;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Foto de perfil: confere que o conteúdo é mesmo uma imagem (não só a extensão), recorta o centro em quadrado
 * e grava sempre como JPEG de no máximo {@link #LADO} px. Assim nada além de imagem é servido como foto.
 */
public final class FotoPerfil {

    public static final int LADO = 256;
    public static final long TAMANHO_MAXIMO = 5L * 1024 * 1024;

    private FotoPerfil() {
    }

    public static byte[] processar(byte[] conteudo) {
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("Envie uma imagem JPG ou PNG");
        }
        if (conteudo.length > TAMANHO_MAXIMO) {
            throw new RegraNegocioException("A foto tem no máximo 5 MB");
        }
        BufferedImage original;
        try {
            original = ImageIO.read(new ByteArrayInputStream(conteudo));
        } catch (IOException e) {
            original = null;
        }
        if (original == null) {
            throw new RegraNegocioException("O arquivo não é uma imagem JPG ou PNG válida");
        }
        int menor = Math.min(original.getWidth(), original.getHeight());
        int x = (original.getWidth() - menor) / 2;
        int y = (original.getHeight() - menor) / 2;
        int lado = Math.min(menor, LADO);

        BufferedImage saida = new BufferedImage(lado, lado, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = saida.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, lado, lado);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(original, 0, 0, lado, lado, x, y, x + menor, y + menor, null);
        } finally {
            g.dispose();
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(saida, "jpg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao gravar a foto", e);
        }
    }
}
