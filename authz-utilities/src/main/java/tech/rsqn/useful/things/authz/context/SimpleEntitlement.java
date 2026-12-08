package tech.rsqn.useful.things.authz.context;

import tech.rsqn.useful.things.authz.models.Identity;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable {@link Entitlement} implementation.
 */
public final class SimpleEntitlement implements Entitlement {

    private final String name;
    private final EntitlementKind kind;
    private final String resource;
    private final Identity issuedBy;
    private final Instant validFrom;
    private final Instant validTo;

    private SimpleEntitlement(Builder builder) {
        this.name = Objects.requireNonNull(builder.name, "name");
        this.kind = Objects.requireNonNull(builder.kind, "kind");
        this.resource = builder.resource;
        this.issuedBy = builder.issuedBy;
        this.validFrom = builder.validFrom;
        this.validTo = builder.validTo;
    }

    public static Builder builder(String name, EntitlementKind kind) {
        return new Builder(name, kind);
    }

    public static SimpleEntitlement permission(String name) {
        return builder(name, EntitlementKind.PERMISSION).build();
    }

    public static SimpleEntitlement temporary(String name, Instant validTo) {
        return builder(name, EntitlementKind.TEMPORARY).validTo(validTo).build();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public EntitlementKind getKind() {
        return kind;
    }

    @Override
    public Optional<String> getResource() {
        return Optional.ofNullable(resource);
    }

    @Override
    public Optional<Identity> getIssuedBy() {
        return Optional.ofNullable(issuedBy);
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
        private final EntitlementKind kind;
        private String resource;
        private Identity issuedBy;
        private Instant validFrom;
        private Instant validTo;

        private Builder(String name, EntitlementKind kind) {
            this.name = name;
            this.kind = kind;
        }

        public Builder resource(String resource) {
            this.resource = resource;
            return this;
        }

        public Builder issuedBy(Identity issuedBy) {
            this.issuedBy = issuedBy;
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

        public SimpleEntitlement build() {
            return new SimpleEntitlement(this);
        }
    }
}
