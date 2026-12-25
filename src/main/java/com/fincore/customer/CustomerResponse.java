package com.fincore.customer;

import java.time.LocalDateTime;

/**
 * Response DTO returned immediately after a new customer registers.
 *
 * <p><b>Previous Flow:</b> Built and returned by
 * {@code CustomerService#registerCustomer}.
 *
 * <p><b>Current Responsibility:</b> Gives the frontend the newly created customer's
 * summary alongside {@code verificationOtpId} and {@code maskedEmail} so the user
 * can move straight to the registration OTP verification step. Excludes sensitive
 * fields such as {@code passwordHash}, {@code panNumber}, and {@code aadhaarHash}.
 *
 * <p><b>Next Flow:</b> Returned as HTTP {@code 201 Created} from
 * {@code CustomerController#registerCustomer} to {@code RegisterPage.jsx} via
 * {@code authApi.js#registerCustomer}, which then submits the OTP to
 * {@code /api/auth/verify-registration}.
 */
public record CustomerResponse(
        Long customerId,
        String fullName,
        String email,
        String mobileNumber,
        String accountStatus,
        boolean emailVerified,
        Long verificationOtpId,
        String maskedEmail,
        String message,
        LocalDateTime createdAt
) {}
