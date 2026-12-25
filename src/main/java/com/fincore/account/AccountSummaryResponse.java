package com.fincore.account;

import java.math.BigDecimal;
import java.util.List;

/**
 * Outgoing portfolio summary DTO combining aggregate counts/balance with the customer's accounts.
 *
 * <p><strong>Previous Flow:</strong> Built by `AccountServiceImpl.getCustomerAccounts(...)` and
 * returned by `AccountController.getMyAccounts(...)` (`GET /api/accounts`).
 *
 * <p><strong>Current Responsibility:</strong> Delivers total account count, count of `ACTIVE`
 * accounts, summed balance across non-closed accounts (`BigDecimal` scaled to 2 decimals), currency
 * (`INR`), and the list of `AccountResponse` items so the dashboard renders KPI cards in one call.
 *
 * <p><strong>Next Flow:</strong> Serialized to JSON and consumed by `DashboardPage.jsx` via
 * `accountApi.fetchMyAccounts()`.
 */
public record AccountSummaryResponse(
        int totalAccounts,
        long activeAccounts,
        BigDecimal totalBalance,
        String currency,
        List<AccountResponse> accounts
) {}
