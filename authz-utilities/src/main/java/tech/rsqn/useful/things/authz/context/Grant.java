package tech.rsqn.useful.things.authz.context;

import tech.rsqn.useful.things.authz.models.Identity;

import java.time.Instant;
import java.util.Optional;

/**
 * A permission, role, claim, or short-term privilege projected onto an {@link AuthzContext}.
 * Permission checks go through {@link AuthzContext#hasPermission(String)}.
 */
public interface Grant {

    /** e.g. {@code "accounts/1234"}, {@code "accounts/*"}, {@code "role:admin"} */
    String getName();

    GrantKind getKind();

    /** Optional; often encoded in {@link #getName()}. */
    Optional<String> getResource();

    Optional<Identity> getGrantedBy();

    Optional<Instant> getValidFrom();

    Optional<Instant> getValidTo();
}
