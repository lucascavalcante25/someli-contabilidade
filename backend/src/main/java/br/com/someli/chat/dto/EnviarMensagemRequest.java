package br.com.someli.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record EnviarMensagemRequest(
        @NotBlank(message = "Escreva a mensagem") @Size(max = 4000, message = "A mensagem tem no máximo 4000 caracteres")
        String texto,
        @Size(max = 40) @Pattern(regexp = "^[A-Za-z0-9-]*$", message = "Identificador de envio inválido")
        String idEnvio,
        @Positive Long respostaAId,
        @Positive Long clienteId,
        @Size(max = 50, message = "Mencione no máximo 50 pessoas") java.util.List<@Positive Long> mencoes) {

    public EnviarMensagemRequest(String texto, String idEnvio) {
        this(texto, idEnvio, null, null, null);
    }

    public EnviarMensagemRequest(String texto, String idEnvio, Long respostaAId) {
        this(texto, idEnvio, respostaAId, null, null);
    }

    public EnviarMensagemRequest(String texto, String idEnvio, Long respostaAId, Long clienteId) {
        this(texto, idEnvio, respostaAId, clienteId, null);
    }
}
