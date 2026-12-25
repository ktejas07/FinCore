package com.fincore.account;

import java.util.List;

/**
 * Service-layer contract for all bank account lifecycle operations.
 *
 * <p><strong>Previous Flow:</strong> Called by `AccountController` after JWT authentication and
 * `@PreAuthorize` role checks succeed.
 *
 * <p><strong>Current Responsibility:</strong> Defines the business operations for reading active
 * catalog data (account types, branches), fetching customer account summaries/details/history,
 * opening accounts, applying/lifting customer or compliance freezes, and closing accounts.
 * Keeping an interface decouples the web controller from `AccountServiceImpl`.
 *
 * <p><strong>Next Flow:</strong> Implemented by `AccountServiceImpl`, which coordinates JPA
 * repositories, OTP checks, status audit history, and security alerts.
 */
public interface AccountService {

    List<AccountTypeResponse> getActiveAccountTypes();

    List<BranchResponse> getActiveBranches();

    AccountSummaryResponse getCustomerAccounts(Long customerId);

    AccountResponse getAccountDetails(Long customerId, Long accountId);

    AccountResponse openAccount(Long customerId, CreateAccountRequest request);

    AccountResponse freezeAccount(Long customerId, Long accountId, FreezeAccountRequest request);

    AccountResponse unfreezeAccount(Long customerId, Long accountId, UnfreezeAccountRequest request);

    AccountResponse adminFreezeAccount(Long adminId, Long accountId, FreezeAccountRequest request);

    AccountResponse adminUnfreezeAccount(Long adminId, Long accountId, String reason);

    AccountResponse closeAccount(Long customerId, Long accountId, String reason);

    List<AccountStatusHistoryResponse> getAccountHistory(Long customerId, Long accountId);
}
