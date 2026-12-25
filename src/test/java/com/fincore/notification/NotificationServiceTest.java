package com.fincore.notification;

import com.fincore.customer.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock private NotificationRecordRepository recordRepository;
    @Mock private NotificationPreferenceRepository preferenceRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private SmtpEmailProvider smtpEmailProvider;
    @Mock private TwilioSmsProvider twilioSmsProvider;
    @Mock private SandboxNotificationProvider sandboxProvider;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(
                recordRepository,
                preferenceRepository,
                customerRepository,
                smtpEmailProvider,
                twilioSmsProvider,
                sandboxProvider,
                new EmailTemplateBuilder(),
                "SANDBOX",
                "SANDBOX"
        );
    }

    @Test
    void dispatchSingle_shouldSendViaSandboxWhenNoLiveProviderEnabled() {
        when(recordRepository.save(any(NotificationRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sandboxProvider.sendWithChannel(1L, "EMAIL", "a@b.com", "Sub", "Body"))
                .thenReturn(DeliveryResult.ok("SANDBOX", "sbx-1"));

        NotificationRecord res = service.dispatchSingle(
                1L, "EMAIL", "OTP", "a@b.com", "Sub", "Body", "Masked OTP");

        assertEquals("SENT", res.getStatus());
        assertEquals("SANDBOX", res.getProvider());
        assertEquals("Masked OTP", res.getDisplayMessage());
        verifyNoInteractions(smtpEmailProvider, twilioSmsProvider);
    }

    @Test
    void dispatchAlertAsync_shouldRespectCustomerSmsOptOut() {
        NotificationPreference prefs = new NotificationPreference(1L);
        prefs.setEmailLoginAlerts(true);
        prefs.setSmsLoginAlerts(false);

        when(preferenceRepository.findById(1L)).thenReturn(Optional.of(prefs));
        when(recordRepository.save(any(NotificationRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sandboxProvider.sendWithChannel(eq(1L), eq("EMAIL"), eq("a@b.com"), any(), any()))
                .thenReturn(DeliveryResult.ok("SANDBOX", "sbx-2"));

        service.dispatchAlertAsync(1L, "a@b.com", "9876543210",
                NotificationService.EVENT_SECURITY_ALERT, "Login Alert", "Signed in");

        verify(sandboxProvider).sendWithChannel(1L, "EMAIL", "a@b.com", "Login Alert", "Signed in");
        verify(sandboxProvider, never()).sendWithChannel(eq(1L), eq("SMS"), any(), any(), any());
    }

    @Test
    void dispatchSingle_shouldMarkFailedAndIncrementRetryWhenProviderFails() {
        NotificationService smtpService = new NotificationService(
                recordRepository, preferenceRepository, customerRepository,
                smtpEmailProvider, twilioSmsProvider, sandboxProvider,
                new EmailTemplateBuilder(), "SMTP", "SANDBOX"
        );
        when(smtpEmailProvider.isConfigured()).thenReturn(true);
        when(recordRepository.save(any(NotificationRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(smtpEmailProvider.send(eq(1L), eq("a@b.com"), any(), any(), any()))
                .thenReturn(DeliveryResult.fail("SMTP", "Auth failed"));

        NotificationRecord res = smtpService.dispatchSingle(
                1L, "EMAIL", "TEST", "a@b.com", "Test", "Hello", "Hello");

        assertEquals("FAILED", res.getStatus());
        assertEquals(1, res.getRetryCount());
        assertEquals("Auth failed", res.getErrorMessage());
    }
}
