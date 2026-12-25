package com.fincore.customer;

import com.fincore.auth.CustomerRole;
import com.fincore.auth.CustomerRoleRepository;
import com.fincore.customer.CustomerDtos.*;
import com.fincore.otp.OtpSendResponse;
import com.fincore.otp.OtpService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Core service managing customer onboarding, KYC profile updates, and OTP-verified
 * email/mobile changes.
 *
 * <p><b>Previous Flow:</b> Called by {@link CustomerController} for
 * {@code POST /api/customers/register} and {@code /api/customers/profile/**}.
 *
 * <p><b>Current Responsibility:</b> Coordinates transactional security and KYC rules:
 * <ul>
 *   <li>Normalizes email (lowercase), PAN (uppercase), and hashes Aadhaar with
 *       SHA-256 while retaining only the last 4 digits for display.</li>
 *   <li>Enforces uniqueness across email, mobile, PAN, and Aadhaar hash (currently
 *       throwing {@link DuplicateMobileException} for mobile, PAN, and Aadhaar
 *       conflicts so they return HTTP 409).</li>
 *   <li>Hashes passwords via Spring's {@code PasswordEncoder}, creates accounts in
 *       {@code PENDING_VERIFICATION}, assigns the RBAC {@code CUSTOMER} role, and
 *       sends a registration verification OTP.</li>
 *   <li>Requires two-step OTP verification before changing email or mobile, and
 *       emits security alerts via {@code OtpService#recordSecurityAlert} on changes.</li>
 * </ul>
 *
 * <p><b>Next Flow:</b> Persists via {@link CustomerRepository} and
 * {@code CustomerRoleRepository}; sends/verifies OTPs and alerts via
 * {@code OtpService}; throws domain exceptions handled by {@code GlobalExceptionHandler}.
 */
@Service
public class CustomerService {

    private static final String DEFAULT_ROLE = "CUSTOMER";

    private final CustomerRepository customerRepository;
    private final CustomerRoleRepository customerRoleRepository;
    private final PasswordEncoder passwordEncoder;
    private final OtpService otpService;

    public CustomerService(
            CustomerRepository customerRepository,
            CustomerRoleRepository customerRoleRepository,
            PasswordEncoder passwordEncoder,
            OtpService otpService) {
        this.customerRepository = customerRepository;
        this.customerRoleRepository = customerRoleRepository;
        this.passwordEncoder = passwordEncoder;
        this.otpService = otpService;
    }

    /**
     * Onboards a new customer in {@code PENDING_VERIFICATION} state, assigns the
     * default {@code CUSTOMER} RBAC role, and dispatches the email verification OTP.
     */
    @Transactional
    public CustomerResponse registerCustomer(CustomerRegistrationRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String mobile = request.mobileNumber().trim();
        String pan = request.panNumber().trim().toUpperCase(Locale.ROOT);
        String aadhaar = request.aadhaarNumber().trim();
        // Hash Aadhaar once so uniqueness can be checked without storing the raw 12-digit number
        String aadhaarHash = hashAadhaar(aadhaar);

        if (customerRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateEmailException("An account with this email already exists");
        }
        if (customerRepository.existsByMobileNumber(mobile)) {
            throw new DuplicateMobileException("An account with this mobile number already exists");
        }
        // Note: reuses DuplicateMobileException (HTTP 409) for PAN and Aadhaar uniqueness conflicts
        if (customerRepository.existsByPanNumber(pan)) {
            throw new DuplicateMobileException("An account with this PAN number already exists");
        }
        if (customerRepository.existsByAadhaarHash(aadhaarHash)) {
            throw new DuplicateMobileException("An account with this Aadhaar number already exists");
        }

        Customer customer = new Customer();
        customer.setFullName(request.fullName().trim());
        customer.setEmail(email);
        customer.setPasswordHash(passwordEncoder.encode(request.password()));
        customer.setMobileNumber(mobile);
        customer.setPanNumber(pan);
        customer.setAadhaarHash(aadhaarHash);
        customer.setAadhaarLast4(aadhaar.substring(8));
        customer.setAccountStatus("PENDING_VERIFICATION");
        customer.setEmailVerified(false);
        customer.setMobileVerified(false);

        Customer savedCustomer = customerRepository.save(customer);

        // Assign default RBAC role so @PreAuthorize("hasRole('CUSTOMER')") works after email verification
        customerRoleRepository.save(new CustomerRole(savedCustomer.getCustomerId(), DEFAULT_ROLE));

        OtpSendResponse otp = otpService.sendRegistrationVerificationOtp(savedCustomer.getCustomerId());

        return new CustomerResponse(
                savedCustomer.getCustomerId(),
                savedCustomer.getFullName(),
                savedCustomer.getEmail(),
                savedCustomer.getMobileNumber(),
                savedCustomer.getAccountStatus(),
                false,
                otp.otpId(),
                otp.maskedDestination(),
                "Registration successful. Please verify the OTP sent to " + otp.maskedDestination(),
                savedCustomer.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public CustomerProfileResponse getProfile(Long customerId) {
        return toProfileResponse(findCustomer(customerId));
    }

    /**
     * Updates full name and optionally PAN/Aadhaar if supplied. Re-checks uniqueness
     * only when a KYC value actually changes, then records a security alert.
     */
    @Transactional
    public CustomerProfileResponse updateProfile(Long customerId, UpdateProfileRequest request) {
        Customer customer = findCustomer(customerId);
        customer.setFullName(request.fullName().trim());

        if (request.panNumber() != null && !request.panNumber().isBlank()) {
            String pan = request.panNumber().trim().toUpperCase(Locale.ROOT);
            if (!pan.equals(customer.getPanNumber())) {
                if (customerRepository.existsByPanNumber(pan)) {
                    throw new DuplicateMobileException("This PAN number is already linked to another customer");
                }
                customer.setPanNumber(pan);
            }
        }

        if (request.aadhaarNumber() != null && !request.aadhaarNumber().isBlank()) {
            String aadhaar = request.aadhaarNumber().trim();
            String aadhaarHash = hashAadhaar(aadhaar);
            if (!aadhaarHash.equals(customer.getAadhaarHash())) {
                if (customerRepository.existsByAadhaarHash(aadhaarHash)) {
                    throw new DuplicateMobileException("This Aadhaar number is already linked to another customer");
                }
                customer.setAadhaarHash(aadhaarHash);
                customer.setAadhaarLast4(aadhaar.substring(8));
            }
        }

        Customer saved = customerRepository.save(customer);
        otpService.recordSecurityAlert(
                customerId,
                saved.getEmail(),
                "FinCore Profile Updated",
                "Your FinCore profile/KYC details were updated successfully."
        );
        return toProfileResponse(saved);
    }

    // Step 1 of email update: verifies uniqueness before sending an OTP to the new email
    @Transactional
    public OtpSendResponse requestEmailChange(Long customerId, String rawNewEmail) {
        Customer customer = findCustomer(customerId);
        String newEmail = rawNewEmail.trim().toLowerCase(Locale.ROOT);
        if (newEmail.equalsIgnoreCase(customer.getEmail())) {
            throw new IllegalArgumentException("New email must be different from current email");
        }
        if (customerRepository.existsByEmailIgnoreCase(newEmail)) {
            throw new DuplicateEmailException("An account with this email already exists");
        }
        return otpService.sendEmailChangeOtp(customerId, newEmail);
    }

    // Step 2 of email update: consumes the OTP, re-checks uniqueness against races, and alerts the OLD email
    @Transactional
    public CustomerProfileResponse confirmEmailChange(Long customerId, ConfirmEmailChangeDto req) {
        Customer customer = findCustomer(customerId);
        String newEmail = otpService.verifyAndConsumeOtpReturnDestination(
                customerId, OtpService.PURPOSE_PROFILE_EMAIL_CHANGE, req.otpId(), req.otpCode());

        if (customerRepository.existsByEmailIgnoreCase(newEmail)) {
            throw new DuplicateEmailException("An account with this email already exists");
        }

        String oldEmail = customer.getEmail();
        customer.setEmail(newEmail);
        customer.setEmailVerified(true);
        Customer saved = customerRepository.save(customer);

        otpService.recordSecurityAlert(
                customerId, oldEmail, "FinCore Email Address Changed",
                "Your FinCore registered email was updated to " + OtpService.maskEmail(newEmail) + "."
        );
        return toProfileResponse(saved);
    }

    // Step 1 of mobile update: verifies uniqueness before sending an OTP to the new number
    @Transactional
    public OtpSendResponse requestMobileChange(Long customerId, String rawNewMobile) {
        Customer customer = findCustomer(customerId);
        String newMobile = rawNewMobile.trim();
        if (newMobile.equals(customer.getMobileNumber())) {
            throw new IllegalArgumentException("New mobile number must be different from current number");
        }
        if (customerRepository.existsByMobileNumber(newMobile)) {
            throw new DuplicateMobileException("An account with this mobile number already exists");
        }
        return otpService.sendMobileChangeOtp(customerId, newMobile);
    }

    // Step 2 of mobile update: consumes the OTP, re-checks uniqueness against races, and sends a security alert
    @Transactional
    public CustomerProfileResponse confirmMobileChange(Long customerId, ConfirmMobileChangeDto req) {
        Customer customer = findCustomer(customerId);
        String newMobile = otpService.verifyAndConsumeOtpReturnDestination(
                customerId, OtpService.PURPOSE_PROFILE_MOBILE_CHANGE, req.otpId(), req.otpCode());

        if (customerRepository.existsByMobileNumber(newMobile)) {
            throw new DuplicateMobileException("An account with this mobile number already exists");
        }

        customer.setMobileNumber(newMobile);
        customer.setMobileVerified(true);
        Customer saved = customerRepository.save(customer);

        otpService.recordSecurityAlert(
                customerId, saved.getEmail(), "FinCore Mobile Number Changed",
                "Your FinCore registered mobile number was updated to " + OtpService.maskPhone(newMobile) + "."
        );
        return toProfileResponse(saved);
    }

    private Customer findCustomer(Long customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found"));
    }

    private CustomerProfileResponse toProfileResponse(Customer c) {
        return new CustomerProfileResponse(
                c.getCustomerId(),
                c.getFullName(),
                c.getEmail(),
                c.isEmailVerified(),
                c.getMobileNumber(),
                c.isMobileVerified(),
                maskPan(c.getPanNumber()),
                c.getAadhaarLast4() != null ? "XXXX-XXXX-" + c.getAadhaarLast4() : null,
                c.getAccountStatus(),
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }

    // Masks the first 6 characters of a 10-char PAN (e.g. XXXXXX234F) for safe API display
    private String maskPan(String pan) {
        if (pan == null || pan.length() != 10) return null;
        return "XXXXXX" + pan.substring(6);
    }

    // Produces a deterministic lowercase SHA-256 hex digest of the trimmed Aadhaar number
    public static String hashAadhaar(String aadhaar) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(aadhaar.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
