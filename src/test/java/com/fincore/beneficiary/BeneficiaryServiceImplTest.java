package com.fincore.beneficiary;

import com.fincore.account.BankAccount;
import com.fincore.account.BankAccountRepository;
import com.fincore.otp.OtpSendResponse;
import com.fincore.otp.OtpService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BeneficiaryServiceImplTest {

    @Mock
    private BeneficiaryRepository beneficiaryRepository;

    @Mock
    private BeneficiaryAuditLogRepository auditLogRepository;

    @Mock
    private BankAccountRepository bankAccountRepository;

    @Mock
    private OtpService otpService;

    @InjectMocks
    private BeneficiaryServiceImpl beneficiaryService;

    @Test
    void addBeneficiary_shouldRejectMismatchedAccountNumbers() {
        AddBeneficiaryRequest req = new AddBeneficiaryRequest(
                "EXTERNAL", "Rohan Verma", "Rohan", "123456789012", "123456789099",
                "HDFC0001234", "HDFC Bank", new BigDecimal("75000")
        );

        assertThrows(BeneficiaryOperationException.class, () -> beneficiaryService.addBeneficiary(1L, req));
        verifyNoInteractions(beneficiaryRepository, otpService);
    }

    @Test
    void addBeneficiary_shouldRejectOwnInternalAccount() {
        BankAccount own = new BankAccount() {};
        own.setCustomerId(1L);
        own.setAccountNumber("100100000001");
        own.setStatus("ACTIVE");

        when(bankAccountRepository.findByAccountNumber("100100000001")).thenReturn(Optional.of(own));

        AddBeneficiaryRequest req = new AddBeneficiaryRequest(
                "INTERNAL", "Self", null, "100100000001", "100100000001",
                null, null, new BigDecimal("50000")
        );

        assertThrows(BeneficiaryOperationException.class, () -> beneficiaryService.addBeneficiary(1L, req));
    }

    @Test
    void addAndConfirmBeneficiary_shouldVerifyOtpAndApplyCoolingOffLimit() {
        BankAccount other = new BankAccount() {};
        other.setCustomerId(2L);
        other.setAccountNumber("100100000002");
        other.setIfscCode("FINC0001001");
        other.setStatus("ACTIVE");

        when(bankAccountRepository.findByAccountNumber("100100000002")).thenReturn(Optional.of(other));
        when(beneficiaryRepository.existsByCustomerIdAndAccountNumberAndIfscCodeAndStatusNot(
                1L, "100100000002", "FINC0001001", "DELETED")).thenReturn(false);
        when(otpService.sendBeneficiaryOtp(1L))
                .thenReturn(new OtpSendResponse(77L, "t***@example.com", 300, "OTP sent"));
        when(beneficiaryRepository.save(any(Beneficiary.class))).thenAnswer(inv -> inv.getArgument(0));

        BeneficiaryResponse added = beneficiaryService.addBeneficiary(1L, new AddBeneficiaryRequest(
                "INTERNAL", "Priya Nair", "Sister", "100100000002", "100100000002",
                null, null, new BigDecimal("100000")
        ));

        assertEquals("PENDING_OTP", added.status());
        assertEquals(77L, added.pendingOtpId());
        assertEquals("FinCore Bank", added.bankName());

        Beneficiary pending = new Beneficiary();
        pending.setCustomerId(1L);
        pending.setBeneficiaryType("INTERNAL");
        pending.setBeneficiaryName("Priya Nair");
        pending.setAccountNumber("100100000002");
        pending.setIfscCode("FINC0001001");
        pending.setBankName("FinCore Bank");
        pending.setDailyTransferLimit(new BigDecimal("100000.0000"));
        pending.setCoolingLimit(new BigDecimal("50000.0000"));
        pending.setStatus("PENDING_OTP");

        when(beneficiaryRepository.findByBeneficiaryIdAndCustomerIdAndStatusNot(10L, 1L, "DELETED"))
                .thenReturn(Optional.of(pending));

        BeneficiaryResponse active = beneficiaryService.confirmBeneficiary(
                1L, 10L, new ConfirmBeneficiaryRequest(77L, "654321"));

        assertEquals("ACTIVE", active.status());
        assertTrue(active.verified());
        assertTrue(active.inCoolingOff());
        assertEquals(new BigDecimal("50000.00"), active.effectiveLimitNow());
        verify(otpService).verifyAndConsumeOtp(1L, OtpService.PURPOSE_BENEFICIARY_ADD, 77L, "654321");
    }
}
