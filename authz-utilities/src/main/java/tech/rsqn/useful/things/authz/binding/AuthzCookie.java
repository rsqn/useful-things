package tech.rsqn.useful.things.authz.binding;

import java.util.Objects;

/**
 * Transport-agnostic cookie value for Authz session id storage.
 * Not tied to servlet APIs — web layers map this to/from HTTP cookies.
 */
public final class AuthzCookie {

    private final String name;
    private final String value;
    private final String path;
    private final String domain;
    private final int maxAgeSeconds;
    private final boolean secure;
    private final boolean httpOnly;
    private final String sameSite;

    private AuthzCookie(Builder builder) {
        this.name = Objects.requireNonNull(builder.name, "name");
        this.value = builder.value;
        this.path = builder.path;
        this.domain = builder.domain;
        this.maxAgeSeconds = builder.maxAgeSeconds;
        this.secure = builder.secure;
        this.httpOnly = builder.httpOnly;
        this.sameSite = builder.sameSite;
    }

    public static Builder builder(String name) {
        return new Builder(name);
    }

    /** Session cookie helper: HttpOnly, path=/, no max-age (browser session). */
    public static AuthzCookie sessionCookie(String name, String value) {
        return builder(name).value(value).path("/").httpOnly(true).maxAgeSeconds(-1).build();
    }

    /** Clear cookie helper (maxAge 0). */
    public static AuthzCookie clearCookie(String name) {
        return builder(name).value("").path("/").httpOnly(true).maxAgeSeconds(0).build();
    }

    public String getName() {
        return name;
    }

    public String getValue() {
        return value;
    }

    public String getPath() {
        return path;
    }

    public String getDomain() {
        return domain;
    }

    public int getMaxAgeSeconds() {
        return maxAgeSeconds;
    }

    public boolean isSecure() {
        return secure;
    }

    public boolean isHttpOnly() {
        return httpOnly;
    }

    public String getSameSite() {
        return sameSite;
    }

    public static final class Builder {
        private final String name;
        private String value = "";
        private String path = "/";
        private String domain;
        private int maxAgeSeconds = -1;
        private boolean secure;
        private boolean httpOnly = true;
        private String sameSite;

        private Builder(String name) {
            this.name = name;
        }

        public Builder value(String value) {
            this.value = value == null ? "" : value;
            return this;
        }

        public Builder path(String path) {
            this.path = path;
            return this;
        }

        public Builder domain(String domain) {
            this.domain = domain;
            return this;
        }

        public Builder maxAgeSeconds(int maxAgeSeconds) {
            this.maxAgeSeconds = maxAgeSeconds;
            return this;
        }

        public Builder secure(boolean secure) {
            this.secure = secure;
            return this;
        }

        public Builder httpOnly(boolean httpOnly) {
            this.httpOnly = httpOnly;
            return this;
        }

        public Builder sameSite(String sameSite) {
            this.sameSite = sameSite;
            return this;
        }

        public AuthzCookie build() {
            return new AuthzCookie(this);
        }
    }
}
