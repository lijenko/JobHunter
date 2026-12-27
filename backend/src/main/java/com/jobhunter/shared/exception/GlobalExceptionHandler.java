package com.jobhunter.shared.exception;

import com.jobhunter.ai.application.AiException;
import com.jobhunter.auth.application.AttemptLimiter;
import com.jobhunter.auth.application.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Recurso não encontrado", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return problem(HttpStatus.BAD_REQUEST, "Erro de validação",
                detail.isBlank() ? ex.getBindingResult().getAllErrors().toString() : detail);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Requisição inválida", ex.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Corpo da requisição inválido",
                "JSON malformado ou valor inválido (ex.: status/enum desconhecido)");
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class})
    public ProblemDetail handleBadParameter(Exception ex) {
        return problem(HttpStatus.BAD_REQUEST, "Parâmetro inválido", ex.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleTooLarge(MaxUploadSizeExceededException ex) {
        return problem(HttpStatus.PAYLOAD_TOO_LARGE, "Arquivo muito grande", "O limite é 10 MB");
    }

    @ExceptionHandler(AttemptLimiter.TooManyAttemptsException.class)
    public ProblemDetail handleTooMany(RuntimeException ex) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas", ex.getMessage());
    }

    @ExceptionHandler(AuthService.EmailInUseException.class)
    public ProblemDetail handleEmailInUse(RuntimeException ex) {
        return problem(HttpStatus.CONFLICT, "Conta já existe", ex.getMessage());
    }

    @ExceptionHandler(AiException.class)
    public ProblemDetail handleAi(AiException ex) {
        return switch (ex.kind()) {
            case UNAVAILABLE -> problem(HttpStatus.SERVICE_UNAVAILABLE, "IA desligada", ex.getMessage());
            case BUDGET_EXCEEDED -> problem(HttpStatus.TOO_MANY_REQUESTS, "Orçamento de IA atingido", ex.getMessage());
            case PROVIDER_ERROR, INVALID_OUTPUT -> problem(HttpStatus.BAD_GATEWAY, "Falha na IA", ex.getMessage());
        };
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setDetail(detail);
        return problem;
    }
}