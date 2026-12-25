package com.fincore.otp;

import com.fincore.customer.Customer;
import com.fincore.customer.CustomerRepository;
import com.fincore.notification.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OtpServiceTest {

    @Mock
    private OtpVerificationRepository otpRepository;

    @Mock
    private SandboxNotificationRepository notificationRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private OtpService otpService;

    @Test
    void sendKycOtp_shouldHashOtpMaskEmailAndDispatchRealTime() {
        Customer customer = new CustomerStub(10L, "tejas@example.com", "9876543210");
        when(customerRepository.findById(10L)).thenReturn(Optional.of(customer));
        when(otpRepository.findTopByCustomerIdAndPurposeOrderByCreatedAtDesc(10L, OtpService.PURPOSE_ACCOUNT_KYC))
                .thenReturn(Optional.empty());
        when(passwordEncoder.encode(any())).thenReturn("bcrypt-otp-hash");
        when(otpRepository.save(any(OtpVerification.class))).thenAnswer(inv -> inv.getArgument(0));

        OtpSendResponse res = otpService.sendKycOtp(10L);

        assertEquals("t***@example.com", res.maskedDestination());
        assertEquals(300, res.expiresInSeconds());
        verify(notificationService).dispatchOtpAsync(
                eq(10L), eq("tejas@example.com"), eq("9876543210"), any(), any(), any());
    }

    @Test
    void verifyKycOtp_shouldMarkVerifiedOnValidCode() {
        OtpVerification otp = new OtpVerification();
        otp.setCustomerId(10L);
        otp.setPurpose(OtpService.PURPOSE_ACCOUNT_KYC);
        otp.setOtpHash("hash");
        otp.setExpiresAt(LocalDateTime.now().plusMinutes(4));

        when(otpRepository.findByOtpIdAndCustomerIdAndPurpose(99L, 10L, OtpService.PURPOSE_ACCOUNT_KYC))
                .thenReturn(Optional.of(otp));
        when(passwordEncoder.matches("123456", "hash")).thenReturn(true);

        OtpVerifyResponse res = otpService.verifyKycOtp(10L, new OtpVerifyRequest(99L, "123456"));

        assertTrue(res.verified());
        assertNotNull(otp.getVerifiedAt());
    }

    @Test
    void verifyKycOtp_shouldIncrementAttemptsOnWrongCode() {
        OtpVerification otp = new OtpVerification();
        otp.setCustomerId(10L);
        otp.setPurpose(OtpService.PURPOSE_ACCOUNT_KYC);
        otp.setOtpHash("hash");
        otp.setExpiresAt(LocalDateTime.now().plusMinutes(4));

        when(otpRepository.findByOtpIdAndCustomerIdAndPurpose(99L, 10L, OtpService.PURPOSE_ACCOUNT_KYC))
                .thenReturn(Optional.of(otp));
        when(passwordEncoder.matches("000000", "hash")).thenReturn(false);

        assertThrows(OtpException.class,
                () -> otpService.verifyKycOtp(10L, new OtpVerifyRequest(99L, "000000")));
        assertEquals(1, otp.getAttempts());
    }

    @Test
    void sendKycOtp_shouldThrowRateLimitWhenHourlyCapReached() {
        Customer customer = new CustomerStub(10L, "tejas@example.com", "9876543210");
        when(customerRepository.findById(10L)).thenReturn(Optional.of(customer));
        when(otpRepository.findTopByCustomerIdAndPurposeOrderByCreatedAtDesc(10L, OtpService.PURPOSE_ACCOUNT_KYC))
                .thenReturn(Optional.empty());
        when(otpRepository.countByCustomerIdAndPurposeAndCreatedAtAfter(eq(10L), eq(OtpService.PURPOSE_ACCOUNT_KYC), any()))
                .thenReturn(5L);

        assertThrows(OtpRateLimitException.class, () -> otpService.sendKycOtp(10L));
        verify(otpRepository, never()).save(any());
    }

    private static class CustomerStub extends Customer {
        CustomerStub(Long id, String email, String mobile) {
            setEmail(email);
            setMobileNumber(mobile);
        }
    }
}
