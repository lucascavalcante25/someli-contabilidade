package br.com.someli.exception;

import br.com.someli.dto.ApiErrorDTO;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AcessoNegadoException.class)
    public ResponseEntity<ApiErrorDTO> handleAcessoNegado(
            AcessoNegadoException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.FORBIDDEN, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(UsuarioNaoEncontradoException.class)
    public ResponseEntity<ApiErrorDTO> handleUsuarioNaoEncontrado(
            UsuarioNaoEncontradoException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ClienteNaoEncontradoException.class)
    public ResponseEntity<ApiErrorDTO> handleClienteNaoEncontrado(
            ClienteNaoEncontradoException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ObrigacaoNaoEncontradaException.class)
    public ResponseEntity<ApiErrorDTO> handleObrigacaoNaoEncontrada(
            ObrigacaoNaoEncontradaException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ClienteObrigacaoNaoEncontradaException.class)
    public ResponseEntity<ApiErrorDTO> handleClienteObrigacaoNaoEncontrada(
            ClienteObrigacaoNaoEncontradaException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ClienteAcessoNaoEncontradoException.class)
    public ResponseEntity<ApiErrorDTO> handleClienteAcessoNaoEncontrado(
            ClienteAcessoNaoEncontradoException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ClienteAnotacaoNaoEncontradaException.class)
    public ResponseEntity<ApiErrorDTO> handleClienteAnotacaoNaoEncontrada(
            ClienteAnotacaoNaoEncontradaException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(SimulacaoRtcCenarioNaoEncontradoException.class)
    public ResponseEntity<ApiErrorDTO> handleSimulacaoRtcCenarioNaoEncontrado(
            SimulacaoRtcCenarioNaoEncontradoException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(LimiteRequisicoesException.class)
    public ResponseEntity<ApiErrorDTO> handleLimite(LimiteRequisicoesException ex, HttpServletRequest request) {
        return buildError(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ClienteDocumentoNaoEncontradoException.class)
    public ResponseEntity<ApiErrorDTO> handleClienteDocumentoNaoEncontrado(
            ClienteDocumentoNaoEncontradoException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(SolicitacaoDocumentoNaoEncontradaException.class)
    public ResponseEntity<ApiErrorDTO> handleSolicitacaoDocumentoNaoEncontrada(
            SolicitacaoDocumentoNaoEncontradaException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), "/publico/solicitacoes");
    }

    @ExceptionHandler(SenhaInvalidaException.class)
    public ResponseEntity<ApiErrorDTO> handleSenhaInvalida(
            SenhaInvalidaException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.UNAUTHORIZED, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(RegraNegocioException.class)
    public ResponseEntity<ApiErrorDTO> handleRegraNegocio(
            RegraNegocioException ex,
            HttpServletRequest request
    ) {
        return buildError(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ExternalApiException.class)
    public ResponseEntity<ApiErrorDTO> handleExternalApi(
            ExternalApiException ex,
            HttpServletRequest request
    ) {
        return buildError(ex.getStatus(), ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorDTO> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(fieldError -> fieldError.getDefaultMessage())
                .orElse("Dados de entrada invalidos");
        return buildError(HttpStatus.BAD_REQUEST, message, request.getRequestURI());
    }

    /** Corpo que não é JSON válido (ou texto com codificação errada) é erro de quem enviou: 400, sem pilha no log. */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorDTO> handleCorpoIlegivel(HttpServletRequest request) {
        log.warn("Corpo ilegível em {}", request.getRequestURI());
        return buildError(HttpStatus.BAD_REQUEST, "Não foi possível ler os dados enviados", request.getRequestURI());
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MissingServletRequestPartException.class})
    public ResponseEntity<ApiErrorDTO> handleCampoAusente(Exception ex, HttpServletRequest request) {
        String campo = ex instanceof MissingServletRequestParameterException p ? p.getParameterName()
                : ((MissingServletRequestPartException) ex).getRequestPartName();
        return buildError(HttpStatus.BAD_REQUEST, "Campo obrigatório ausente: " + campo, request.getRequestURI());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorDTO> handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request
    ) {
        log.warn("Argumento invalido em {}: {}", request.getRequestURI(), ex.getMessage());
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI());
    }

    /** Rota inexistente é 404, não "Erro interno no servidor". */
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ApiErrorDTO> handleRotaInexistente(HttpServletRequest request) {
        return buildError(HttpStatus.NOT_FOUND, "Recurso não encontrado", request.getRequestURI());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorDTO> handleGeneric(Exception ex, HttpServletRequest request) {
        log.error("Erro não tratado em {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno no servidor", request.getRequestURI());
    }

    private ResponseEntity<ApiErrorDTO> buildError(HttpStatus status, String message, String path) {
        ApiErrorDTO apiError = new ApiErrorDTO(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                path
        );
        return ResponseEntity.status(status).body(apiError);
    }
}
