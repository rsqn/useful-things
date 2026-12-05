package tech.rsqn.useful.things.authz.context;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable {@link SecurityAttributes} backed by optional well-known fields plus a name map.
 */
public final class SimpleSecurityAttributes implements SecurityAttributes {

    private static final SimpleSecurityAttributes EMPTY = new SimpleSecurityAttributes(
            null, null, null, List.of(), Map.of());

    private final String issuer;
    private final String audience;
    private final String subject;
    private final List<String> authenticationMethods;
    private final Map<String, String> attributes;

    private SimpleSecurityAttributes(
            String issuer,
            String audience,
            String subject,
            List<String> authenticationMethods,
            Map<String, String> attributes) {
        this.issuer = issuer;
        this.audience = audience;
        this.subject = subject;
        this.authenticationMethods = List.copyOf(authenticationMethods);
        this.attributes = Map.copyOf(attributes);
    }

    public static SimpleSecurityAttributes empty() {
        return EMPTY;
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public Optional<String> getIssuer() {
        return Optional.ofNullable(issuer);
    }

    @Override
    public Optional<String> getAudience() {
        return Optional.ofNullable(audience);
    }

    @Override
    public Optional<String> getSubject() {
        return Optional.ofNullable(subject);
    }

    @Override
    public Collection<String> getAuthenticationMethods() {
        return authenticationMethods;
    }

    @Override
    public Optional<String> getAttribute(String name) {
        Objects.requireNonNull(name, "name");
        return Optional.ofNullable(attributes.get(name));
    }

    public static final class Builder {
        private String issuer;
        private String audience;
        private String subject;
        private List<String> authenticationMethods = List.of();
        private final Map<String, String> attributes = new LinkedHashMap<>();

        public Builder issuer(String issuer) {
            this.issuer = issuer;
            return this;
        }

        public Builder audience(String audience) {
            this.audience = audience;
            return this;
        }

        public Builder subject(String subject) {
            this.subject = subject;
            return this;
        }

        public Builder authenticationMethods(Collection<String> methods) {
            this.authenticationMethods = methods == null
                    ? List.of()
                    : List.copyOf(methods);
            return this;
        }

        public Builder attribute(String name, String value) {
            Objects.requireNonNull(name, "name");
            if (value == null) {
                attributes.remove(name);
            } else {
                attributes.put(name, value);
            }
            return this;
        }

        public SimpleSecurityAttributes build() {
            return new SimpleSecurityAttributes(
                    issuer, audience, subject, authenticationMethods, attributes);
        }
    }
}
