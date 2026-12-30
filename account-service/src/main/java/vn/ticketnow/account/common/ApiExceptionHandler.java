package vn.ticketnow.account.common;

import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import tools.jackson.databind.exc.InvalidFormatException;
import vn.ticketnow.account.user.EmailAlreadyUsedException;

/**
 * Trả lỗi dạng ProblemDetail, thông báo tiếng Việt.
 * Không ghi log lỗi dữ liệu đầu vào, vì nội dung lỗi có thể chứa mật khẩu.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail handleEmailAlreadyUsed(EmailAlreadyUsedException e) {
        return problem(HttpStatus.CONFLICT, "Email đã tồn tại", "Email này đã được đăng ký.");
    }

    @ExceptionHandler
    ProblemDetail handleBadRequest(BadRequestException e) {
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ", e.getMessage());
        body.setProperty("errors", Map.of(e.getField(), e.getMessage()));
        return body;
    }

    @ExceptionHandler
    ProblemDetail handleConflict(ConflictException e) {
        return problem(HttpStatus.CONFLICT, "Không thực hiện được", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleNotFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "Không tìm thấy", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleUnauthorized(UnauthorizedException e) {
        return problem(HttpStatus.UNAUTHORIZED, "Chưa đăng nhập", e.getMessage());
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ProblemDetail handleDatabaseError(Exception e) {
        log.error("Lỗi database", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi hệ thống",
                "Hệ thống đang gặp lỗi. Vui lòng thử lại sau.");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new TreeMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return invalid(e, errors, headers, status, request);
    }

    /** Tham số trên URL vượt giới hạn, ví dụ size=101. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new TreeMap<>();
        e.getParameterValidationResults().forEach(result -> errors.put(
                result.getMethodParameter().getParameterName(),
                result.getResolvableErrors().getFirst().getDefaultMessage()));
        return invalid(e, errors, headers, status, request);
    }

    /** Tham số trên URL sai kiểu, ví dụ page=abc. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String name = e instanceof MethodArgumentTypeMismatchException m ? m.getName() : e.getPropertyName();
        return invalid(e, Map.of(name == null ? "?" : name, invalidValue(e.getRequiredType())),
                headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // JSON đúng cú pháp nhưng giá trị sai, ví dụ vai trò không có thật.
        if (e.getCause() instanceof InvalidFormatException cause && !cause.getPath().isEmpty()
                && cause.getPath().getLast().getPropertyName() != null) {
            return invalid(e, Map.of(cause.getPath().getLast().getPropertyName(),
                    invalidValue(cause.getTargetType())), headers, status, request);
        }
        ProblemDetail body = problem(status, "Dữ liệu không hợp lệ", "Nội dung gửi lên không phải JSON hợp lệ.");
        return handleExceptionInternal(e, body, headers, status, request);
    }

    private ResponseEntity<Object> invalid(Exception e, Map<String, String> errors,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = problem(status, "Dữ liệu không hợp lệ", "Dữ liệu gửi lên không hợp lệ.");
        body.setProperty("errors", errors);
        return handleExceptionInternal(e, body, headers, status, request);
    }

    private static String invalidValue(Class<?> type) {
        return type != null && type.isEnum()
                ? "Giá trị phải là một trong: " + Arrays.toString(type.getEnumConstants()) + "."
                : "Giá trị không hợp lệ.";
    }

    private static ProblemDetail problem(HttpStatusCode status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
