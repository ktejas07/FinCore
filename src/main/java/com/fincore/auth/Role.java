package com.fincore.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * JPA entity mapping the {@code ROLES} RBAC reference/lookup table.
 *
 * <p><b>Previous Flow:</b> <b>Unused in Java code</b> — no repository, service, controller, or test
 * in this repository currently references {@code Role}. The {@code ROLES} table itself is created and
 * seeded in {@code src/main/resources/db/module2_auth_hardening.sql} and referenced by the foreign
 * key {@code FK_CR_ROLE} from {@code CUSTOMER_ROLES}.</p>
 *
 * <p><b>Current Responsibility:</b> Read-only-style entity mapping each valid role name (primary key)
 * and its human-readable description.</p>
 *
 * <p><b>Next Flow:</b> None currently in Java (available for future role-management queries or
 * Hibernate schema validation against {@code ROLES}).</p>
 */
@Entity
@Table(name = "ROLES")
public class Role {

    @Id
    @Column(name = "ROLE_NAME", length = 30)
    private String roleName;

    @Column(name = "DESCRIPTION", nullable = false, length = 150)
    private String description;

    protected Role() {
    }

    public String getRoleName() {
        return roleName;
    }

    public String getDescription() {
        return description;
    }
}
