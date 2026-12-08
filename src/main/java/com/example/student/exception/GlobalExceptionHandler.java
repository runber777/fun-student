package com.example.student.exception;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<AppError> invalidBody(MethodArgumentNotValidException exception) {
        return invalidInput(exception.getBindingResult().getFieldError());
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<AppError> invalidMethodArguments(HandlerMethodValidationException exception) {
        var bodyErrors = exception.getBeanResults().stream()
                .filter(result -> result.getMethodParameter().hasParameterAnnotation(RequestBody.class))
                .findFirst();
        if (bodyErrors.isPresent()) {
            return invalidInput(bodyErrors.get().getFieldError());
        }
        return invalidParameter();
    }

    @ExceptionHandler({ConstraintViolationException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<AppError> invalidParameter() {
        log.debug("Запрос отклонён: неверные параметры");
        return error(HttpStatus.BAD_REQUEST, "VALIDATION", "INVALID_PARAMETER", "Проверьте параметры запроса.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<AppError> invalidJson() {
        log.debug("Запрос отклонён: некорректное тело запроса");
        return error(HttpStatus.BAD_REQUEST, "VALIDATION", "INVALID_JSON", "Некорректное тело запроса.");
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<AppError> notFound(EntityNotFoundException exception) {
        log.debug("Запрошенная запись не найдена");
        return error(HttpStatus.NOT_FOUND, "BUSINESS", "NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler(EmailAlreadyExistsException.class)
    public ResponseEntity<AppError> duplicateEmail(EmailAlreadyExistsException exception) {
        log.warn("Создание пользователя отклонено: почта уже занята");
        return error(HttpStatus.CONFLICT, "BUSINESS", "EMAIL_ALREADY_EXISTS", exception.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<AppError> unauthorized() {
        log.warn("Вход отклонён: неверные учётные данные");
        return error(HttpStatus.UNAUTHORIZED, "AUTH", "UNAUTHORIZED", "Не удалось выполнить вход. Проверьте почту и пароль.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<AppError> forbidden() {
        log.warn("Доступ запрещён: недостаточно прав");
        return error(HttpStatus.FORBIDDEN, "AUTH", "FORBIDDEN", "Недостаточно прав для этого действия.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<AppError> databaseError(DataAccessException exception) {
        log.error("Database operation failed", exception);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "DATABASE_ERROR", "Ошибка при работе с базой данных.");
    }

    @ExceptionHandler(NullPointerException.class)
    public ResponseEntity<AppError> internalError(NullPointerException exception) {
        log.error("Unexpected null value", exception);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "INTERNAL_ERROR", "Внутренняя ошибка сервера.");
    }

    private ResponseEntity<AppError> invalidInput(FieldError fieldError) {
        log.debug("Запрос отклонён: данные не прошли валидацию");
        String message = fieldError == null ? "Проверьте поля запроса."
                : fieldError.getField() + ": " + fieldError.getDefaultMessage();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION", "INVALID_INPUT", message);
    }

    private ResponseEntity<AppError> error(HttpStatus status, String type, String code, String message) {
        return ResponseEntity.status(status).body(new AppError(type, code, status.value(), message));
    }
}
