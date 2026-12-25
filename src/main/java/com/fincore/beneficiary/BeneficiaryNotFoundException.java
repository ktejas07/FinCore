package com.fincore.beneficiary;

/**
 * Domain exception thrown when a beneficiary does not exist, belongs to another
 * customer, or has been soft-deleted.
 *
 * <p><b>Previous Flow:</b> Thrown by {@code BeneficiaryServiceImpl#findOwned}
 * and {@code BeneficiaryServiceImpl#getBeneficiaryHistory}.
 *
 * <p><b>Current Responsibility:</b> Signals a missing/inaccessible payee without
 * leaking whether another customer owns that ID (both cases return the same error).
 *
 * <p><b>Next Flow:</b> Caught by {@code GlobalExceptionHandler#handleBeneficiaryNotFound}
 * and mapped to an HTTP {@code 404 Not Found} {@code ApiErrorResponse}.
 */
public class BeneficiaryNotFoundException extends RuntimeException {
    public BeneficiaryNotFoundException(String message) { super(message); }
}
