package tech.rsqn.useful.things.authz.context;

/**
 * Process-wide configuration for ambient {@link AuthzContext} behaviour
 * (factory used by {@link AuthzContext#actOnBehalfOf(tech.rsqn.useful.things.authz.models.Identity, Runnable)},
 * max act-on-behalf chain depth).
 */
public final class AuthzContexts {

    private AuthzContexts() {
    }

    public static void setFactory(AuthzContextFactory factory) {
        AuthzContextHolder.setFactory(factory);
    }

    public static AuthzContextFactory getFactory() {
        return AuthzContextHolder.getFactory();
    }

    public static void setMaxChainDepth(int depth) {
        AuthzContextHolder.setMaxChainDepth(depth);
    }

    public static int getMaxChainDepth() {
        return AuthzContextHolder.getMaxChainDepth();
    }
}
