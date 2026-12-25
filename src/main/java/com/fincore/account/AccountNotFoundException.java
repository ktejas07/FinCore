package com.fincore.account;

/**
 * Unchecked domain exception signaling that a requested bank account does not exist or is not
 * owned by the authenticated customer.
 *
 * <p><strong>Previous Flow:</strong> Thrown by `AccountServiceImpl` (`findOwnedAccount`,
 * `adminFreezeAccount`, `adminUnfreezeAccount`).
 *
 * <p><strong>Current Responsibility:</strong> Signals a missing/unowned resource without leaking
 * whether another customer's account ID exists (helping prevent IDOR enumeration).
 *
 * <p><strong>Next Flow:</strong> Caught by `GlobalExceptionHandler.handleAccountNotFound(...)`,
 * which returns HTTP `404 Not Found` with an `ApiErrorResponse` JSON body.
 */
public class AccountNotFoundException extends RuntimeException {
    public AccountNotFoundException(String message) {
        super(message);
    }
}
