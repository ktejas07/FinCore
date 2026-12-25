package com.fincore.auth;

import java.io.Serializable;
import java.util.Objects;

/**
 * Composite primary-key class for {@link CustomerRole} ({@code @IdClass(CustomerRoleId.class)}).
 *
 * <p><b>Previous Flow:</b> Referenced by {@link CustomerRole}'s {@code @IdClass} annotation and as
 * the ID type parameter of {@link CustomerRoleRepository}.</p>
 *
 * <p><b>Current Responsibility:</b> Bundles {@code customerId} and {@code roleName} so Hibernate can
 * uniquely identify a row in {@code CUSTOMER_ROLES}. Implements {@link Serializable}, provides a
 * public no-arg constructor, and overrides {@code equals}/{@code hashCode} as required by the JPA
 * specification for composite keys.</p>
 *
 * <p><b>Next Flow:</b> Used internally by Hibernate/Spring Data JPA for identity tracking and cache
 * lookups on {@code CUSTOMER_ROLES}.</p>
 */
public class CustomerRoleId implements Serializable {

    private Long customerId;
    private String roleName;

    public CustomerRoleId() {
    }

    public CustomerRoleId(Long customerId, String roleName) {
        this.customerId = customerId;
        this.roleName = roleName;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public String getRoleName() {
        return roleName;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CustomerRoleId that)) return false;
        return Objects.equals(customerId, that.customerId)
                && Objects.equals(roleName, that.roleName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(customerId, roleName);
    }
}
