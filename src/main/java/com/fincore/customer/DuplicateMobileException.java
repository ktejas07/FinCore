package com.fincore.customer;

/**
 * Domain exception thrown when a unique customer identifier (mobile number, and
 * currently also PAN or Aadhaar hash in {@code CustomerService}) is already linked
 * to an existing customer account.
 *
 * <p><b>Previous Flow:</b> Thrown by {@code CustomerService} during
 * {@code registerCustomer}, {@code updateProfile}, {@code requestMobileChange},
 * and {@code confirmMobileChange}.
 *
 * <p><b>Current Responsibility:</b> Represents uniqueness conflicts cleanly at the
 * service layer so the client receives a clear error message.
 *
 * <p><b>Next Flow:</b> Caught by {@code GlobalExceptionHandler#handleDuplicateMobile}
 * and mapped to an HTTP {@code 409 Conflict} {@code ApiErrorResponse}.
 */
public class DuplicateMobileException extends RuntimeException {
    public DuplicateMobileException(String message) {
        super(message);
    }
}
