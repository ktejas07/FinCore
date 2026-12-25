package com.fincore.account;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller exposing customer and admin bank account endpoints under
 * `/api/accounts`.
 *
 * <p>
 * <strong>Previous Flow:</strong> HTTP requests from the React frontend
 * (`frontend/src/api/accountApi.js`, called by `DashboardPage.jsx` and
 * `OpenAccountWizard.jsx`)
 * or direct API clients pass through Spring Security's stateless JWT filter
 * chain
 * (`SecurityConfig`: `.anyRequest().authenticated()` + `@EnableMethodSecurity`)
 * before reaching
 * this controller.
 *
 * <p>
 * <strong>Current Responsibility:</strong> Routes account lookup, opening,
 * freeze/unfreeze,
 * closure, and status-history requests. Uses
 * `@PreAuthorize("hasRole('CUSTOMER')")` /
 * `hasRole('ADMIN')` for RBAC (who can call which route), `@Valid` for request
 * body bean
 * validation, and extracts the caller's numeric ID from the verified JWT `sub`
 * claim
 * (`@AuthenticationPrincipal Jwt`) rather than trusting a client-supplied user
 * ID—preventing
 * identity spoofing and laying the groundwork for IDOR ownership checks in the
 * service layer.
 *
 * <p>
 * <strong>Next Flow:</strong> Delegates to `AccountService`
 * (`AccountServiceImpl`). Returned
 * DTOs are serialized to JSON; validation or domain exceptions are mapped to
 * `ApiErrorResponse`
 * payloads by `GlobalExceptionHandler`.
 */
@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    /**
     * Lists active account types (e.g., Savings, Current) for the account-opening
     * wizard (`GET /api/accounts/types`).
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/types")
    public List<AccountTypeResponse> getAccountTypes() {
        return accountService.getActiveAccountTypes();
    }

    /**
     * Lists active home branches with IFSC codes, sorted by name (`GET
     * /api/accounts/branches`).
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/branches")
    public List<BranchResponse> getBranches() {
        return accountService.getActiveBranches();
    }

    /**
     * Returns portfolio totals and all accounts belonging to the authenticated
     * customer (`GET /api/accounts`).
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping
    public AccountSummaryResponse getMyAccounts(@AuthenticationPrincipal Jwt jwt) {
        return accountService.getCustomerAccounts(extractCustomerId(jwt));
    }

    /**
     * Opens a new account for the JWT customer and returns HTTP 201 Created (`POST
     * /api/accounts`).
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping
    public ResponseEntity<AccountResponse> openAccount(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateAccountRequest request) {
        AccountResponse created = accountService.openAccount(extractCustomerId(jwt), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Fetches details for one account owned by the JWT customer (`GET
     * /api/accounts/{accountId}`). No current UI caller in `accountApi.js`.
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/{accountId}")
    public AccountResponse getAccount(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long accountId) {
        return accountService.getAccountDetails(extractCustomerId(jwt), accountId);
    }

    /**
     * Applies a customer-initiated `DEBIT_FREEZE` or `TOTAL_FREEZE` to an owned
     * account (`PATCH /api/accounts/{accountId}/freeze`).
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @PatchMapping("/{accountId}/freeze")
    public AccountResponse freezeAccount(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long accountId,
            @Valid @RequestBody FreezeAccountRequest request) {
        return accountService.freezeAccount(extractCustomerId(jwt), accountId, request);
    }

    /**
     * Lifts a customer freeze after verifying the `ACCOUNT_UNFREEZE` OTP (`PATCH
     * /api/accounts/{accountId}/unfreeze`).
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @PatchMapping("/{accountId}/unfreeze")
    public AccountResponse unfreezeAccount(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long accountId,
            @Valid @RequestBody UnfreezeAccountRequest request) {
        return accountService.unfreezeAccount(extractCustomerId(jwt), accountId, request);
    }

    /**
     * ADMIN-only route applying a `COMPLIANCE` freeze to any account (`PATCH
     * /api/accounts/admin/{accountId}/freeze`).
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/admin/{accountId}/freeze")
    public AccountResponse adminFreezeAccount(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long accountId,
            @Valid @RequestBody FreezeAccountRequest request) {
        return accountService.adminFreezeAccount(extractCustomerId(jwt), accountId, request);
    }

    /**
     * ADMIN-only route clearing any freeze, including compliance holds (`PATCH
     * /api/accounts/admin/{accountId}/unfreeze`). Optional body holds a reason
     * note.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/admin/{accountId}/unfreeze")
    public AccountResponse adminUnfreezeAccount(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long accountId,
            @Valid @RequestBody(required = false) AccountStatusRequest request) {
        String reason = request != null ? request.reason() : null;
        return accountService.adminUnfreezeAccount(extractCustomerId(jwt), accountId, reason);
    }

    /**
     * Permanently closes an owned account if balance is zero and not under
     * compliance freeze (`POST /api/accounts/{accountId}/close`).
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping("/{accountId}/close")
    public AccountResponse closeAccount(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long accountId,
            @Valid @RequestBody(required = false) AccountStatusRequest request) {
        String reason = request != null ? request.reason() : null;
        return accountService.closeAccount(extractCustomerId(jwt), accountId, reason);
    }

    /**
     * Returns newest-first status audit entries for an owned account (`GET
     * /api/accounts/{accountId}/history`).
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/{accountId}/history")
    public List<AccountStatusHistoryResponse> getAccountHistory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long accountId) {
        return accountService.getAccountHistory(extractCustomerId(jwt), accountId);
    }

    // Parse the signed JWT `sub` claim as the authenticated customer/admin ID so
    // callers cannot spoof another user ID.
    private Long extractCustomerId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
