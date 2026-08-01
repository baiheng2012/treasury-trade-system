package ca.demo.treasury.service;

/** Thrown when an operation violates a business rule that is not a pure state-machine rule. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
