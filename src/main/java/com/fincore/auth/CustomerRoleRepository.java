package com.fincore.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data JPA repository for {@link CustomerRole} assignments.
 *
 * <p><b>Previous Flow:</b> Called by {@code CustomerService.registerCustomer(...)} to grant the
 * default {@code CUSTOMER} role (verified in {@code CustomerServiceTest}) and by
 * {@code JwtService.generateAccessToken(...)} to embed roles in newly minted JWTs.</p>
 *
 * <p><b>Current Responsibility:</b> Extends {@code JpaRepository<CustomerRole, CustomerRoleId>}
 * using the composite key {@link CustomerRoleId}, and exposes a derived query to load all roles for
 * one customer.</p>
 *
 * <p><b>Next Flow:</b> Executes SQL against the {@code CUSTOMER_ROLES} table and returns matching
 * {@link CustomerRole} rows to the calling service.</p>
 */
public interface CustomerRoleRepository extends JpaRepository<CustomerRole, CustomerRoleId> {
    /** Returns all RBAC role assignments granted to the given customer ID. */
    List<CustomerRole> findByCustomerId(Long customerId);
}
