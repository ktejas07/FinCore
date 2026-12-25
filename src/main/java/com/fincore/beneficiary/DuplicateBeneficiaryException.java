package com.fincore.beneficiary;

/**
 * Domain exception thrown when a customer attempts to add a beneficiary with the
 * same account number and IFSC as an existing non-deleted payee.
 *
 * <p><b>Previous Flow:</b> Thrown by {@code BeneficiaryServiceImpl#addBeneficiary}
 * when {@code BeneficiaryRepository#existsByCustomerIdAndAccountNumberAndIfscCodeAndStatusNot}
 * returns {@code true}.
 *
 * <p><b>Current Responsibility:</b> Maps duplicate-payee attempts to a clear
 * conflict response rather than failing with a generic database constraint error.
 *
 * <p><b>Next Flow:</b> Caught by {@code GlobalExceptionHandler#handleDuplicateBeneficiary}
 * and mapped to an HTTP {@code 409 Conflict} {@code ApiErrorResponse}.
 */
public class DuplicateBeneficiaryException extends RuntimeException {
    public DuplicateBeneficiaryException(String message) { super(message); }
}
