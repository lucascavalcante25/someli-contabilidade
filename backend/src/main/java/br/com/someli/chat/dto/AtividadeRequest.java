package br.com.someli.chat.dto;

/** Enviado pelo navegador: ativo=false depois de X minutos sem interação, true ao voltar a mexer. */
public record AtividadeRequest(boolean ativo) {
}
