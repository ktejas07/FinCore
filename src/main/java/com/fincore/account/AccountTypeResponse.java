package com.fincore.account;

import java.math.BigDecimal;

/**
 * Outgoing DTO describing an active bank account product (e.g., Savings or Current).
 *
 * <p><strong>Previous Flow:</strong> Built by `AccountServiceImpl.getActiveAccountTypes()` and
 * returned by `AccountController.getAccountTypes()` (`GET /api/accounts/types`).
 *
 * <p><strong>Current Responsibility:</strong> Exposes product code, display name, scaled minimum
 * balance (`BigDecimal`), and annual interest rate for display and deposit defaults in the UI.
 *
 * <p><strong>Next Flow:</strong> Serialized to JSON and consumed by `DashboardPage.jsx` →
 * `OpenAccountWizard.jsx` via `accountApi.fetchAccountTypes()`.
 */
public record AccountTypeResponse(
        String typeCode,
        String displayName,
        BigDecimal minimumBalance,
        BigDecimal interestRate
) {}
