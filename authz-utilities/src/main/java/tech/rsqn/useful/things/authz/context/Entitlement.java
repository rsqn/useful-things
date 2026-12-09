package tech.rsqn.useful.things.authz.context;

import tech.rsqn.useful.things.authz.models.Identity;

import java.time.Instant;
import java.util.Optional;

/**
 * A permission, role, claim, or short-term privilege projected onto an {@link AuthzContext}.
 * Permission checks go through {@link AuthzContext#hasPermission(String)}.
 */
public interface Entitlement {

    /** e.g. {@code "accounts/1234"}, {@code "accounts/*"}, {@code "role:admin"} */
    String getName();

    EntitlementKind getKind();

    /** Optional; often encoded in {@link #getName()}. */
    Optional<String> getResource();

    Optional<Identity> getIssuedBy();

    Optional<Instant> getValidFrom();

    Optional<Instant> getValidTo();
}
