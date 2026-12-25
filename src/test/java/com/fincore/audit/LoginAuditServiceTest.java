
package com.fincore.audit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class LoginAuditServiceTest {

    @Autowired
    private LoginAuditService loginAuditService;

    @Autowired
    private LoginAuditRepository loginAuditRepository;

    @Test
    void shouldSaveLoginAuditRecord() {
        long countBefore = loginAuditRepository.count();

        loginAuditService.recordLoginAttempt(
                "audit-test@example.com",
                null, // customerId: unknown for this failed attempt
                "FAILURE",
                "INVALID_CREDENTIALS",
                "127.0.0.1",
                "FinCore-Integration-Test",
                "test-correlation-001"
        );

        assertTrue(loginAuditRepository.count() > countBefore);
    }
}
