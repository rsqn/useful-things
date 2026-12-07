package tech.rsqn.useful.things.authz.context;

import java.util.Collection;
import java.util.Optional;

/**
 * Security attributes attached to an authentication (claims-like bag).
 * Read-mostly view; not a mutable JWT map for call sites to rewrite.
 */
public interface SecurityAttributes {

    Optional<String> getIssuer();

    Optional<String> getAudience();

    /** Token sub, if distinct from Identity.uid. */
    Optional<String> getSubject();

    /** e.g. amr values. */
    Collection<String> getAuthenticationMethods();

    Optional<String> getAttribute(String name);
}
