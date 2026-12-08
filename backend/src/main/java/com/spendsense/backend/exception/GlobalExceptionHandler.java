package com.spendsense.backend.exception;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.spendsense.backend.dto.response.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(ResourceNotFoundException.class)
	public ResponseEntity<ApiErrorResponse> handleNotFound(
			ResourceNotFoundException exception, HttpServletRequest request) {
		return errorResponse(HttpStatus.NOT_FOUND, exception.getMessage(), request.getRequestURI(), Map.of());
	}

	@ExceptionHandler(BusinessRuleException.class)
	public ResponseEntity<ApiErrorResponse> handleBusinessRule(
			BusinessRuleException exception, HttpServletRequest request) {
		return errorResponse(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage(), request.getRequestURI(), Map.of());
	}

	@ExceptionHandler(ErrorResponseException.class)
	public ResponseEntity<ApiErrorResponse> handleFrameworkError(
			ErrorResponseException exception, HttpServletRequest request) {
		HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
		String message = exception instanceof org.springframework.web.server.ResponseStatusException responseStatus
                && responseStatus.getReason() != null ? responseStatus.getReason() : status.getReasonPhrase();
        return errorResponse(status, message, request.getRequestURI(), Map.of());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiErrorResponse> handleValidation(
			MethodArgumentNotValidException exception, HttpServletRequest request) {
		Map<String, String> fieldErrors = exception.getBindingResult().getFieldErrors().stream()
				.collect(Collectors.toMap(
						fieldError -> fieldError.getField(),
						fieldError -> fieldError.getDefaultMessage() == null ? "Invalid value" : fieldError.getDefaultMessage(),
						(first, ignored) -> first));

		return errorResponse(HttpStatus.BAD_REQUEST, "Validation failed", request.getRequestURI(), fieldErrors);
	}

	@ExceptionHandler({HttpMessageNotReadableException.class, TypeMismatchException.class})
	public ResponseEntity<ApiErrorResponse> handleInvalidRequest(Exception exception, HttpServletRequest request) {
		return errorResponse(HttpStatus.BAD_REQUEST, "Invalid request body or parameter",
				request.getRequestURI(), Map.of());
	}

	@ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleOversizedUpload(HttpServletRequest request) {
        return errorResponse(HttpStatus.PAYLOAD_TOO_LARGE, "Statement exceeds the upload limit", request.getRequestURI(), Map.of());
    }

    @ExceptionHandler({org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            org.springframework.web.multipart.MultipartException.class})
    public ResponseEntity<ApiErrorResponse> handleMultipart(HttpServletRequest request) {
        return errorResponse(HttpStatus.BAD_REQUEST, "Provide a valid multipart file upload", request.getRequestURI(), Map.of());
    }

    @ExceptionHandler(Exception.class)
	public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception exception, HttpServletRequest request) {
		LOGGER.error("Unhandled request failure for {} ({})", request.getRequestURI(), exception.getClass().getSimpleName());
		return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred",
				request.getRequestURI(), Map.of());
	}

	private ResponseEntity<ApiErrorResponse> errorResponse(
			HttpStatus status, String message, String path, Map<String, String> fieldErrors) {
		ApiErrorResponse body = new ApiErrorResponse(
				Instant.now(), status.value(), status.getReasonPhrase(), message, path, fieldErrors);
		return ResponseEntity.status(status).body(body);
	}
}
