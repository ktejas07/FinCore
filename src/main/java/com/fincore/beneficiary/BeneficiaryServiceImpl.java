package com.fincore.beneficiary;

import com.fincore.account.BankAccount;
import com.fincore.account.BankAccountRepository;
import com.fincore.otp.OtpSendResponse;
import com.fincore.otp.OtpService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Default implementation of {@link BeneficiaryService} containing all payee
 * lifecycle, security, and transfer-limit rules.
 *
 * <p><b>Previous Flow:</b> Invoked by {@link BeneficiaryController} after JWT
 * authentication, {@code CUSTOMER} role check, and DTO validation.
 *
 * <p><b>Current Responsibility:</b> Enforces FinCore's beneficiary safeguards:
 * <ul>
 *   <li>Double-entry account number confirmation to prevent misdirected transfers.</li>
 *   <li>{@code INTERNAL} vs {@code EXTERNAL} verification (checks target FinCore
 *       account exists, is open, and is not self-owned; validates 11-char IFSC format
 *       and bank name for external payees).</li>
 *   <li>Duplicate prevention among non-deleted payees (paired with Oracle's
 *       function-based unique index {@code UK_BENEF_CUST_ACCT_ACTIVE}).</li>
 *   <li>OTP verification before activation and a 24-hour cooling-off cap
 *       (50,000 INR max or lower user limit) to reduce fraud impact.</li>
 *   <li>Soft deletion ({@code STATUS = DELETED}) and append-only audit logging
 *       inside {@code @Transactional} boundaries.</li>
 * </ul>
 *
 * <p><b>Next Flow:</b> Calls {@code BankAccountRepository}, {@code OtpService},
 * {@link BeneficiaryRepository}, and {@link BeneficiaryAuditLogRepository}; throws
 * domain exceptions handled by {@code GlobalExceptionHandler}; returns
 * {@link BeneficiaryResponse} / {@link BeneficiaryAuditResponse}.
 */
@Service
public class BeneficiaryServiceImpl implements BeneficiaryService {

    private static final String TYPE_INTERNAL = "INTERNAL";
    private static final String STATUS_PENDING_OTP = "PENDING_OTP";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_INACTIVE = "INACTIVE";
    private static final String STATUS_DELETED = "DELETED";

    private static final BigDecimal DEFAULT_DAILY_LIMIT = new BigDecimal("100000.0000");
    private static final BigDecimal DEFAULT_COOLING_LIMIT = new BigDecimal("50000.0000");
    private static final int COOLING_OFF_HOURS = 24;
    // Standard Indian IFSC format: 4 bank letters + literal '0' + 6 branch alphanumeric chars
    private static final Pattern IFSC_PATTERN = Pattern.compile("^[A-Z]{4}0[A-Z0-9]{6}$");

    private final BeneficiaryRepository beneficiaryRepository;
    private final BeneficiaryAuditLogRepository auditLogRepository;
    private final BankAccountRepository bankAccountRepository;
    private final OtpService otpService;

