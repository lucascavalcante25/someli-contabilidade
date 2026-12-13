package br.com.someli.chat.dto;

/** categoria: IMAGEM, AUDIO, VIDEO ou ARQUIVO. O arquivo é baixado por GET /chat/anexos/{id}. */
public record ChatAnexoDTO(Long id, String nome, String tipo, String categoria, long tamanho, Integer largura,
                           Integer altura, Integer duracaoSegundos, boolean temMiniatura) {
}
