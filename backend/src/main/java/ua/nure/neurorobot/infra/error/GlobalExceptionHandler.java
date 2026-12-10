package ua.nure.neurorobot.infra.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

/**
 * The one place that turns exceptions of REST requests into {@code application/problem+json}
 * (architecture section b.6): {@link ApiException}, Bean Validation errors, malformed requests, framework errors,
 * the {@link UnsupportedOperationException} of skeleton stubs (501) and everything unknown (500).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final int MAX_ERRORS = 50;
    private static final int MAX_FIELD = 120;
    private static final int MAX_MESSAGE = 200;

    /**
     * An expected failure thrown by a service.
     *
     * @param exception the failure
     * @param request   the request
     * @return the status of the code and its problem body
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> handleApiException(ApiException exception, HttpServletRequest request) {
        ProblemDetail problem = Problems.of(exception, request.getRequestURI());
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(problem.status()).contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (problem.retryAfterSeconds() != null) {
            builder.header(HttpHeaders.RETRY_AFTER, String.valueOf(problem.retryAfterSeconds()));
        }
        return builder.body(problem);
    }

    /**
     * A route whose module is still a skeleton stub.
     *
     * @param exception thrown by the stub
     * @param request   the request
     * @return 501
     */
    @ExceptionHandler(UnsupportedOperationException.class)
    public ResponseEntity<ProblemDetail> handleNotImplemented(UnsupportedOperationException exception, HttpServletRequest request) {
        String detail = exception.getMessage() == null ? "This operation is not implemented yet." : exception.getMessage();
        return respond(Problems.notImplemented(detail, request.getRequestURI()));
    }

    /**
     * A request body that failed Bean Validation.
     *
     * @param exception the binding result
     * @param request   the request
     * @return 400 {@code VALIDATION_FAILED} with field errors
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleInvalidBody(MethodArgumentNotValidException exception, HttpServletRequest request) {
        List<FieldErrorDto> errors = new ArrayList<>();
        for (ObjectError error : exception.getBindingResult().getAllErrors()) {
            add(errors, error instanceof FieldError field ? field.getField() : error.getObjectName(), error.getDefaultMessage());
        }
        return respond(Problems.validation(errors, request.getRequestURI()));
    }

    /**
     * Path, query or body parameters that failed method validation.
     *
     * @param exception the validation results
     * @param request   the request
     * @return 400 {@code VALIDATION_FAILED} with field errors
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ProblemDetail> handleInvalidParameters(HandlerMethodValidationException exception, HttpServletRequest request) {
        List<FieldErrorDto> errors = new ArrayList<>();
        for (ParameterValidationResult result : exception.getParameterValidationResults()) {
            String parameter = result.getMethodParameter().getParameterName();
            if (parameter == null) {
                parameter = "parameter";
            }
            if (result instanceof ParameterErrors bodyErrors) {
                for (FieldError field : bodyErrors.getFieldErrors()) {
                    add(errors, field.getField(), field.getDefaultMessage());
                }
                for (ObjectError global : bodyErrors.getGlobalErrors()) {
                    add(errors, parameter, global.getDefaultMessage());
                }
            } else {
                for (MessageSourceResolvable error : result.getResolvableErrors()) {
                    add(errors, parameter, error.getDefaultMessage());
                }
            }
        }
        return respond(Problems.validation(errors, request.getRequestURI()));
    }

    /**
     * Constraint violations raised below the web layer.
     *
     * @param exception the violations
     * @param request   the request
     * @return 400 {@code VALIDATION_FAILED} with field errors
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolations(ConstraintViolationException exception, HttpServletRequest request) {
        List<FieldErrorDto> errors = new ArrayList<>();
        for (ConstraintViolation<?> violation : exception.getConstraintViolations()) {
            add(errors, String.valueOf(violation.getPropertyPath()), violation.getMessage());
        }
        return respond(Problems.validation(errors, request.getRequestURI()));
    }

    /**
     * A body that is missing or is not JSON of the expected shape, or a parameter of the wrong type.
     *
     * @param exception the failure
     * @param request   the request
     * @return 400 {@code MALFORMED_REQUEST}
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, TypeMismatchException.class})
    public ResponseEntity<ProblemDetail> handleMalformed(Exception exception, HttpServletRequest request) {
        log.debug("Malformed request {} {}: {}", request.getMethod(), request.getRequestURI(), exception.getMessage());
        return respond(Problems.of(ProblemCode.MALFORMED_REQUEST,
                "The request body or a parameter is missing or malformed.", request.getRequestURI()));
    }

    /**
     * Everything else: framework errors keep their status, unknown exceptions become 500 without details.
     *
     * @param exception the failure
     * @param request   the request
     * @return the problem body
     * @throws Exception the same exception, when it is a Spring Security exception: the security filter chain
     *                   answers those (401 or 403)
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleOther(Exception exception, HttpServletRequest request) throws Exception {
        if (exception instanceof AccessDeniedException || exception instanceof AuthenticationException) {
            throw exception;
        }
        if (exception instanceof ErrorResponse framework) {
            int status = framework.getStatusCode().value();
            if (status < 500) {
                log.debug("Rejected request {} {}: {}", request.getMethod(), request.getRequestURI(), exception.getMessage());
                return respond(Problems.of(ProblemCode.MALFORMED_REQUEST, status, "The request cannot be processed.",
                        request.getRequestURI()));
            }
        }
        log.error("Unexpected error for {} {}", request.getMethod(), request.getRequestURI(), exception);
        return respond(Problems.of(ProblemCode.INTERNAL_ERROR, "An unexpected error occurred.", request.getRequestURI()));
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.status()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    private static void add(List<FieldErrorDto> errors, String field, String message) {
        if (errors.size() >= MAX_ERRORS) {
            return;
        }
        errors.add(new FieldErrorDto(clip(field == null ? "" : field, MAX_FIELD), clip(message == null ? "invalid" : message, MAX_MESSAGE)));
    }

    private static String clip(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
