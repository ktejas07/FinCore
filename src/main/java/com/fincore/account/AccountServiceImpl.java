package com.fincore.account;

import com.fincore.customer.CustomerRepository;
import com.fincore.otp.OtpService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.List;

/**
 * Core business-logic implementation for bank account onboarding, ownership checks, freeze/unfreeze
 * workflows, closure, and status audit logging.
 *
 * <p><strong>Previous Flow:</strong> Invoked by `AccountController` with the caller ID extracted
 * from the verified JWT `sub` claim.
 *
 * <p><strong>Current Responsibility:</strong> Enforces domain invariants inside Spring-managed
 * `@Transactional` boundaries so multi-step changes (saving the account, writing
 * `ACCOUNT_STATUS_HISTORY`, and consuming an OTP) commit or roll back atomically. Key patterns:
 * <ul>
 *   <li>IDOR protection via `findOwnedAccount(customerId, accountId)` so customers can only view
 *       or mutate their own accounts.</li>
 *   <li>`BigDecimal` arithmetic scaled to 4 decimals on save (`NUMBER(19, 4)`) and 2 decimals in
 *       responses (`scaleMoney`) to avoid floating-point rounding errors.</li>
 *   <li>Freeze ownership separation: `CUSTOMER` vs `COMPLIANCE` holds, where only an admin can
 *       unfreeze a compliance hold and customers cannot close a compliance-frozen account.</li>
 *   <li>OTP enforcement via `OtpService`: `ACCOUNT_KYC` OTP consumed at opening and
 *       `ACCOUNT_UNFREEZE` OTP verified+consumed on customer unfreeze.</li>
 *   <li>PAN masking (`XXXXXX` + last 4 characters) before returning account DTOs.</li>
 * </ul>
 *
 * <p><strong>Next Flow:</strong> Reads/writes Oracle tables via `BankAccountRepository`,
 * `AccountTypeRepository`, `BranchRepository`, `AccountStatusHistoryRepository`, and
 * `CustomerRepository`; calls `OtpService` for OTP consumption and alert dispatch; returns DTOs
 * to `AccountController` or throws `AccountNotFoundException` / `AccountOperationException`
 * handled by `GlobalExceptionHandler`.
 */
