package tn.chifaa.api;

import java.sql.SQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Turns exceptions into a small JSON body: {"error": code, "message": text}. */
@RestControllerAdvice
public class ErrorHandler {

    public record ErrorBody(String error, String message) {
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> onApi(ApiException e) {
        return body(e.status, e.code, e.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> onInvalidField(MethodArgumentNotValidException e) {
        String field = e.getFieldError() == null ? "body" : e.getFieldError().getField();
        return body(HttpStatus.BAD_REQUEST, "invalid_input", "Invalid field: " + field);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ErrorBody> onUnreadable(Exception e) {
        return body(HttpStatus.BAD_REQUEST, "invalid_input", "The request could not be read");
    }

    /**
     * The closed lists (age bands, statuses...) are checked by the database, so they exist in one place only.
     * PostgreSQL tells us which kind of rule was broken through its error code.
     */
    @ExceptionHandler
    ResponseEntity<ErrorBody> onDatabaseRule(DataIntegrityViolationException e) {
        String state = e.getMostSpecificCause() instanceof SQLException sql ? sql.getSQLState() : "";
        return "23505".equals(state)
                ? body(HttpStatus.CONFLICT, "already_exists", "This record already exists")
                : body(HttpStatus.BAD_REQUEST, "invalid_value", "A value is not allowed by the data catalogue");
    }

    private static ResponseEntity<ErrorBody> body(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ErrorBody(code, message));
    }
}
