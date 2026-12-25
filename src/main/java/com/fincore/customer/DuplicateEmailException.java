
package com.fincore.customer;

/**
 * Domain exception thrown when registration or an email-change flow attempts to
 * use an email address already registered to another customer.
 *
 * <p><b>Previous Flow:</b> Thrown by {@code CustomerService} in
 * {@code registerCustomer}, {@code requestEmailChange}, and {@code confirmEmailChange}.
 *
 * <p><b>Current Responsibility:</b> Signals an email uniqueness conflict cleanly
 * at the service layer instead of exposing a raw database constraint error.
 *
 * <p><b>Next Flow:</b> Caught by {@code GlobalExceptionHandler#handleDuplicateEmail}
 * and mapped to an HTTP {@code 409 Conflict} {@code ApiErrorResponse}.
 */
public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException(String message) {
        super(message);
    }
}
