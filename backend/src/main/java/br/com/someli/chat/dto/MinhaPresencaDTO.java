package br.com.someli.chat.dto;

public record MinhaPresencaDTO(String status, String frase, boolean ocultarVistoPorUltimo, boolean somAtivo,
                               int ausenteAposMinutos) {
}
