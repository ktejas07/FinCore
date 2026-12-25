package com.fincore.customer;

import com.fincore.auth.CustomerRole;
import com.fincore.auth.CustomerRoleRepository;
import com.fincore.otp.OtpSendResponse;
import com.fincore.otp.OtpService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private CustomerRoleRepository customerRoleRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private OtpService otpService;

    @InjectMocks
    private CustomerService customerService;

    @Test
    void registerCustomer_shouldHashAadhaarNormalizePanAndSendOtp() {
        CustomerRegistrationRequest req = new CustomerRegistrationRequest(
                "  Tejas Sharma ",
                "  Tejas@Example.COM ",
                "StrongPassword123!",
                "9876543210",
                "abcde1234f",
                "123456789012"
        );

        when(customerRepository.existsByEmailIgnoreCase("tejas@example.com")).thenReturn(false);
        when(customerRepository.existsByMobileNumber("9876543210")).thenReturn(false);
        when(customerRepository.existsByPanNumber("ABCDE1234F")).thenReturn(false);
        when(customerRepository.existsByAadhaarHash(any())).thenReturn(false);
        when(passwordEncoder.encode("StrongPassword123!")).thenReturn("hashed-pw");
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(otpService.sendRegistrationVerificationOtp(any())).thenReturn(
                new OtpSendResponse(42L, "t***@example.com", 300, "OTP sent")
        );

        CustomerResponse res = customerService.registerCustomer(req);

        assertEquals("Tejas Sharma", res.fullName());
        assertEquals("tejas@example.com", res.email());
        assertEquals("PENDING_VERIFICATION", res.accountStatus());
        assertFalse(res.emailVerified());
        assertEquals(42L, res.verificationOtpId());
        verify(customerRoleRepository).save(any(CustomerRole.class));
        verify(otpService).sendRegistrationVerificationOtp(any());
    }

    @Test
    void registerCustomer_shouldThrowOnDuplicateEmail() {
        CustomerRegistrationRequest req = new CustomerRegistrationRequest(
                "Tejas", "dup@example.com", "StrongPassword123!", "9876543210",
                "ABCDE1234F", "123456789012"
        );
        when(customerRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

        assertThrows(DuplicateEmailException.class, () -> customerService.registerCustomer(req));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void registerCustomer_shouldThrowOnDuplicateMobile() {
        CustomerRegistrationRequest req = new CustomerRegistrationRequest(
                "Tejas", "new@example.com", "StrongPassword123!", "9876543210",
                "ABCDE1234F", "123456789012"
        );
        when(customerRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        when(customerRepository.existsByMobileNumber("9876543210")).thenReturn(true);

        assertThrows(DuplicateMobileException.class, () -> customerService.registerCustomer(req));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void registerCustomer_shouldThrowOnDuplicatePan() {
        CustomerRegistrationRequest req = new CustomerRegistrationRequest(
                "Tejas", "new@example.com", "StrongPassword123!", "9876543210",
                "ABCDE1234F", "123456789012"
        );
        when(customerRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        when(customerRepository.existsByMobileNumber("9876543210")).thenReturn(false);
        when(customerRepository.existsByPanNumber("ABCDE1234F")).thenReturn(true);

        assertThrows(DuplicateMobileException.class, () -> customerService.registerCustomer(req));
        verify(customerRepository, never()).save(any());
    }
}
