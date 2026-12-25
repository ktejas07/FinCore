package com.fincore.beneficiary;

/**
 * Domain exception thrown when a beneficiary request violates a business rule
 * (for example, mismatched confirmation account number, invalid IFSC, adding own
 * account, closed internal account, or invalid status transition).
 *
 * <p><b>Previous Flow:</b> Thrown by {@code BeneficiaryServiceImpl} during
 * {@code addBeneficiary}, {@code confirmBeneficiary}, {@code activateBeneficiary},
 * and {@code deactivateBeneficiary}.
 *
 * <p><b>Current Responsibility:</b> Separates recoverable client/business-rule
 * errors from unexpected server failures so the API returns a clear message.
 *
 * <p><b>Next Flow:</b> Caught by {@code GlobalExceptionHandler#handleBeneficiaryOperation}
 * and mapped to an HTTP {@code 400 Bad Request} {@code ApiErrorResponse}.
 */
public class BeneficiaryOperationException extends RuntimeException {
    public BeneficiaryOperationException(String message) { super(message); }
}
