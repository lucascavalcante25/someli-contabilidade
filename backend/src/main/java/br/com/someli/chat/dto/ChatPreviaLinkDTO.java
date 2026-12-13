package br.com.someli.chat.dto;

/** Cartão do link: só texto (título, descrição e site). Nenhuma imagem de terceiros é carregada. */
public record ChatPreviaLinkDTO(String url, String titulo, String descricao, String site) {
}
