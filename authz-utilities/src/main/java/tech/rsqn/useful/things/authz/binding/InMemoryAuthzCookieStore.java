package tech.rsqn.useful.things.authz.binding;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * In-memory {@link AuthzCookieStore} for tests, workers, and non-HTTP harnesses.
 * Tracks the last write per name (including clears) for assertions.
 */
public final class InMemoryAuthzCookieStore implements AuthzCookieStore {

    private final Map<String, String> values = new LinkedHashMap<>();
    private final Map<String, AuthzCookie> lastWrites = new LinkedHashMap<>();

    @Override
    public Optional<String> get(String name) {
        Objects.requireNonNull(name, "name");
        return Optional.ofNullable(values.get(name));
    }

    @Override
    public void put(AuthzCookie cookie) {
        Objects.requireNonNull(cookie, "cookie");
        lastWrites.put(cookie.getName(), cookie);
        if (cookie.getMaxAgeSeconds() == 0) {
            values.remove(cookie.getName());
        } else {
            values.put(cookie.getName(), cookie.getValue() == null ? "" : cookie.getValue());
        }
    }

    @Override
    public void clear(String name) {
        Objects.requireNonNull(name, "name");
        put(AuthzCookie.clearCookie(name));
    }

    public Optional<AuthzCookie> getLastWrite(String name) {
        return Optional.ofNullable(lastWrites.get(name));
    }

    public void seed(String name, String value) {
        Objects.requireNonNull(name, "name");
        values.put(name, value == null ? "" : value);
    }

    public void reset() {
        values.clear();
        lastWrites.clear();
    }
}
