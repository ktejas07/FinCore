package com.fincore.account;

/**
 * Unchecked domain exception signaling a business-rule violation on a bank account operation.
 *
 * <p><strong>Previous Flow:</strong> Thrown by `AccountServiceImpl` during account opening
 * (under 18, inactive type/branch, deposit below minimum), freeze/unfreeze (invalid state or
 * compliance freeze restriction), or closure (already closed, compliance freeze, non-zero balance).
 *
 * <p><strong>Current Responsibility:</strong> Carries a user-facing reason explaining why the
 * requested account state transition or onboarding step was rejected.
 *
 * <p><strong>Next Flow:</strong> Caught by `GlobalExceptionHandler.handleAccountOperation(...)`,
 * which returns HTTP `400 Bad Request` with an `ApiErrorResponse` JSON body.
 */
public class AccountOperationException extends RuntimeException {
    public AccountOperationException(String message) {
        super(message);
    }
}
