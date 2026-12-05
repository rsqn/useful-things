package tech.rsqn.useful.things.authz.binding;

import java.util.Optional;

/**
 * Read/write opaque cookie values for Authz session binding.
 * Implementations may be in-memory (tests/workers), servlet-backed, or gateway-specific.
 * Cookie I/O is not Authz itself — this sits under whatever binds {@code AuthzContext}.
 */
public interface AuthzCookieStore {

    Optional<String> get(String name);

    void put(AuthzCookie cookie);

    /** Clear by writing a max-age-0 cookie (and removing any in-memory value). */
    void clear(String name);
}
