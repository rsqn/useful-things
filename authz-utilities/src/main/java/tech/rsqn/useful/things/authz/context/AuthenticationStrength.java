package tech.rsqn.useful.things.authz.context;

/**
 * Strength of how an {@link AuthzContext}'s Identity was authenticated.
 */
public enum AuthenticationStrength {
    NONE,
    PASSWORD,
    MFA,
    FEDERATED,
    SESSION_RESUME,
    SERVICE_CREDENTIAL
}
