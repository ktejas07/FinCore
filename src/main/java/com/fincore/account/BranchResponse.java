package com.fincore.account;

/**
 * Outgoing DTO describing an active home branch and its IFSC code.
 *
 * <p><strong>Previous Flow:</strong> Built by `AccountServiceImpl.getActiveBranches()` and
 * returned by `AccountController.getBranches()` (`GET /api/accounts/branches`).
 *
 * <p><strong>Current Responsibility:</strong> Immutable Java `record` exposing branch selection
 * metadata without leaking the JPA entity `Branch`.
 *
 * <p><strong>Next Flow:</strong> Serialized to JSON and consumed by `DashboardPage.jsx` →
 * `OpenAccountWizard.jsx` via `accountApi.fetchBranches()`.
 */
public record BranchResponse(
        String branchCode,
        String branchName,
        String ifscCode,
        String city,
        String state
) {}
