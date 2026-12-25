package com.fincore.auth;

import com.fincore.audit.LoginAuditService;
import com.fincore.customer.Customer;
import com.fincore.customer.CustomerRepository;
import com.fincore.otp.OtpService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private LoginAuditService loginAuditService;

    @Mock
    private LoginAttemptService loginAttemptService;

    @Mock
    private OtpService otpService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @InjectMocks
    private AuthService authService;

    @Test
    void authenticate_shouldSucceedForVerifiedActiveCustomerAndRecordAlert() {
        Customer customer = new CustomerStub(1L, "user@example.com", "hash", "ACTIVE", true, null);
        when(customerRepository.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(customer));
        when(passwordEncoder.matches("secret123456", "hash")).thenReturn(true);

        Customer result = authService.authenticate("USER@example.com", "secret123456", "127.0.0.1", "JUnit");

        assertEquals("user@example.com", result.getEmail());
        verify(loginAuditService).recordLoginAttempt(
                eq("user@example.com"), eq(1L), eq("SUCCESS"), isNull(), eq("127.0.0.1"), eq("JUnit"), isNull()
        );
        verify(otpService).recordSecurityAlert(eq(1L), eq("user@example.com"), anyString(), anyString());
    }

    @Test
    void authenticate_shouldRunDummyBcryptCheckForUnknownEmail() {
        when(customerRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class,
                () -> authService.authenticate("missing@example.com", "anypass", "127.0.0.1", "JUnit"));
        verify(passwordEncoder).matches(eq("anypass"), isNull());
    }

    @Test
    void authenticate_shouldBlockUnverifiedCustomer() {
        Customer customer = new CustomerStub(4L, "unverified@example.com", "hash", "PENDING_VERIFICATION", false, null);
        when(customerRepository.findByEmailIgnoreCase("unverified@example.com")).thenReturn(Optional.of(customer));

        assertThrows(InvalidCredentialsException.class,
                () -> authService.authenticate("unverified@example.com", "secret123456", "127.0.0.1", "JUnit"));
        verify(loginAuditService).recordLoginAttempt(
                eq("unverified@example.com"), eq(4L), eq("BLOCKED"), eq("EMAIL_NOT_VERIFIED"), eq("127.0.0.1"), eq("JUnit"), isNull()
        );
    }

    @Test
    void authenticate_shouldRejectLockedAccount() {
        Customer customer = new CustomerStub(2L, "locked@example.com", "hash", "ACTIVE", true, LocalDateTime.now().plusMinutes(10));
        when(customerRepository.findByEmailIgnoreCase("locked@example.com")).thenReturn(Optional.of(customer));

        assertThrows(InvalidCredentialsException.class,
                () -> authService.authenticate("locked@example.com", "secret123456", "127.0.0.1", "JUnit"));
    }

    @Test
    void authenticate_shouldRecordFailureOnWrongPassword() {
        Customer customer = new CustomerStub(3L, "user@example.com", "hash", "ACTIVE", true, null);
        when(customerRepository.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(customer));
        when(passwordEncoder.matches("wrongpass", "hash")).thenReturn(false);

        assertThrows(InvalidCredentialsException.class,
                () -> authService.authenticate("user@example.com", "wrongpass", "127.0.0.1", "JUnit"));
        verify(loginAttemptService).recordFailure(3L);
    }

    @Test
    void authenticateWithOtp_shouldSucceedForActiveCustomerByMobile() {
        Customer customer = new CustomerStub(5L, "otp@example.com", "hash", "ACTIVE", true, null);
        when(customerRepository.findByMobileNumber("9876543210")).thenReturn(Optional.of(customer));

        Customer result = authService.authenticateWithOtp("9876543210", 88L, "123456", "127.0.0.1", "JUnit");

        assertEquals("otp@example.com", result.getEmail());
        verify(otpService).verifyAndConsumeOtp(5L, OtpService.PURPOSE_LOGIN_OTP, 88L, "123456");
        verify(loginAttemptService).resetAttempts(5L);
    }

    private static class CustomerStub extends Customer {
        private final Long id;

        CustomerStub(Long id, String email, String hash, String status, boolean verified, LocalDateTime lockedUntil) {
            this.id = id;
            setEmail(email);
            setPasswordHash(hash);
            setAccountStatus(status);
            setEmailVerified(verified);
            setLockedUntil(lockedUntil);
        }

        @Override
        public Long getCustomerId() {
            return id;
        }
    }
}