    public BeneficiaryServiceImpl(
            BeneficiaryRepository beneficiaryRepository,
            BeneficiaryAuditLogRepository auditLogRepository,
            BankAccountRepository bankAccountRepository,
            OtpService otpService) {
        this.beneficiaryRepository = beneficiaryRepository;
        this.auditLogRepository = auditLogRepository;
        this.bankAccountRepository = bankAccountRepository;
        this.otpService = otpService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BeneficiaryResponse> getCustomerBeneficiaries(Long customerId) {
        return beneficiaryRepository
                .findByCustomerIdAndStatusNotOrderByCreatedAtDesc(customerId, STATUS_DELETED)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BeneficiaryResponse getBeneficiary(Long customerId, Long beneficiaryId) {
        return toResponse(findOwned(customerId, beneficiaryId));
    }

    /**
     * Validates and saves a new payee in {@code PENDING_OTP} status, then triggers
     * an OTP so the payee cannot receive funds until confirmed by the customer.
     */
    @Override
    @Transactional
    public BeneficiaryResponse addBeneficiary(Long customerId, AddBeneficiaryRequest request) {
        String acctNo = request.accountNumber().trim();
        String confirmAcctNo = request.confirmAccountNumber().trim();
        // Double-entry check catches single-digit typos before creating a payee record
        if (!acctNo.equals(confirmAcctNo)) {
            throw new BeneficiaryOperationException("Account number and confirm account number do not match");
        }

        String type = request.beneficiaryType().trim().toUpperCase();
        String ifsc;
        String bankName;

        if (TYPE_INTERNAL.equals(type)) {
            // INTERNAL payee: verify target FinCore account exists, is not closed, and belongs to someone else
            BankAccount target = bankAccountRepository.findByAccountNumber(acctNo)
                    .orElseThrow(() -> new BeneficiaryOperationException(
                            "FinCore account not found for account number: " + maskAccount(acctNo)));
            if ("CLOSED".equals(target.getStatus())) {
                throw new BeneficiaryOperationException("Target FinCore account is closed");
            }
            if (target.getCustomerId().equals(customerId)) {
                throw new BeneficiaryOperationException(
                        "Cannot add your own account as a beneficiary. Use own-account transfer instead.");
            }
            // Derive IFSC and bank name from the authoritative account record
            ifsc = target.getIfscCode();
            bankName = "FinCore Bank";
        } else {
            // EXTERNAL payee: cannot query other banks, so strictly validate IFSC format and require bank name
            if (request.ifscCode() == null || request.ifscCode().isBlank()) {
                throw new BeneficiaryOperationException("IFSC code is required for external beneficiaries");
            }
            ifsc = request.ifscCode().trim().toUpperCase();
            if (!IFSC_PATTERN.matcher(ifsc).matches()) {
                throw new BeneficiaryOperationException("Enter a valid 11-character IFSC code (e.g. HDFC0001234)");
            }
            if (request.bankName() == null || request.bankName().isBlank()) {
                throw new BeneficiaryOperationException("Bank name is required for external beneficiaries");
            }
            bankName = request.bankName().trim();
        }

        // Reject duplicates among non-deleted payees (soft-deleted payees may be re-added)
        if (beneficiaryRepository.existsByCustomerIdAndAccountNumberAndIfscCodeAndStatusNot(
                customerId, acctNo, ifsc, STATUS_DELETED)) {
            throw new DuplicateBeneficiaryException("This beneficiary already exists in your payee list");
        }

        BigDecimal dailyLimit = request.dailyTransferLimit() != null
                ? request.dailyTransferLimit().setScale(4, RoundingMode.HALF_UP)
                : DEFAULT_DAILY_LIMIT;
        // Cooling-off limit can never exceed the chosen daily limit (satisfies CHK_BENEF_LIMITS)
        BigDecimal coolingLimit = dailyLimit.min(DEFAULT_COOLING_LIMIT);

        OtpSendResponse otp = otpService.sendBeneficiaryOtp(customerId);

        Beneficiary b = new Beneficiary();
        b.setCustomerId(customerId);
        b.setBeneficiaryType(type);
        b.setBeneficiaryName(request.beneficiaryName().trim());
        b.setNickname(blankToNull(request.nickname()));
        b.setAccountNumber(acctNo);
        b.setIfscCode(ifsc);
        b.setBankName(bankName);
        b.setDailyTransferLimit(dailyLimit);
        b.setCoolingLimit(coolingLimit);
        b.setStatus(STATUS_PENDING_OTP);
        b.setVerified(false);
        b.setOtpId(otp.otpId());

        Beneficiary saved = beneficiaryRepository.save(b);
        recordAudit(saved.getBeneficiaryId(), customerId, "CREATED", null, STATUS_PENDING_OTP,
                "Added " + type + " beneficiary (" + bankName + ")");

        return toResponse(saved);
    }

    /**
     * Verifies and consumes the OTP, marks the payee {@code ACTIVE}, and starts
     * the 24-hour cooling-off period during which transfers stay capped at {@code coolingLimit}.
     */
    @Override
    @Transactional
    public BeneficiaryResponse confirmBeneficiary(
            Long customerId,
            Long beneficiaryId,
            ConfirmBeneficiaryRequest request) {

        Beneficiary b = findOwned(customerId, beneficiaryId);
        if (!STATUS_PENDING_OTP.equals(b.getStatus())) {
            throw new BeneficiaryOperationException("Only pending beneficiaries require OTP confirmation");
        }

        otpService.verifyAndConsumeOtp(
                customerId,
                OtpService.PURPOSE_BENEFICIARY_ADD,
                request.otpId(),
                request.otpCode()
        );

        LocalDateTime now = LocalDateTime.now();
        b.setStatus(STATUS_ACTIVE);
        b.setVerified(true);
        b.setOtpId(request.otpId());
        b.setActivatedAt(now);
        b.setCoolingOffEndsAt(now.plusHours(COOLING_OFF_HOURS));

        Beneficiary saved = beneficiaryRepository.save(b);
        recordAudit(saved.getBeneficiaryId(), customerId, "OTP_CONFIRMED", STATUS_PENDING_OTP, STATUS_ACTIVE,
                "Verified via OTP; 24h cooling-off limit " + scaleMoney(saved.getCoolingLimit()) + " INR");

        return toResponse(saved);
    }

    /**
     * Updates mutable payee settings (nickname and daily limit) without touching
     * account/IFSC details. Lowers {@code coolingLimit} if needed so DB check constraints hold.
     */
    @Override
    @Transactional
    public BeneficiaryResponse updateBeneficiary(
            Long customerId,
            Long beneficiaryId,
            UpdateBeneficiaryRequest request) {

        Beneficiary b = findOwned(customerId, beneficiaryId);
        BigDecimal newLimit = request.dailyTransferLimit().setScale(4, RoundingMode.HALF_UP);
        b.setNickname(blankToNull(request.nickname()));
        b.setDailyTransferLimit(newLimit);
        // Keep coolingLimit <= dailyTransferLimit to satisfy Oracle's CHK_BENEF_LIMITS constraint
        if (b.getCoolingLimit().compareTo(newLimit) > 0) {
            b.setCoolingLimit(newLimit);
        }

        Beneficiary saved = beneficiaryRepository.save(b);
        recordAudit(saved.getBeneficiaryId(), customerId, "UPDATED", saved.getStatus(), saved.getStatus(),
                "Updated nickname/limit to " + scaleMoney(newLimit) + " INR");

        return toResponse(saved);
    }

    // Re-activates an inactive payee, blocking activation if OTP was never completed
    @Override
    @Transactional
    public BeneficiaryResponse activateBeneficiary(Long customerId, Long beneficiaryId) {
        Beneficiary b = findOwned(customerId, beneficiaryId);
        if (!b.isVerified()) {
            throw new BeneficiaryOperationException("Beneficiary must be OTP-verified before activation");
        }
        if (STATUS_ACTIVE.equals(b.getStatus())) {
            throw new BeneficiaryOperationException("Beneficiary is already active");
        }

        String oldStatus = b.getStatus();
        b.setStatus(STATUS_ACTIVE);
        Beneficiary saved = beneficiaryRepository.save(b);
        recordAudit(saved.getBeneficiaryId(), customerId, "ACTIVATED", oldStatus, STATUS_ACTIVE,
                "Re-activated by customer");
        return toResponse(saved);
    }

    // Temporarily pauses an active payee without deleting it or its history
    @Override
    @Transactional
    public BeneficiaryResponse deactivateBeneficiary(Long customerId, Long beneficiaryId) {
        Beneficiary b = findOwned(customerId, beneficiaryId);
        if (!STATUS_ACTIVE.equals(b.getStatus())) {
            throw new BeneficiaryOperationException("Only active beneficiaries can be deactivated");
        }

        b.setStatus(STATUS_INACTIVE);
        Beneficiary saved = beneficiaryRepository.save(b);
        recordAudit(saved.getBeneficiaryId(), customerId, "DEACTIVATED", STATUS_ACTIVE, STATUS_INACTIVE,
                "Deactivated by customer");
        return toResponse(saved);
    }

    // Soft-deletes by marking DELETED so audit rows stay intact and re-adding is allowed later
    @Override
    @Transactional
    public void deleteBeneficiary(Long customerId, Long beneficiaryId) {
        Beneficiary b = findOwned(customerId, beneficiaryId);
        String oldStatus = b.getStatus();
        b.setStatus(STATUS_DELETED);
        b.setDeletedAt(LocalDateTime.now());
        beneficiaryRepository.save(b);
        recordAudit(b.getBeneficiaryId(), customerId, "DELETED", oldStatus, STATUS_DELETED,
                "Soft-deleted by customer");
    }

    // Uses findById (not findOwned) so customers can still inspect audit logs after soft deletion
    @Override
    @Transactional(readOnly = true)
    public List<BeneficiaryAuditResponse> getBeneficiaryHistory(Long customerId, Long beneficiaryId) {
        Beneficiary b = beneficiaryRepository.findById(beneficiaryId)
                .filter(item -> item.getCustomerId().equals(customerId))
                .orElseThrow(() -> new BeneficiaryNotFoundException("Beneficiary not found"));

        return auditLogRepository.findByBeneficiaryIdOrderByPerformedAtDesc(b.getBeneficiaryId())
                .stream()
                .map(a -> new BeneficiaryAuditResponse(
                        a.getAuditId(),
                        a.getAction(),
                        a.getOldStatus(),
                        a.getNewStatus(),
                        a.getDetails(),
                        a.getPerformedAt()
                ))
                .toList();
    }

    private Beneficiary findOwned(Long customerId, Long beneficiaryId) {
        return beneficiaryRepository
                .findByBeneficiaryIdAndCustomerIdAndStatusNot(beneficiaryId, customerId, STATUS_DELETED)
                .orElseThrow(() -> new BeneficiaryNotFoundException("Beneficiary not found"));
    }

    private void recordAudit(
            Long beneficiaryId,
            Long customerId,
            String action,
            String oldStatus,
            String newStatus,
            String details) {
        auditLogRepository.save(new BeneficiaryAuditLog(
                beneficiaryId, customerId, action, oldStatus, newStatus, details));
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }

    private BigDecimal scaleMoney(BigDecimal val) {
        return val.setScale(2, RoundingMode.HALF_UP);
    }

    // Masks all but the last 4 digits (minimum 4 X's) before returning account numbers in responses/errors
    private String maskAccount(String acct) {
        if (acct == null || acct.length() <= 4) {
            return "XXXX";
        }
        return "X".repeat(Math.max(4, acct.length() - 4)) + acct.substring(acct.length() - 4);
    }

    // Maps entity to API DTO and computes whether the 24-hour cooling-off cap currently applies
    private BeneficiaryResponse toResponse(Beneficiary b) {
        boolean inCoolingOff = b.getCoolingOffEndsAt() != null
                && LocalDateTime.now().isBefore(b.getCoolingOffEndsAt());
        BigDecimal effectiveLimit = inCoolingOff
                ? b.getCoolingLimit().min(b.getDailyTransferLimit())
                : b.getDailyTransferLimit();

        return new BeneficiaryResponse(
                b.getBeneficiaryId(),
                b.getBeneficiaryType(),
                b.getBeneficiaryName(),
                b.getNickname(),
                maskAccount(b.getAccountNumber()),
                b.getIfscCode(),
                b.getBankName(),
                scaleMoney(b.getDailyTransferLimit()),
                scaleMoney(b.getCoolingLimit()),
                scaleMoney(effectiveLimit),
                inCoolingOff,
                b.getCoolingOffEndsAt(),
                b.getStatus(),
                b.isVerified(),
                STATUS_PENDING_OTP.equals(b.getStatus()) ? b.getOtpId() : null,
                b.getActivatedAt(),
                b.getCreatedAt(),
                b.getUpdatedAt()
        );
    }
}
