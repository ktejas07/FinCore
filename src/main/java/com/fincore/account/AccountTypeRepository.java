package com.fincore.account;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA repository for reading `AccountType` catalog records.
 *
 * <p><strong>Previous Flow:</strong> Called by `AccountServiceImpl.getActiveAccountTypes()`
 * (`findByActive(1)`) and `openAccount(...)` (`findById(typeCode)`).
 *
 * <p><strong>Current Responsibility:</strong> Abstracts SQL queries against the Oracle
 * `ACCOUNT_TYPES` table using `typeCode` (`String`) as the primary key.
 *
 * <p><strong>Next Flow:</strong> Returns `AccountType` entity(ies) back to `AccountServiceImpl`.
 */
public interface AccountTypeRepository extends JpaRepository<AccountType, String> {
    List<AccountType> findByActive(Integer active);
}
