package ca.demo.treasury.web;

import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * Uniform JSON error body returned for every failed request.
 *
 * @param status  numeric HTTP status code
 * @param error   standard reason phrase of the status, e.g. "Not Found"
 * @param message human-readable summary, safe to show to API clients
 * @param details optional list of specifics, e.g. one entry per invalid field
 */
public record ApiError(int status, String error, String message, List<String> details) {

    public static ApiError of(HttpStatus httpStatus, String message, List<String> details) {
        return new ApiError(httpStatus.value(), httpStatus.getReasonPhrase(), message, details);
    }
}
