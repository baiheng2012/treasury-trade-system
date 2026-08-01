package ca.demo.treasury.web;

/** Thrown by the web layer when a request is malformed in a way annotations cannot express. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
