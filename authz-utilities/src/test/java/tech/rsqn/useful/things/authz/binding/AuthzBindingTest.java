package tech.rsqn.useful.things.authz.binding;

import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.authz.context.AuthzContext;
import tech.rsqn.useful.things.authz.context.AuthenticationStrength;
import tech.rsqn.useful.things.authz.context.SimpleEntitlement;
import tech.rsqn.useful.things.authz.models.Identity;
import tech.rsqn.useful.things.authz.sessions.model.SecureSession;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class AuthzBindingTest {

    @BeforeMethod
    public void setUp() {
        AuthzContext.clear();
    }

    @AfterMethod
    public void tearDown() {
        AuthzContext.clear();
    }

    @Test
    public void sessionAdapterMapsAuthenticatedSessionToAuthzContext() {
        SecureSessionAuthzAdapter adapter = new SecureSessionAuthzAdapter();
        adapter.setEntitlementResolver(id -> List.of(SimpleEntitlement.permission("accounts/1")));

        SecureSession session = authenticatedSession("alice", "ssn-1", "remote-1");
        session.putAttr("issuer", "https://ident.example");
        session.putAttr("clientId", "accounts");

        AuthzContext ctx = adapter.toAuthzContext(session);
        Assert.assertTrue(ctx.isAuthenticated());
        Assert.assertEquals(ctx.getIdentity().get().getUid(), "alice");
        Assert.assertEquals(ctx.getAuthenticationStrength(), AuthenticationStrength.SESSION_RESUME);
        Assert.assertTrue(ctx.hasPermission("accounts/1"));
        Assert.assertEquals(ctx.getSecurityAttributes().getIssuer().orElse(null), "https://ident.example");
        Assert.assertEquals(ctx.getSecurityAttributes().getAttribute("sessionId").orElse(null), "ssn-1");
        Assert.assertEquals(ctx.getSecurityAttributes().getAttribute("clientId").orElse(null), "accounts");
    }

    @Test
    public void sessionAdapterReturnsAnonymousWhenNotAuthenticated() {
        SecureSessionAuthzAdapter adapter = new SecureSessionAuthzAdapter();
        SecureSession session = new SecureSession();
        session.setId("ssn");
        session.setSessionState(SecureSession.SessionState.VALIDATED);
        session.setAuthenticationState(SecureSession.AuthenticationState.NOT_AUTHENTICATED);

        AuthzContext ctx = adapter.toAuthzContext(session);
        Assert.assertFalse(ctx.isAuthenticated());
        Assert.assertTrue(ctx.getIdentity().isEmpty());
    }

    @Test
    public void sessionAdapterReturnsAnonymousWhenExpiredOrInvalidated() {
        SecureSessionAuthzAdapter adapter = new SecureSessionAuthzAdapter();

        SecureSession expired = authenticatedSession("alice", "e1", "r1");
        expired.setExpiresTs(new Date(System.currentTimeMillis() - 1000));
        Assert.assertFalse(adapter.toAuthzContext(expired).isAuthenticated());

        SecureSession invalidated = authenticatedSession("alice", "i1", "r2");
        invalidated.setSessionState(SecureSession.SessionState.INVALIDATED);
        Assert.assertFalse(adapter.toAuthzContext(invalidated).isAuthenticated());
    }

    @Test
    public void sessionBinderBindClearAndWrapRestore() {
        SecureSessionAuthzBinder binder = new SecureSessionAuthzBinder();
        SecureSession alice = authenticatedSession("alice", "a", "ra");
        SecureSession bob = authenticatedSession("bob", "b", "rb");

        binder.bind(alice);
        Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "alice");

        binder.wrap(bob, () ->
                Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "bob"));
        Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "alice");

        binder.clear();
        Assert.assertFalse(AuthzContext.obtain().isAuthenticated());
    }

    @Test
    public void inMemoryCookieStoreReadWriteClear() {
        InMemoryAuthzCookieStore store = new InMemoryAuthzCookieStore();
        Assert.assertTrue(store.get("SSN").isEmpty());

        store.put(AuthzCookie.sessionCookie("SSN", "abc"));
        Assert.assertEquals(store.get("SSN").orElse(null), "abc");
        Assert.assertTrue(store.getLastWrite("SSN").get().isHttpOnly());

        store.clear("SSN");
        Assert.assertTrue(store.get("SSN").isEmpty());
        Assert.assertEquals(store.getLastWrite("SSN").get().getMaxAgeSeconds(), 0);
    }

    @Test
    public void cookieRequestBinderBindsFromSessionIdCookie() {
        MapSecureSessionLoader loader = new MapSecureSessionLoader();
        SecureSession session = authenticatedSession("alice", "ssn-42", "remote-42");
        loader.put(session);

        InMemoryAuthzCookieStore cookies = new InMemoryAuthzCookieStore();
        cookies.seed("SSN", "ssn-42");

        SecureSessionAuthzBinder sessionBinder = new SecureSessionAuthzBinder();
        sessionBinder.getAdapter().setEntitlementResolver(
                id -> List.of(SimpleEntitlement.permission("vault/9")));

        CookieSessionAuthzRequestBinder requestBinder = new CookieSessionAuthzRequestBinder();
        requestBinder.setCookieStore(cookies);
        requestBinder.setSessionLoader(loader);
        requestBinder.setSessionBinder(sessionBinder);
        requestBinder.setCookieName("SSN");
        requestBinder.setCookieValueKind(CookieSessionAuthzRequestBinder.CookieValueKind.SESSION_ID);

        AuthzContext bound = requestBinder.bind();
        Assert.assertTrue(bound.isAuthenticated());
        Assert.assertEquals(bound.getIdentity().get().getUid(), "alice");
        Assert.assertTrue(bound.hasPermission("vault/9"));

        requestBinder.clear();
        Assert.assertFalse(AuthzContext.obtain().isAuthenticated());
    }

    @Test
    public void cookieRequestBinderBindsFromRemoteIdCookie() {
        MapSecureSessionLoader loader = new MapSecureSessionLoader();
        SecureSession session = authenticatedSession("bob", "ssn-7", "remote-7");
        loader.put(session);

        InMemoryAuthzCookieStore cookies = new InMemoryAuthzCookieStore();
        cookies.seed("RID", "remote-7");

        CookieSessionAuthzRequestBinder requestBinder = new CookieSessionAuthzRequestBinder();
        requestBinder.setCookieStore(cookies);
        requestBinder.setSessionLoader(loader);
        requestBinder.setCookieName("RID");
        requestBinder.setCookieValueKind(CookieSessionAuthzRequestBinder.CookieValueKind.REMOTE_ID);

        AuthzContext bound = requestBinder.bind();
        Assert.assertEquals(bound.getIdentity().get().getUid(), "bob");
    }

    @Test
    public void cookieRequestBinderAnonymousWhenCookieMissingOrUnknown() {
        CookieSessionAuthzRequestBinder requestBinder = new CookieSessionAuthzRequestBinder();
        requestBinder.setCookieStore(new InMemoryAuthzCookieStore());
        requestBinder.setSessionLoader(new MapSecureSessionLoader());

        Assert.assertFalse(requestBinder.bind().isAuthenticated());

        InMemoryAuthzCookieStore cookies = new InMemoryAuthzCookieStore();
        cookies.seed("SSN", "missing");
        requestBinder.setCookieStore(cookies);
        Assert.assertFalse(requestBinder.bind().isAuthenticated());
    }

    @Test
    public void writeAndClearSessionCookie() {
        InMemoryAuthzCookieStore cookies = new InMemoryAuthzCookieStore();
        CookieSessionAuthzRequestBinder requestBinder = new CookieSessionAuthzRequestBinder();
        requestBinder.setCookieStore(cookies);
        requestBinder.setCookieName("SSN");

        SecureSession session = authenticatedSession("alice", "ssn-1", "r-1");
        requestBinder.writeSessionCookie(session);
        Assert.assertEquals(cookies.get("SSN").orElse(null), "ssn-1");

        requestBinder.clearSessionCookie();
        Assert.assertTrue(cookies.get("SSN").isEmpty());
    }

    @Test
    public void secureSessionRemainsEntityNotAmbientHolder() {
        SecureSession session = authenticatedSession("alice", "s", "r");
        SecureSessionAuthzBinder binder = new SecureSessionAuthzBinder();
        binder.bind(session);

        Assert.assertNotSame(AuthzContext.obtain(), session);
        Assert.assertTrue(AuthzContext.obtain() instanceof AuthzContext);
        Assert.assertEquals(session.getIdentity().getUid(), "alice");
    }

    private static SecureSession authenticatedSession(String uid, String id, String remoteId) {
        SecureSession session = new SecureSession();
        session.setId(id);
        session.setRemoteId(remoteId);
        session.setSessionState(SecureSession.SessionState.VALIDATED);
        session.setAuthenticationState(SecureSession.AuthenticationState.AUTHENTICATED);
        Identity identity = new Identity();
        identity.setUid(uid);
        session.setIdentity(identity);
        session.setExpiresTs(new Date(System.currentTimeMillis() + 60_000));
        return session;
    }

    /** Test double SecureSessionLoader. */
    private static final class MapSecureSessionLoader implements SecureSessionLoader {
        private final Map<String, SecureSession> byId = new ConcurrentHashMap<>();
        private final Map<String, String> remoteToId = new ConcurrentHashMap<>();

        void put(SecureSession session) {
            byId.put(session.getId(), session);
            if (session.getRemoteId() != null) {
                remoteToId.put(session.getRemoteId(), session.getId());
            }
        }

        @Override
        public Optional<SecureSession> findBySessionId(String sessionId) {
            return Optional.ofNullable(byId.get(sessionId));
        }

        @Override
        public Optional<SecureSession> findByRemoteId(String remoteId) {
            String id = remoteToId.get(remoteId);
            return id == null ? Optional.empty() : findBySessionId(id);
        }
    }
}
