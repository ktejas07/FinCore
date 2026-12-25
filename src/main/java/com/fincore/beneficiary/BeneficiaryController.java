package com.fincore.beneficiary;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller exposing customer beneficiary (payee) management endpoints.
 *
 * <p><b>Previous Flow:</b> Called over HTTP by the React frontend's
 * {@code beneficiaryApi.js} (used in {@code BeneficiariesPage.jsx}) for routes
 * under {@code /api/beneficiaries}.
 *
 * <p><b>Current Responsibility:</b> Maps HTTP verbs/paths to service operations,
 * triggers {@code @Valid} request-body validation, enforces RBAC via class-level
 * {@code @PreAuthorize("hasRole('CUSTOMER')")}, and derives the acting customer
 * exclusively from the verified JWT {@code sub} claim (never trusting a client-supplied
 * customerId) to prevent IDOR/account takeover across customers.
 *
 * <p><b>Next Flow:</b> Delegates all business logic to {@link BeneficiaryService}
 * ({@link BeneficiaryServiceImpl}). Exceptions are translated into structured JSON
 * errors by {@code GlobalExceptionHandler}.
 */
@RestController
@RequestMapping("/api/beneficiaries")
@PreAuthorize("hasRole('CUSTOMER')")
public class BeneficiaryController {

    private final BeneficiaryService beneficiaryService;

    public BeneficiaryController(BeneficiaryService beneficiaryService) {
        this.beneficiaryService = beneficiaryService;
    }

    @GetMapping
    public List<BeneficiaryResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return beneficiaryService.getCustomerBeneficiaries(extractCustomerId(jwt));
    }

    @GetMapping("/{beneficiaryId}")
    public BeneficiaryResponse get(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long beneficiaryId) {
        return beneficiaryService.getBeneficiary(extractCustomerId(jwt), beneficiaryId);
    }

    // Creates a beneficiary in PENDING_OTP state and sends an OTP (HTTP 201 Created)
    @PostMapping
    public ResponseEntity<BeneficiaryResponse> add(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AddBeneficiaryRequest request) {
        BeneficiaryResponse created = beneficiaryService.addBeneficiary(extractCustomerId(jwt), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    // Verifies the OTP and activates the beneficiary with a 24-hour cooling-off limit
    @PostMapping("/{beneficiaryId}/confirm")
    public BeneficiaryResponse confirm(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long beneficiaryId,
            @Valid @RequestBody ConfirmBeneficiaryRequest request) {
        return beneficiaryService.confirmBeneficiary(extractCustomerId(jwt), beneficiaryId, request);
    }

    @PutMapping("/{beneficiaryId}")
    public BeneficiaryResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long beneficiaryId,
            @Valid @RequestBody UpdateBeneficiaryRequest request) {
        return beneficiaryService.updateBeneficiary(extractCustomerId(jwt), beneficiaryId, request);
    }

    @PatchMapping("/{beneficiaryId}/activate")
    public BeneficiaryResponse activate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long beneficiaryId) {
        return beneficiaryService.activateBeneficiary(extractCustomerId(jwt), beneficiaryId);
    }

    @PatchMapping("/{beneficiaryId}/deactivate")
    public BeneficiaryResponse deactivate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long beneficiaryId) {
        return beneficiaryService.deactivateBeneficiary(extractCustomerId(jwt), beneficiaryId);
    }

    // Soft-deletes the beneficiary (marks status DELETED) and returns HTTP 204 No Content
    @DeleteMapping("/{beneficiaryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long beneficiaryId) {
        beneficiaryService.deleteBeneficiary(extractCustomerId(jwt), beneficiaryId);
    }

    @GetMapping("/{beneficiaryId}/history")
    public List<BeneficiaryAuditResponse> history(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long beneficiaryId) {
        return beneficiaryService.getBeneficiaryHistory(extractCustomerId(jwt), beneficiaryId);
    }

    // Reads the authenticated customer's ID from the signed JWT 'sub' claim
    private Long extractCustomerId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
