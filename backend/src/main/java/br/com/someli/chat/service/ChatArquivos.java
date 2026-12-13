package br.com.someli.chat.service;

import br.com.someli.exception.RegraNegocioException;
import br.com.someli.service.ClienteDocumentoService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Arquivos do chat no disco: lista fechada de tipos, conteúdo conferido pela assinatura (o que é mostrado na tela
 * precisa ser mesmo imagem, áudio, vídeo ou PDF), nome gerado no servidor e miniatura das imagens.
 * O nome original só é guardado, já limpo, para aparecer na tela e no download; nunca entra em caminho.
 */
@Component
public class ChatArquivos {

    public static final int LADO_MINIATURA = 480;

    public static final String IMAGEM = "IMAGEM";
    public static final String AUDIO = "AUDIO";
    public static final String VIDEO = "VIDEO";
    public static final String ARQUIVO = "ARQUIVO";

    static final String TIPO_RECUSADO = "Tipo não permitido. Envie imagem, áudio, vídeo (MP4/MOV), PDF, planilha, "
            + "documento, apresentação, XML, CSV, TXT, OFX ou ZIP";
    private static final String CONTEUDO_ERRADO = "O conteúdo do arquivo não corresponde à extensão";

    private record Tipo(String mime, String categoria, Assinatura assinatura) {
    }

    @FunctionalInterface
    private interface Assinatura {
        boolean confere(byte[] b);
    }

