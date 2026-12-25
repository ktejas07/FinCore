package com.fincore.account;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA repository for querying FinCore `Branch` records.
 *
 * <p><strong>Previous Flow:</strong> Called by `AccountServiceImpl.getActiveBranches()` and
 * `openAccount(...)` (`findById(branchCode)`).
 *
 * <p><strong>Current Responsibility:</strong> Provides CRUD/lookup access plus a derived query
 * returning active branches sorted alphabetically by `BRANCH_NAME`.
 *
 * <p><strong>Next Flow:</strong> Queries the Oracle `BRANCHES` table and returns `Branch` entities
 * to `AccountServiceImpl`.
 */
public interface BranchRepository extends JpaRepository<Branch, String> {
    List<Branch> findByActiveOrderByBranchNameAsc(Integer active);
}
