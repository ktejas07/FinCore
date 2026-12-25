package com.fincore.customer;

import com.fincore.customer.CustomerDtos.*;
import com.fincore.otp.OtpSendResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for customer registration and authenticated profile/KYC management.
 *
 * <p><b>Previous Flow:</b> Called over HTTP by:
 * <ul>
 *   <li>{@code authApi.js#registerCustomer} (from {@code RegisterPage.jsx}) for
 *       public {@code POST /api/customers/register} (permitted in {@code SecurityConfig}).</li>
 *   <li>{@code profileApi.js} (from {@code ProfilePage.jsx}) for authenticated
 *       {@code /api/customers/profile/**} endpoints.</li>
 * </ul>
 *
 * <p><b>Current Responsibility:</b> Routes requests, applies {@code @Valid} DTO
 * checks, enforces {@code @PreAuthorize("hasRole('CUSTOMER')")} on every profile
 * endpoint, and extracts the acting customer ID directly from the signed JWT
 * {@code sub} claim so users can only read or update their own profile.
 *
 * <p><b>Next Flow:</b> Delegates to {@link CustomerService}. Domain and validation
 * exceptions are formatted into JSON error payloads by {@code GlobalExceptionHandler}.
 */
@RestController
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    // Public onboarding endpoint (no JWT required); returns HTTP 201 with OTP reference ID
    @PostMapping("/register")
    public ResponseEntity<CustomerResponse> registerCustomer(
            @Valid @RequestBody CustomerRegistrationRequest request) {
        CustomerResponse response = customerService.registerCustomer(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/profile")
    public CustomerProfileResponse getProfile(@AuthenticationPrincipal Jwt jwt) {
        return customerService.getProfile(Long.valueOf(jwt.getSubject()));
    }

    @PreAuthorize("hasRole('CUSTOMER')")
    @PutMapping("/profile")
    public CustomerProfileResponse updateProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateProfileRequest request) {
        return customerService.updateProfile(Long.valueOf(jwt.getSubject()), request);
    }

    // Step 1 of email change: sends an OTP to the requested new email address
    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping("/profile/email/send-otp")
    public OtpSendResponse sendEmailChangeOtp(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody RequestEmailChangeDto request) {
        return customerService.requestEmailChange(Long.valueOf(jwt.getSubject()), request.newEmail());
    }

    // Step 2 of email change: verifies OTP and commits the new verified email
    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping("/profile/email/verify")
    public CustomerProfileResponse confirmEmailChange(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ConfirmEmailChangeDto request) {
        return customerService.confirmEmailChange(Long.valueOf(jwt.getSubject()), request);
    }

    // Step 1 of mobile change: sends an OTP to the requested new mobile number
    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping("/profile/mobile/send-otp")
    public OtpSendResponse sendMobileChangeOtp(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody RequestMobileChangeDto request) {
        return customerService.requestMobileChange(Long.valueOf(jwt.getSubject()), request.newMobileNumber());
    }

    // Step 2 of mobile change: verifies OTP and commits the new verified mobile number
    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping("/profile/mobile/verify")
    public CustomerProfileResponse confirmMobileChange(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ConfirmMobileChangeDto request) {
        return customerService.confirmMobileChange(Long.valueOf(jwt.getSubject()), request);
    }
}
