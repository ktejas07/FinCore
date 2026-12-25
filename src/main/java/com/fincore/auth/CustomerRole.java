package com.fincore.auth;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * JPA join entity mapping customers to RBAC roles in the {@code CUSTOMER_ROLES} table.
 *
 * <p><b>Previous Flow:</b> Saved by {@code CustomerService.registerCustomer(...)} with the default
 * {@code CUSTOMER} role (verified in {@code CustomerServiceTest}), and queried by
 * {@code JwtService.generateAccessToken(...)} when populating the JWT {@code roles} claim.</p>
 *
 * <p><b>Current Responsibility:</b> Represents a many-to-many assignment using a composite primary
 * key ({@code CUSTOMER_ID}, {@code ROLE_NAME}) declared via {@code @IdClass(CustomerRoleId.class)}
 * instead of a surrogate ID—matching the SQL primary key {@code PK_CUSTOMER_ROLES} and preventing
 * duplicate role assignments at the database level.</p>
 *
 * <p><b>Next Flow:</b> Managed by {@code CustomerRoleRepository} against the {@code CUSTOMER_ROLES}
 * table (which holds foreign keys to customers and {@code ROLES}).</p>
 */
@Entity
@Table(name = "CUSTOMER_ROLES")
@IdClass(CustomerRoleId.class)
public class CustomerRole {

    @Id
    @Column(name = "CUSTOMER_ID", nullable = false)
    private Long customerId;

    @Id
    @Column(name = "ROLE_NAME", nullable = false, length = 30)
    private String roleName;

    @Column(name = "ASSIGNED_AT", nullable = false)
    private LocalDateTime assignedAt;

    protected CustomerRole() {
    }

    public CustomerRole(Long customerId, String roleName) {
        this.customerId = customerId;
        this.roleName = roleName;
    }

    /** Auto-records when the role assignment was created if not explicitly set. */
    @PrePersist
    void prePersist() {
        if (assignedAt == null) {
            assignedAt = LocalDateTime.now();
        }
    }

    public Long getCustomerId() {
        return customerId;
    }

    public String getRoleName() {
        return roleName;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }
}
