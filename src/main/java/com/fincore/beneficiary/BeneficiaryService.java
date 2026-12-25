package com.fincore.beneficiary;

import java.util.List;

/**
 * Service contract defining all customer beneficiary (payee) operations.
 *
 * <p><b>Previous Flow:</b> Injected into and called by {@link BeneficiaryController}
 * for all {@code /api/beneficiaries} endpoints.
 *
 * <p><b>Current Responsibility:</b> Decouples the web controller from business
 * logic and persistence details, making the service layer easier to test and
 * evolve independently.
 *
 * <p><b>Next Flow:</b> Implemented by {@link BeneficiaryServiceImpl}, which
 * coordinates validation, OTP verification, auditing, and Oracle persistence.
 */
public interface BeneficiaryService {

    List<BeneficiaryResponse> getCustomerBeneficiaries(Long customerId);

    BeneficiaryResponse getBeneficiary(Long customerId, Long beneficiaryId);

    BeneficiaryResponse addBeneficiary(Long customerId, AddBeneficiaryRequest request);

    BeneficiaryResponse confirmBeneficiary(Long customerId, Long beneficiaryId, ConfirmBeneficiaryRequest request);

    BeneficiaryResponse updateBeneficiary(Long customerId, Long beneficiaryId, UpdateBeneficiaryRequest request);

    BeneficiaryResponse activateBeneficiary(Long customerId, Long beneficiaryId);

    BeneficiaryResponse deactivateBeneficiary(Long customerId, Long beneficiaryId);

    void deleteBeneficiary(Long customerId, Long beneficiaryId);

    List<BeneficiaryAuditResponse> getBeneficiaryHistory(Long customerId, Long beneficiaryId);
}