    private static final Assinatura QUALQUER = b -> true;
    private static final Assinatura PDF = b -> comeca(b, 0, "%PDF");
    private static final Assinatura WEBM = b -> comeca(b, 0, new int[]{0x1A, 0x45, 0xDF, 0xA3});
    private static final Assinatura FTYP = b -> comeca(b, 4, "ftyp");
    private static final Assinatura OGG = b -> comeca(b, 0, "OggS");
    private static final Assinatura WAV = b -> comeca(b, 0, "RIFF") && comeca(b, 8, "WAVE");
    private static final Assinatura WEBP = b -> comeca(b, 0, "RIFF") && comeca(b, 8, "WEBP");
    private static final Assinatura MP3 = b -> comeca(b, 0, "ID3")
            || (b.length > 1 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xE0) == 0xE0);
    private static final Assinatura AAC = b -> b.length > 1 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xF6) == 0xF0;

    private static final Map<String, Tipo> TIPOS = Map.ofEntries(
            Map.entry(".jpg", new Tipo("image/jpeg", IMAGEM, null)),
            Map.entry(".jpeg", new Tipo("image/jpeg", IMAGEM, null)),
            Map.entry(".png", new Tipo("image/png", IMAGEM, null)),
            Map.entry(".gif", new Tipo("image/gif", IMAGEM, null)),
            Map.entry(".webp", new Tipo("image/webp", IMAGEM, WEBP)),
            Map.entry(".webm", new Tipo("audio/webm", AUDIO, WEBM)),
            Map.entry(".ogg", new Tipo("audio/ogg", AUDIO, OGG)),
            Map.entry(".m4a", new Tipo("audio/mp4", AUDIO, FTYP)),
            Map.entry(".mp3", new Tipo("audio/mpeg", AUDIO, MP3)),
            Map.entry(".wav", new Tipo("audio/wav", AUDIO, WAV)),
            Map.entry(".aac", new Tipo("audio/aac", AUDIO, AAC)),
            Map.entry(".mp4", new Tipo("video/mp4", VIDEO, FTYP)),
            Map.entry(".mov", new Tipo("video/quicktime", VIDEO, FTYP)),
            Map.entry(".pdf", new Tipo("application/pdf", ARQUIVO, PDF)),
            Map.entry(".xml", new Tipo("application/xml", ARQUIVO, QUALQUER)),
            Map.entry(".csv", new Tipo("text/csv", ARQUIVO, QUALQUER)),
            Map.entry(".txt", new Tipo("text/plain", ARQUIVO, QUALQUER)),
            Map.entry(".ofx", new Tipo("application/x-ofx", ARQUIVO, QUALQUER)),
            Map.entry(".xls", new Tipo("application/vnd.ms-excel", ARQUIVO, QUALQUER)),
            Map.entry(".xlsx", new Tipo("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ARQUIVO, QUALQUER)),
            Map.entry(".ods", new Tipo("application/vnd.oasis.opendocument.spreadsheet", ARQUIVO, QUALQUER)),
            Map.entry(".doc", new Tipo("application/msword", ARQUIVO, QUALQUER)),
            Map.entry(".docx", new Tipo("application/vnd.openxmlformats-officedocument.wordprocessingml.document", ARQUIVO, QUALQUER)),
            Map.entry(".odt", new Tipo("application/vnd.oasis.opendocument.text", ARQUIVO, QUALQUER)),
            Map.entry(".ppt", new Tipo("application/vnd.ms-powerpoint", ARQUIVO, QUALQUER)),
            Map.entry(".pptx", new Tipo("application/vnd.openxmlformats-officedocument.presentationml.presentation", ARQUIVO, QUALQUER)),
            Map.entry(".zip", new Tipo("application/zip", ARQUIVO, QUALQUER)));

    /** Resultado da gravação; as medidas e a miniatura só existem para imagens que o Java consegue ler. */
    public record Gravado(String nomeOriginal, String nomeGerado, String tipo, String categoria, long tamanho,
                          String miniatura, Integer largura, Integer altura) {
    }

    private final Path base;
    private final long tamanhoMaximo;
    private final int tamanhoMaximoMb;

    public ChatArquivos(@Value("${app.upload.base-path:./data/uploads}") String basePath,
                        @Value("${app.chat.anexos.tamanho-maximo-mb:25}") int tamanhoMaximoMb) {
        this.base = Paths.get(basePath).toAbsolutePath().normalize().resolve("chat");
        this.tamanhoMaximoMb = tamanhoMaximoMb;
        this.tamanhoMaximo = tamanhoMaximoMb * 1024L * 1024L;
    }

    public int tamanhoMaximoMb() {
        return tamanhoMaximoMb;
    }

    /** Categoria (IMAGEM, AUDIO, VIDEO, ARQUIVO) a partir do tipo guardado. */
    public static String categoria(String mime) {
        if (mime == null) {
            return ARQUIVO;
        }
        if (mime.startsWith("image/")) {
            return IMAGEM;
        }
        if (mime.startsWith("audio/")) {
            return AUDIO;
        }
        if (mime.startsWith("video/")) {
            return VIDEO;
        }
        return ARQUIVO;
    }

    public Gravado gravar(Long conversaId, byte[] conteudo, String nomeEnviado) {
        if (conteudo == null || conteudo.length == 0) {
            throw new RegraNegocioException("O arquivo está vazio");
        }
        if (conteudo.length > tamanhoMaximo) {
            throw new RegraNegocioException("O arquivo tem no máximo " + tamanhoMaximoMb + " MB");
        }
        String nome = ClienteDocumentoService.nomeSeguro(nomeEnviado);
        String extensao = extensao(nome);
        Tipo tipo = extensao == null ? null : TIPOS.get(extensao);
        if (tipo == null) {
            throw new RegraNegocioException(TIPO_RECUSADO);
        }

        BufferedImage imagem = null;
        if (tipo.assinatura() == null) {
            imagem = lerImagem(conteudo);
            if (imagem == null) {
                throw new RegraNegocioException(CONTEUDO_ERRADO);
            }
        } else if (!tipo.assinatura().confere(conteudo)) {
            throw new RegraNegocioException(CONTEUDO_ERRADO);
        }

        String gerado = UUID.randomUUID().toString().replace("-", "") + extensao;
        Path pasta = pasta(conversaId);
        try {
            Files.createDirectories(pasta);
            Files.write(pasta.resolve(gerado), conteudo);
            String miniatura = null;
            if (imagem != null) {
                miniatura = gerado.substring(0, 32) + "_m.jpg";
                ImageIO.write(miniatura(imagem), "jpg", pasta.resolve(miniatura).toFile());
            }
            return new Gravado(nome, gerado, tipo.mime(), tipo.categoria(), conteudo.length, miniatura,
                    imagem == null ? null : imagem.getWidth(), imagem == null ? null : imagem.getHeight());
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao gravar o anexo", e);
        }
    }

    /** Cópia para outra conversa (encaminhar): cada mensagem tem o seu arquivo e pode ser apagada sozinha. */
    public Gravado copiar(Long conversaOrigem, Gravado original, Long conversaDestino) {
        Path origem = caminho(conversaOrigem, original.nomeGerado())
                .orElseThrow(() -> new RegraNegocioException("O arquivo não está mais disponível"));
        String gerado = UUID.randomUUID().toString().replace("-", "") + extensao(original.nomeGerado());
        Path destino = pasta(conversaDestino);
        try {
            Files.createDirectories(destino);
            Files.copy(origem, destino.resolve(gerado));
            String miniatura = null;
            if (original.miniatura() != null) {
                Optional<Path> m = caminho(conversaOrigem, original.miniatura());
                if (m.isPresent()) {
                    miniatura = gerado.substring(0, 32) + "_m.jpg";
                    Files.copy(m.get(), destino.resolve(miniatura));
                }
            }
            return new Gravado(original.nomeOriginal(), gerado, original.tipo(), original.categoria(),
                    original.tamanho(), miniatura, original.largura(), original.altura());
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao copiar o anexo", e);
        }
    }

    /** Caminho do arquivo, só se existir e estiver dentro da pasta da conversa. */
    public Optional<Path> caminho(Long conversaId, String nomeGerado) {
        if (nomeGerado == null || nomeGerado.isBlank()) {
            return Optional.empty();
        }
        Path pasta = pasta(conversaId);
        Path p = pasta.resolve(nomeGerado).normalize();
        if (!p.getParent().equals(pasta) || !Files.isRegularFile(p)) {
            return Optional.empty();
        }
        return Optional.of(p);
    }

    public void apagar(Long conversaId, String nomeGerado, String miniatura) {
        for (String nome : new String[]{nomeGerado, miniatura}) {
            caminho(conversaId, nome).ifPresent(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    throw new UncheckedIOException("Falha ao apagar o anexo", e);
                }
            });
        }
    }

    private Path pasta(Long conversaId) {
        return base.resolve(String.valueOf(conversaId));
    }

    private static String extensao(String nome) {
        int ponto = nome.lastIndexOf('.');
        return ponto < 0 ? null : nome.substring(ponto).toLowerCase(Locale.ROOT);
    }

    private static BufferedImage lerImagem(byte[] conteudo) {
        try {
            return ImageIO.read(new ByteArrayInputStream(conteudo));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static BufferedImage miniatura(BufferedImage original) {
        int largura = Math.min(LADO_MINIATURA, original.getWidth());
        int altura = Math.max(1, Math.round(original.getHeight() * (largura / (float) original.getWidth())));
        BufferedImage saida = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = saida.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, largura, altura);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(original, 0, 0, largura, altura, null);
        } finally {
            g.dispose();
        }
        return saida;
    }

    private static boolean comeca(byte[] b, int pos, String ascii) {
        if (b.length < pos + ascii.length()) {
            return false;
        }
        for (int i = 0; i < ascii.length(); i++) {
            if (b[pos + i] != (byte) ascii.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static boolean comeca(byte[] b, int pos, int[] bytes) {
        if (b.length < pos + bytes.length) {
            return false;
        }
        for (int i = 0; i < bytes.length; i++) {
            if ((b[pos + i] & 0xFF) != bytes[i]) {
                return false;
            }
        }
        return true;
    }
}
