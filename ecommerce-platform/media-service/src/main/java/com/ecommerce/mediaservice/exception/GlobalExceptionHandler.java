package com.ecommerce.mediaservice.exception;

import com.ecommerce.mediaservice.dto.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

// Turns every exception into a JSON ErrorResponse with the right status code, so no 5xx leaks unhandled.
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 400: wrong type, empty file, content not matching the declared type
    @ExceptionHandler(InvalidImageException.class)
    public ResponseEntity<ErrorResponse> handleInvalidImage(InvalidImageException exception) {
        return build(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    // 400: file over 2 MB (ADR-011 returns 400 for every upload failure)
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleTooLarge(MaxUploadSizeExceededException exception) {
        return build(HttpStatus.BAD_REQUEST, "File too large (max 2 MB)");
    }

    // 400: no "file" part, or a missing required parameter (e.g. ?productId=)
    @ExceptionHandler({MissingServletRequestPartException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<ErrorResponse> handleMissingInput(Exception exception) {
        return build(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    // 400: the request isn't multipart/form-data
    @ExceptionHandler({MultipartException.class, HttpMediaTypeNotSupportedException.class})
    public ResponseEntity<ErrorResponse> handleNotMultipart(Exception exception) {
        return build(HttpStatus.BAD_REQUEST, "Expected a multipart/form-data upload with a \"file\" part");
    }

    // 403: authenticated but not allowed
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException exception) {
        return build(HttpStatus.FORBIDDEN, "Access denied");
    }

    // 403: avatars can't be deleted
    @ExceptionHandler(AvatarDeleteNotAllowedException.class)
    public ResponseEntity<ErrorResponse> handleAvatarDelete(AvatarDeleteNotAllowedException exception) {
        return build(HttpStatus.FORBIDDEN, exception.getMessage());
    }

    // 404: image or product missing, or owned by another seller
    @ExceptionHandler({MediaNotFoundException.class, ProductNotFoundException.class})
    public ResponseEntity<ErrorResponse> handleNotFound(RuntimeException exception) {
        return build(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    // 404: unknown path
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException exception) {
        return build(HttpStatus.NOT_FOUND, "Not found");
    }

    // 405: wrong HTTP method
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException exception) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, exception.getMessage());
    }

    // 503: product-service or the image storage can't be reached
    @ExceptionHandler(ServiceUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleUnavailable(ServiceUnavailableException exception) {
        log.error(exception.getMessage(), exception.getCause());
        return build(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
    }

    // 500: anything unexpected; details go to the log, not to the client
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception exception) {
        log.error("Unexpected error", exception);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
    }

    private ResponseEntity<ErrorResponse> build(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(status.value(), message, null));
    }
}
