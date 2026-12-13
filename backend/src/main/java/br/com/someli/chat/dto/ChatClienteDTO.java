package br.com.someli.chat.dto;

/**
 * Cartão do cliente citado na mensagem: só o nome. Quem abre a ficha passa pela alçada do backend,
 * então quem não atende o cliente vê o nome que o colega mandou, mas não os dados dele.
 */
public record ChatClienteDTO(Long id, String nome) {
}
