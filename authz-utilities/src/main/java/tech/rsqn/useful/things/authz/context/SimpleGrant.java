package tech.rsqn.useful.things.authz.context;

import tech.rsqn.useful.things.authz.models.Identity;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable {@link Grant} implementation.
 */
public final class SimpleGrant implements Grant {

    private final String name;
    private final GrantKind kind;
    private final String resource;
    private final Identity grantedBy;
    private final Instant validFrom;
    private final Instant validTo;

    private SimpleGrant(Builder builder) {
        this.name = Objects.requireNonNull(builder.name, "name");
        this.kind = Objects.requireNonNull(builder.kind, "kind");
        this.resource = builder.resource;
        this.grantedBy = builder.grantedBy;
        this.validFrom = builder.validFrom;
        this.validTo = builder.validTo;
    }

    public static Builder builder(String name, GrantKind kind) {
        return new Builder(name, kind);
    }

    public static SimpleGrant permission(String name) {
        return builder(name, GrantKind.PERMISSION).build();
    }

    public static SimpleGrant temporary(String name, Instant validTo) {
        return builder(name, GrantKind.TEMPORARY).validTo(validTo).build();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public GrantKind getKind() {
        return kind;
    }

    @Override
    public Optional<String> getResource() {
        return Optional.ofNullable(resource);
    }

    @Override
    public Optional<Identity> getGrantedBy() {
        return Optional.ofNullable(grantedBy);
    }

    @Override
    public Optional<Instant> getValidFrom() {
        return Optional.ofNullable(validFrom);
    }

    @Override
    public Optional<Instant> getValidTo() {
        return Optional.ofNullable(validTo);
    }

    public static final class Builder {
        private final String name;
        private final GrantKind kind;
        private String resource;
        private Identity grantedBy;
        private Instant validFrom;
        private Instant validTo;

        private Builder(String name, GrantKind kind) {
            this.name = name;
            this.kind = kind;
        }

        public Builder resource(String resource) {
            this.resource = resource;
            return this;
        }

        public Builder grantedBy(Identity grantedBy) {
            this.grantedBy = grantedBy;
            return this;
        }

        public Builder validFrom(Instant validFrom) {
            this.validFrom = validFrom;
            return this;
        }

        public Builder validTo(Instant validTo) {
            this.validTo = validTo;
            return this;
        }

        public SimpleGrant build() {
            return new SimpleGrant(this);
        }
    }
}
