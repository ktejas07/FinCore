package com.fincore.account;

import com.fincore.customer.CustomerRepository;
import com.fincore.otp.OtpService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceImplTest {

    @Mock
    private BankAccountRepository accountRepository;

    @Mock
    private AccountTypeRepository accountTypeRepository;

    @Mock
    private BranchRepository branchRepository;

    @Mock
    private AccountStatusHistoryRepository statusHistoryRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private OtpService otpService;

    @InjectMocks
    private AccountServiceImpl accountService;

    @Test
    void openAccount_shouldRejectUnderageApplicant() {
        CreateAccountRequest req = new CreateAccountRequest(
                "SAVINGS", "BR1001", new BigDecimal("1000"),
                "ABCDE1234F", LocalDate.now().minusYears(16),
                "STUDENT", "SINGLE", "Parent Name", "PARENT", 1L, true
        );

        assertThrows(AccountOperationException.class, () -> accountService.openAccount(1L, req));
        verifyNoInteractions(otpService, accountRepository);
    }

    @Test
    void closeAccount_shouldRejectNonZeroBalance() {
        BankAccount account = new BankAccount();
        account.setCustomerId(1L);
        account.setAccountNumber("100100000001");
        account.setBalance(new BigDecimal("500.0000"));
        account.setStatus("ACTIVE");

        when(accountRepository.findByAccountIdAndCustomerId(10L, 1L)).thenReturn(Optional.of(account));

        assertThrows(AccountOperationException.class,
                () -> accountService.closeAccount(1L, 10L, "Close"));
    }

    @Test
    void freezeAndUnfreeze_shouldEnforceFreezeTypeOtpAndRecordHistory() {
        AccountType type = new AccountTypeStub(
                "SAVINGS", "FinCore Savings Account", new BigDecimal("1000.0000"), new BigDecimal("3.50"));
        BankAccount account = new BankAccount();
        account.setCustomerId(1L);
        account.setAccountNumber("100100000001");
        account.setAccountType(type);
        account.setBalance(new BigDecimal("1500.0000"));
        account.setStatus("ACTIVE");

        when(accountRepository.findByAccountIdAndCustomerId(10L, 1L)).thenReturn(Optional.of(account));
        when(accountRepository.save(any(BankAccount.class))).thenAnswer(inv -> inv.getArgument(0));

        AccountResponse frozen = accountService.freezeAccount(
                1L, 10L, new FreezeAccountRequest("DEBIT_FREEZE", "LOST_DEVICE", "Misplaced phone"));
        assertEquals("FROZEN", frozen.status());
        assertEquals("DEBIT_FREEZE", frozen.freezeType());
        assertEquals("CUSTOMER", frozen.frozenByType());

        AccountResponse active = accountService.unfreezeAccount(
                1L, 10L, new UnfreezeAccountRequest(55L, "123456", "Phone found"));
        assertEquals("ACTIVE", active.status());
        assertNull(active.freezeType());
        verify(otpService).verifyAndConsumeOtp(1L, OtpService.PURPOSE_ACCOUNT_UNFREEZE, 55L, "123456");
        verify(statusHistoryRepository, times(2)).save(any(AccountStatusHistory.class));
    }

    @Test
    void unfreezeAccount_shouldBlockCustomerFromLiftingComplianceFreeze() {
        BankAccount account = new BankAccount();
        account.setCustomerId(1L);
        account.setAccountNumber("100100000001");
        account.setStatus("FROZEN");
        account.setFreezeType("TOTAL_FREEZE");
        account.setFrozenByType("COMPLIANCE");

        when(accountRepository.findByAccountIdAndCustomerId(10L, 1L)).thenReturn(Optional.of(account));

        assertThrows(AccountOperationException.class, () ->
                accountService.unfreezeAccount(1L, 10L, new UnfreezeAccountRequest(55L, "123456", "Try")));
        verify(otpService, never()).verifyAndConsumeOtp(any(), any(), any(), any());
    }

    private static class AccountTypeStub extends AccountType {
        private final String code;
        private final String name;
        private final BigDecimal minBal;
        private final BigDecimal rate;

        AccountTypeStub(String code, String name, BigDecimal minBal, BigDecimal rate) {
            this.code = code;
            this.name = name;
            this.minBal = minBal;
            this.rate = rate;
        }

        @Override public String getTypeCode() { return code; }
        @Override public String getDisplayName() { return name; }
        @Override public BigDecimal getMinimumBalance() { return minBal; }
        @Override public BigDecimal getInterestRate() { return rate; }
    }
}
