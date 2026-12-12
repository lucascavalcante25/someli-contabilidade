package br.com.someli.chat.dto;

/**
 * Evento empurrado pelo WebSocket para /user/queue/chat.
 * Tipos: MENSAGEM_NOVA, RECIBOS, LEITURA, DIGITANDO, PRESENCA.
 */
public record ChatEvento(String tipo, Object dados) {
}
