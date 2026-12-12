package br.com.someli.chat.websocket;

import java.security.Principal;

/** Identidade da conexão WebSocket: o nome é o id do usuário (destino /user/{id}/queue/chat). */
public record ChatPrincipal(Long usuarioId) implements Principal {
    @Override
    public String getName() {
        return String.valueOf(usuarioId);
    }
}