@Service
public class AccountServiceImpl implements AccountService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_FROZEN = "FROZEN";
    private static final String STATUS_CLOSED = "CLOSED";
    private static final String FREEZE_OWNER_CUSTOMER = "CUSTOMER";
    private static final String FREEZE_OWNER_COMPLIANCE = "COMPLIANCE";

    private final BankAccountRepository accountRepository;
    private final AccountTypeRepository accountTypeRepository;
    private final BranchRepository branchRepository;
    private final AccountStatusHistoryRepository statusHistoryRepository;
    private final CustomerRepository customerRepository;
    private final OtpService otpService;

    public AccountServiceImpl(
            BankAccountRepository accountRepository,
            AccountTypeRepository accountTypeRepository,
            BranchRepository branchRepository,
            AccountStatusHistoryRepository statusHistoryRepository,
            CustomerRepository customerRepository,
            OtpService otpService) {
        this.accountRepository = accountRepository;
        this.accountTypeRepository = accountTypeRepository;
        this.branchRepository = branchRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.customerRepository = customerRepository;
        this.otpService = otpService;
    }

    /** Returns active account types with minimum balance formatted to 2 decimal places (`readOnly` transaction skips dirty checking). */
    @Override
    @Transactional(readOnly = true)
    public List<AccountTypeResponse> getActiveAccountTypes() {
        return accountTypeRepository.findByActive(1).stream()
                .map(t -> new AccountTypeResponse(
                        t.getTypeCode(),
                        t.getDisplayName(),
                        scaleMoney(t.getMinimumBalance()),
                        t.getInterestRate()
                ))
                .toList();
    }

    /** Returns active branches sorted alphabetically by branch name for onboarding selection. */
    @Override
    @Transactional(readOnly = true)
    public List<BranchResponse> getActiveBranches() {
        return branchRepository.findByActiveOrderByBranchNameAsc(1).stream()
                .map(b -> new BranchResponse(
                        b.getBranchCode(),
                        b.getBranchName(),
                        b.getIfscCode(),
                        b.getCity(),
                        b.getState()
                ))
                .toList();
    }

    /** Lists all accounts for a customer and computes active count and total non-closed balance using exact `BigDecimal` addition. */
    @Override
    @Transactional(readOnly = true)
    public AccountSummaryResponse getCustomerAccounts(Long customerId) {
        List<AccountResponse> accounts = accountRepository
                .findByCustomerIdOrderByCreatedAtDesc(customerId)
                .stream()
                .map(this::toResponse)
                .toList();

        long activeCount = accounts.stream()
                .filter(a -> STATUS_ACTIVE.equals(a.status()))
                .count();

        BigDecimal totalBalance = accounts.stream()
                .filter(a -> !STATUS_CLOSED.equals(a.status()))
                .map(AccountResponse::balance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new AccountSummaryResponse(
                accounts.size(),
                activeCount,
                scaleMoney(totalBalance),
                "INR",
                accounts
        );
    }

    /** Returns details for a single account only if it belongs to the requesting customer (IDOR check). */
    @Override
    @Transactional(readOnly = true)
    public AccountResponse getAccountDetails(Long customerId, Long accountId) {
        return toResponse(findOwnedAccount(customerId, accountId));
    }

    /**
     * Opens a new bank account inside a single write transaction.
     * Validates applicant age (18+), consumes the previously verified KYC OTP, checks active account
     * type/branch and minimum initial deposit, assigns a daily limit and unique 12-digit Oracle
     * sequence account number, persists the account + initial audit record, and triggers an alert.
     */
    @Override
    @Transactional
    public AccountResponse openAccount(Long customerId, CreateAccountRequest request) {
        int age = Period.between(request.dateOfBirth(), LocalDate.now()).getYears();
        if (age < 18) {
            throw new AccountOperationException(
                    "Applicant must be at least 18 years old to open an account");
        }

        // Consume the already-verified KYC OTP so it cannot be replayed for a second account opening.
        otpService.consumeVerifiedKycOtp(customerId, request.kycOtpId());

        String normalizedType = request.typeCode().trim().toUpperCase();
        AccountType accountType = accountTypeRepository.findById(normalizedType)
                .filter(AccountType::isActive)
                .orElseThrow(() -> new AccountOperationException(
                        "Unsupported or inactive account type: " + normalizedType));

        String normalizedBranch = request.branchCode().trim().toUpperCase();
        Branch branch = branchRepository.findById(normalizedBranch)
                .filter(Branch::isActive)
                .orElseThrow(() -> new AccountOperationException(
                        "Invalid or inactive home branch: " + normalizedBranch));

        // Keep 4 fractional digits in the DB to match Oracle NUMBER(19, 4) precision.
        BigDecimal deposit = request.initialDeposit().setScale(4, RoundingMode.HALF_UP);
        if (deposit.compareTo(accountType.getMinimumBalance()) < 0) {
            throw new AccountOperationException(
                    "Initial deposit must be at least " + scaleMoney(accountType.getMinimumBalance())
                            + " INR for " + accountType.getDisplayName());
        }

        // Current accounts allow a higher daily transfer cap than savings accounts.
        BigDecimal dailyLimit = "CURRENT".equals(normalizedType)
                ? new BigDecimal("500000.0000")
                : new BigDecimal("100000.0000");

        // Fetch next unique 12-digit number from Oracle sequence FINCORE_ACCOUNT_NO_SEQ.
        Long seq = accountRepository.nextAccountNumberSequence();
        String accountNumber = String.valueOf(seq);

        BankAccount account = new BankAccount();
        account.setCustomerId(customerId);
        account.setAccountNumber(accountNumber);
        account.setAccountType(accountType);
        account.setBranchCode(branch.getBranchCode());
        account.setBranchName(branch.getBranchName());
        account.setIfscCode(branch.getIfscCode());
        account.setModeOfOperation(request.modeOfOperation().trim().toUpperCase());
        account.setDailyTransferLimit(dailyLimit);
        account.setNomineeName(request.nomineeName().trim());
        account.setNomineeRelation(request.nomineeRelation().trim().toUpperCase());
        account.setPanNumber(request.panNumber().trim().toUpperCase());
        account.setOccupation(request.occupation().trim().toUpperCase());
        account.setDateOfBirth(request.dateOfBirth());
        account.setKycStatus("VERIFIED");
        account.setBalance(deposit);
        account.setStatus(STATUS_ACTIVE);

        BankAccount saved = accountRepository.save(account);
        recordStatusChange(
                saved.getAccountId(), null, STATUS_ACTIVE, null, "ACCOUNT_OPENED",
                "Account opened at " + branch.getBranchName() + " (" + branch.getIfscCode() + ")",
                customerId
        );

        sendAlertIfCustomerExists(
                customerId,
                "FinCore Account Opened",
                "Your " + accountType.getDisplayName() + " (" + accountNumber + ") is active at "
                        + branch.getBranchName() + " (IFSC: " + branch.getIfscCode() + ")."
        );

        return toResponse(saved);
    }

    /** Applies a customer-owned freeze (`CUSTOMER`) on an account owned by `customerId`. */
    @Override
    @Transactional
    public AccountResponse freezeAccount(Long customerId, Long accountId, FreezeAccountRequest request) {
        BankAccount account = findOwnedAccount(customerId, accountId);
        return applyFreeze(account, customerId, FREEZE_OWNER_CUSTOMER, request);
    }

    /** Applies a bank `COMPLIANCE` freeze to any account by ID; only an admin may lift it later. */
    @Override
    @Transactional
    public AccountResponse adminFreezeAccount(Long adminId, Long accountId, FreezeAccountRequest request) {
        BankAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Bank account not found"));
        return applyFreeze(account, adminId, FREEZE_OWNER_COMPLIANCE, request);
    }

    /**
     * Unfreezes a customer-frozen account after verifying and consuming a 6-digit
     * `ACCOUNT_UNFREEZE` OTP. Refuses to lift `COMPLIANCE` freezes so customers cannot override
     * regulatory or admin holds.
     */
    @Override
    @Transactional
    public AccountResponse unfreezeAccount(Long customerId, Long accountId, UnfreezeAccountRequest request) {
        BankAccount account = findOwnedAccount(customerId, accountId);
        if (!STATUS_FROZEN.equals(account.getStatus())) {
            throw new AccountOperationException("Only frozen accounts can be unfrozen");
        }
        if (FREEZE_OWNER_COMPLIANCE.equalsIgnoreCase(account.getFrozenByType())) {
            throw new AccountOperationException(
                    "This account has a bank compliance freeze and can only be unfrozen by an administrator/branch");
        }

        otpService.verifyAndConsumeOtp(
                customerId,
                OtpService.PURPOSE_ACCOUNT_UNFREEZE,
                request.otpId(),
                request.otpCode()
        );

        return liftFreeze(account, customerId, "OTP_VERIFIED_UNFREEZE",
                normalizeReason(request.reason(), "Customer verified OTP and requested unfreeze"));
    }

    /** Allows an admin to clear any freeze (both `CUSTOMER` and `COMPLIANCE`) without requiring a customer OTP. */
    @Override
    @Transactional
    public AccountResponse adminUnfreezeAccount(Long adminId, Long accountId, String reason) {
        BankAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Bank account not found"));
        if (!STATUS_FROZEN.equals(account.getStatus())) {
            throw new AccountOperationException("Only frozen accounts can be unfrozen");
        }

        return liftFreeze(account, adminId, "COMPLIANCE_CLEARED",
                normalizeReason(reason, "Compliance freeze lifted by administrator"));
    }

    /**
     * Permanently closes an owned account after checking it is not already closed, not under a
     * `COMPLIANCE` freeze, and has an exact zero balance (`compareTo(BigDecimal.ZERO) == 0`).
     * Clears any remaining customer freeze fields and records `CUSTOMER_CLOSURE` in history.
     */
    @Override
    @Transactional
    public AccountResponse closeAccount(Long customerId, Long accountId, String reason) {
        BankAccount account = findOwnedAccount(customerId, accountId);
        if (STATUS_CLOSED.equals(account.getStatus())) {
            throw new AccountOperationException("Account is already closed");
        }
        if (FREEZE_OWNER_COMPLIANCE.equalsIgnoreCase(account.getFrozenByType())) {
            throw new AccountOperationException("Cannot close an account under a compliance freeze");
        }
        if (account.getBalance().compareTo(BigDecimal.ZERO) != 0) {
            throw new AccountOperationException(
                    "Account balance must be 0.00 before closing (current balance: "
                            + scaleMoney(account.getBalance()) + " " + account.getCurrency() + ")");
        }

        String oldStatus = account.getStatus();
        account.setStatus(STATUS_CLOSED);
        account.setFreezeType(null);
        account.setFreezeReasonCode(null);
        account.setFrozenByType(null);
        account.setFrozenBy(null);
        account.setFrozenAt(null);
        account.setClosedAt(LocalDateTime.now());

        BankAccount saved = accountRepository.save(account);
        recordStatusChange(
                saved.getAccountId(), oldStatus, STATUS_CLOSED, null, "CUSTOMER_CLOSURE",
                normalizeReason(reason, "Customer requested closure"),
                customerId
        );
        return toResponse(saved);
    }

    /** Verifies account ownership (IDOR check) and returns status history newest-first. */
    @Override
    @Transactional(readOnly = true)
    public List<AccountStatusHistoryResponse> getAccountHistory(Long customerId, Long accountId) {
        BankAccount account = findOwnedAccount(customerId, accountId);
        return statusHistoryRepository.findByAccountIdOrderByChangedAtDesc(account.getAccountId())
                .stream()
                .map(h -> new AccountStatusHistoryResponse(
                        h.getHistoryId(),
                        h.getOldStatus(),
                        h.getNewStatus(),
                        h.getFreezeType(),
                        h.getReasonCode(),
                        h.getReason(),
                        h.getChangedBy(),
                        h.getChangedAt()
                ))
                .toList();
    }

    // Shared freeze transition helper: records freeze type (DEBIT_FREEZE/TOTAL_FREEZE), owner (CUSTOMER/COMPLIANCE),
    // audit history row, and security alert. Rejects closed or already-frozen accounts.
    private AccountResponse applyFreeze(
            BankAccount account,
            Long actorId,
            String ownerType,
            FreezeAccountRequest request) {

        if (STATUS_CLOSED.equals(account.getStatus())) {
            throw new AccountOperationException("Closed accounts cannot be frozen");
        }
        if (STATUS_FROZEN.equals(account.getStatus())) {
            throw new AccountOperationException("Account is already frozen");
        }

        String oldStatus = account.getStatus();
        String freezeType = request.freezeType().trim().toUpperCase();
        String reasonCode = request.reasonCode().trim().toUpperCase();
        String reasonText = normalizeReason(request.reason(), ownerType + " freeze (" + reasonCode + ")");

        account.setStatus(STATUS_FROZEN);
        account.setFreezeType(freezeType);
        account.setFreezeReasonCode(reasonCode);
        account.setFrozenByType(ownerType);
        account.setFrozenBy(actorId);
        account.setFrozenAt(LocalDateTime.now());

        BankAccount saved = accountRepository.save(account);
        recordStatusChange(
                saved.getAccountId(), oldStatus, STATUS_FROZEN, freezeType, reasonCode, reasonText, actorId);

        sendAlertIfCustomerExists(
                saved.getCustomerId(),
                "FinCore Account Frozen Alert",
                "Account " + saved.getAccountNumber() + " has been placed under " + freezeType
                        + " (" + reasonCode + ") by " + ownerType + "."
        );

        return toResponse(saved);
    }

    // Shared unfreeze transition helper: restores ACTIVE status, clears freeze metadata,
    // preserves the previous freeze type in the audit row, and notifies the account owner.
    private AccountResponse liftFreeze(
            BankAccount account,
            Long actorId,
            String reasonCode,
            String reasonText) {

        String previousFreezeType = account.getFreezeType();
        account.setStatus(STATUS_ACTIVE);
        account.setFreezeType(null);
        account.setFreezeReasonCode(null);
        account.setFrozenByType(null);
        account.setFrozenBy(null);
        account.setFrozenAt(null);

        BankAccount saved = accountRepository.save(account);
        recordStatusChange(
                saved.getAccountId(), STATUS_FROZEN, STATUS_ACTIVE, previousFreezeType, reasonCode, reasonText, actorId);

        sendAlertIfCustomerExists(
                saved.getCustomerId(),
                "FinCore Account Unfrozen",
                "Account " + saved.getAccountNumber() + " is now ACTIVE again."
        );

        return toResponse(saved);
    }

    // IDOR defense: filters by BOTH accountId and authenticated customerId so callers cannot access
    // another user's account, and returns a generic 404 message to avoid leaking account existence.
    private BankAccount findOwnedAccount(Long customerId, Long accountId) {
        return accountRepository.findByAccountIdAndCustomerId(accountId, customerId)
                .orElseThrow(() -> new AccountNotFoundException("Bank account not found"));
    }

    // Appends an immutable audit entry to ACCOUNT_STATUS_HISTORY for every lifecycle state change.
    private void recordStatusChange(
            Long accountId,
            String oldStatus,
            String newStatus,
            String freezeType,
            String reasonCode,
            String reason,
            Long changedBy) {
        statusHistoryRepository.save(new AccountStatusHistory(
                accountId, oldStatus, newStatus, freezeType, reasonCode, reason, changedBy));
    }

    // Looks up the owner's email and dispatches an account/security alert via OtpService if the customer record exists.
    private void sendAlertIfCustomerExists(Long customerId, String subject, String body) {
        customerRepository.findById(customerId).ifPresent(c ->
                otpService.recordSecurityAlert(customerId, c.getEmail(), subject, body)
        );
    }

    // Uses a default descriptive reason whenever the optional request reason is missing or blank.
    private String normalizeReason(String reason, String fallback) {
        return (reason == null || reason.isBlank()) ? fallback : reason.trim();
    }

    // Formats internal NUMBER(19, 4) amounts to 2 currency decimals for API responses using HALF_UP rounding.
    private BigDecimal scaleMoney(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    // Masks the first 6 characters of a 10-character PAN so API responses never expose the full identifier.
    private String maskPan(String pan) {
        if (pan == null || pan.length() != 10) {
            return null;
        }
        return "XXXXXX" + pan.substring(6);
    }

    // Maps the JPA entity to the immutable AccountResponse DTO with rounded money values and masked PAN.
    private AccountResponse toResponse(BankAccount account) {
        AccountType type = account.getAccountType();
        return new AccountResponse(
                account.getAccountId(),
                account.getAccountNumber(),
                type.getTypeCode(),
                type.getDisplayName(),
                account.getBranchCode(),
                account.getBranchName(),
                account.getIfscCode(),
                account.getCurrency(),
                scaleMoney(account.getBalance()),
                scaleMoney(type.getMinimumBalance()),
                type.getInterestRate(),
                scaleMoney(account.getDailyTransferLimit()),
                account.getModeOfOperation(),
                account.getNomineeName(),
                account.getNomineeRelation(),
                maskPan(account.getPanNumber()),
                account.getOccupation(),
                account.getKycStatus(),
                account.getStatus(),
                account.getFreezeType(),
                account.getFreezeReasonCode(),
                account.getFrozenByType(),
                account.getFrozenAt(),
                account.getCreatedAt(),
                account.getUpdatedAt(),
                account.getClosedAt()
        );
    }
}
