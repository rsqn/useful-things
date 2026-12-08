package tech.rsqn.useful.things.authz.context;

import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.authz.models.Identity;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class AuthzContextTest {

    private DefaultAuthzContextFactory factory;

    @BeforeMethod
    public void setUp() {
        AuthzContextHolder.resetForTests();
        factory = new DefaultAuthzContextFactory();
        AuthzContextHolder.setFactory(factory);
    }

    @AfterMethod
    public void tearDown() {
        AuthzContextHolder.resetForTests();
    }

    @Test
    public void obtainNeverNullReturnsAnonymousWhenUnbound() {
        AuthzContext ctx = AuthzContext.obtain();
        Assert.assertNotNull(ctx);
        Assert.assertFalse(ctx.isAuthenticated());
        Assert.assertTrue(ctx.getIdentity().isEmpty());
        Assert.assertFalse(ctx.isActingOnBehalfOf());
        Assert.assertSame(ctx.getRootContext(), ctx);
    }

    @Test
    public void bindClearRestoreAmbient() {
        AuthzContext alice = authenticated("alice", SimpleEntitlement.permission("accounts/1"));
        AuthzContext.bind(alice);
        Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "alice");
        AuthzContext.clear();
        Assert.assertFalse(AuthzContext.obtain().isAuthenticated());
    }

    @Test
    public void wrapRestoresPreviousOnSuccessAndException() {
        AuthzContext alice = authenticated("alice", SimpleEntitlement.permission("accounts/1"));
        AuthzContext bob = authenticated("bob", SimpleEntitlement.permission("accounts/2"));
        AuthzContext.bind(alice);

        AuthzContext.wrap(bob, () ->
                Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "bob"));
        Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "alice");

        try {
            AuthzContext.wrap(bob, (Runnable) () -> {
                throw new IllegalStateException("boom");
            });
            Assert.fail("expected exception");
        } catch (IllegalStateException expected) {
            Assert.assertEquals(expected.getMessage(), "boom");
        }
        Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "alice");
    }

    @Test
    public void exactPermissionAndInScopeWildcard() {
        AuthzContext ctx = authenticated(
                "alice",
                SimpleEntitlement.permission("accounts/1234"),
                SimpleEntitlement.permission("orders/*"));

        Assert.assertTrue(ctx.hasPermission("accounts/1234"));
        Assert.assertFalse(ctx.hasPermission("accounts/9999"));
        Assert.assertTrue(ctx.hasPermission("orders/42"));
        Assert.assertTrue(ctx.hasPermission("orders/anything"));
        Assert.assertFalse(ctx.hasPermission("orders"));
        Assert.assertFalse(ctx.hasPermission("accounts/*"));
        Assert.assertTrue(ctx.hasPermission("orders/*"));
    }

    @Test
    public void bareScopeDoesNotImplyChildren() {
        AuthzContext ctx = authenticated("alice", SimpleEntitlement.permission("accounts"));
        Assert.assertTrue(ctx.hasPermission("accounts"));
        Assert.assertFalse(ctx.hasPermission("accounts/1234"));
        Assert.assertFalse(ctx.hasPermission("accounts/*"));
    }

    @Test(expectedExceptions = AuthzException.class)
    public void rejectsMultiSlashPermission() {
        AuthzContext ctx = authenticated("alice", SimpleEntitlement.permission("accounts/1"));
        ctx.hasPermission("a/b/c");
    }

    @Test
    public void parentPermissionWalkPolicies() {
        AuthzContext root = authenticated("root", SimpleEntitlement.permission("accounts/*"));
        AuthzContext child = factory.onBehalfOf(
                root, identity("child"), List.of(SimpleEntitlement.permission("orders/1")));

        Assert.assertTrue(child.hasPermission("orders/1"));
        // Safe default: EFFECTIVE_ONLY — parent privileges do not leak into delegate checks.
        Assert.assertFalse(child.hasPermission("accounts/99"));
        Assert.assertTrue(child.hasPermission(
                "accounts/99", ParentPermissionLookup.EFFECTIVE_THEN_PARENT));
        Assert.assertFalse(child.hasPermission(
                "accounts/99", ParentPermissionLookup.EFFECTIVE_ONLY));
        Assert.assertTrue(child.hasPermission(
                "accounts/99", ParentPermissionLookup.PARENT_ONLY));
        Assert.assertFalse(child.hasPermission(
                "orders/1", ParentPermissionLookup.PARENT_ONLY));
        Assert.assertFalse(child.getEntitlements().stream()
                .anyMatch(g -> g.getName().startsWith("accounts")));
    }

    @Test
    public void defaultHasPermissionDoesNotInheritParentPrivileges() {
        AuthzContext root = authenticated(
                "root",
                SimpleEntitlement.permission("act-on-behalf/*"),
                SimpleEntitlement.permission("accounts/*"));
        AuthzContext.bind(root);

        AuthzContext.actOnBehalfOf(identity("bob"), () -> {
            AuthzContext cur = AuthzContext.obtain();
            Assert.assertFalse(cur.hasPermission("accounts/1"));
            Assert.assertTrue(cur.hasPermission(
                    "accounts/1", ParentPermissionLookup.EFFECTIVE_THEN_PARENT));
        });
    }

    @Test
    public void nLevelActOnBehalfOfChain() throws Exception {
        AuthzContext root = authenticated(
                "root",
                SimpleEntitlement.permission("act-on-behalf/*"),
                SimpleEntitlement.permission("audit/read"));
        AuthzContext.bind(root);

        AtomicReference<String> deepest = new AtomicReference<>();
        AtomicInteger levels = new AtomicInteger();

        AuthzContext.actOnBehalfOf(identity("l1"), () -> {
            levels.incrementAndGet();
            Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "l1");
            Assert.assertTrue(AuthzContext.obtain().isActingOnBehalfOf());
            Assert.assertEquals(
                    AuthzContext.obtain().getParentContext().get().getIdentity().get().getUid(),
                    "root");

            AuthzContext.actOnBehalfOf(identity("l2"), () -> {
                levels.incrementAndGet();
                Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "l2");
                Assert.assertEquals(
                        AuthzContext.obtain().getParentContext().get().getIdentity().get().getUid(),
                        "l1");
                Assert.assertEquals(
                        AuthzContext.obtain().getRootContext().getIdentity().get().getUid(),
                        "root");
                Assert.assertFalse(AuthzContext.obtain().hasPermission("audit/read"));
                Assert.assertTrue(AuthzContext.obtain().hasPermission(
                        "audit/read", ParentPermissionLookup.EFFECTIVE_THEN_PARENT));

                AuthzContext.actOnBehalfOf(identity("l3"), () -> {
                    levels.incrementAndGet();
                    deepest.set(AuthzContext.obtain().getIdentity().get().getUid());
                    AuthzContext cur = AuthzContext.obtain();
                    Assert.assertEquals(cur.getIdentity().get().getUid(), "l3");
                    Assert.assertEquals(cur.getParentContext().get().getIdentity().get().getUid(), "l2");
                    Assert.assertEquals(
                            cur.getParentContext().get().getParentContext().get()
                                    .getIdentity().get().getUid(),
                            "l1");
                    Assert.assertEquals(cur.getRootContext().getIdentity().get().getUid(), "root");
                });
            });
        });

        Assert.assertEquals(levels.get(), 3);
        Assert.assertEquals(deepest.get(), "l3");
        Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "root");
        Assert.assertFalse(AuthzContext.obtain().isActingOnBehalfOf());
    }

    @Test
    public void actOnBehalfOfRestoresOnException() {
        AuthzContext root = authenticated("root", SimpleEntitlement.permission("act-on-behalf/*"));
        AuthzContext.bind(root);

        try {
            AuthzContext.actOnBehalfOf(identity("victim"), (Runnable) () -> {
                Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "victim");
                throw new RuntimeException("delegate failed");
            });
            Assert.fail("expected exception");
        } catch (RuntimeException expected) {
            Assert.assertEquals(expected.getMessage(), "delegate failed");
        }

        Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "root");
        Assert.assertFalse(AuthzContext.obtain().isActingOnBehalfOf());
    }

    @Test
    public void actOnBehalfOfContextOverloadLinksParent() {
        AuthzContext root = authenticated(
                "root",
                SimpleEntitlement.permission("act-on-behalf/bob"),
                SimpleEntitlement.permission("accounts/*"));
        AuthzContext.bind(root);

        AuthzContext template = DefaultAuthzContext.builder()
                .identity(identity("bob"))
                .authenticated(true)
                .authenticationStrength(AuthenticationStrength.PASSWORD)
                .entitlements(List.of(SimpleEntitlement.permission("orders/9")))
                .build();

        AuthzContext.actOnBehalfOf(template, () -> {
            AuthzContext cur = AuthzContext.obtain();
            Assert.assertEquals(cur.getIdentity().get().getUid(), "bob");
            Assert.assertTrue(cur.isActingOnBehalfOf());
            Assert.assertEquals(cur.getParentContext().get().getIdentity().get().getUid(), "root");
            Assert.assertTrue(cur.hasPermission("orders/9"));
            Assert.assertFalse(cur.hasPermission("accounts/1"));
            Assert.assertTrue(cur.hasPermission(
                    "accounts/1", ParentPermissionLookup.EFFECTIVE_THEN_PARENT));
        });
        Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "root");
    }

    @Test(expectedExceptions = AuthzException.class)
    public void actOnBehalfOfContextOverloadEnforcesPolicy() {
        AuthzContext root = authenticated("root", SimpleEntitlement.permission("accounts/*"));
        AuthzContext.bind(root);

        AuthzContext template = DefaultAuthzContext.builder()
                .identity(identity("bob"))
                .authenticated(true)
                .authenticationStrength(AuthenticationStrength.PASSWORD)
                .entitlements(List.of(SimpleEntitlement.permission("orders/9")))
                .build();

        AuthzContext.actOnBehalfOf(template, () -> {
        });
    }

    @Test(expectedExceptions = AuthzException.class)
    public void actOnBehalfOfFromAnonymousFailsFast() {
        AuthzContext.actOnBehalfOf(identity("x"), () -> {
        });
    }

    @Test(expectedExceptions = AuthzException.class)
    public void actOnBehalfOfWithoutPermissionFails() {
        AuthzContext root = authenticated("root", SimpleEntitlement.permission("accounts/1"));
        AuthzContext.bind(root);
        AuthzContext.actOnBehalfOf(identity("x"), () -> {
        });
    }

    @Test(expectedExceptions = AuthzException.class)
    public void chainDepthCapFailsFast() {
        AuthzContextHolder.setMaxChainDepth(2);
        AuthzContext root = authenticated("root", SimpleEntitlement.permission("act-on-behalf/*"));
        AuthzContext.bind(root);

        AuthzContext.actOnBehalfOf(identity("l1"), () ->
                AuthzContext.actOnBehalfOf(identity("l2"), () ->
                        AuthzContext.actOnBehalfOf(identity("l3"), () -> {
                        })));
    }

    @Test
    public void withTemporaryPrivilegesAddsEntitlementsAndRestores() {
        AuthzContext root = authenticated(
                "root",
                SimpleEntitlement.permission(DefaultAuthzContextFactory.ESCALATE_PERMISSION),
                SimpleEntitlement.permission("accounts/1"));
        AuthzContext.bind(root);

        Assert.assertFalse(AuthzContext.obtain().hasPermission("orders/99"));

        AuthzContext.withTemporaryPrivileges(
                List.of(SimpleEntitlement.permission("orders/99")),
                Duration.ofMinutes(1),
                () -> {
                    AuthzContext cur = AuthzContext.obtain();
                    Assert.assertEquals(cur.getIdentity().get().getUid(), "root");
                    Assert.assertTrue(cur.isActingOnBehalfOf());
                    Assert.assertTrue(cur.hasPermission("orders/99"));
                    Assert.assertTrue(cur.hasPermission("accounts/1"));
                });

        Assert.assertFalse(AuthzContext.obtain().isActingOnBehalfOf());
        Assert.assertFalse(AuthzContext.obtain().hasPermission("orders/99"));
    }

    @Test
    public void withTemporaryPrivilegesRestoresOnException() {
        AuthzContext root = authenticated(
                "root",
                SimpleEntitlement.permission(DefaultAuthzContextFactory.ESCALATE_PERMISSION));
        AuthzContext.bind(root);

        try {
            AuthzContext.withTemporaryPrivileges(
                    List.of(SimpleEntitlement.permission("orders/1")),
                    Duration.ofSeconds(30),
                    (Runnable) () -> {
                        throw new IllegalArgumentException("nope");
                    });
            Assert.fail("expected");
        } catch (IllegalArgumentException expected) {
            Assert.assertEquals(expected.getMessage(), "nope");
        }
        Assert.assertEquals(AuthzContext.obtain().getIdentity().get().getUid(), "root");
        Assert.assertFalse(AuthzContext.obtain().hasPermission("orders/1"));
    }

    @Test(expectedExceptions = AuthzException.class)
    public void temporaryPrivilegesRequireEscalate() {
        AuthzContext root = authenticated("root", SimpleEntitlement.permission("accounts/1"));
        AuthzContext.bind(root);
        AuthzContext.withTemporaryPrivileges(
                List.of(SimpleEntitlement.permission("x/1")), Duration.ofSeconds(1), () -> {
                });
    }

    @Test(expectedExceptions = AuthzException.class)
    public void temporaryPrivilegesRequirePositiveTtl() {
        AuthzContext root = authenticated(
                "root",
                SimpleEntitlement.permission(DefaultAuthzContextFactory.ESCALATE_PERMISSION));
        AuthzContext.bind(root);
        AuthzContext.withTemporaryPrivileges(
                List.of(SimpleEntitlement.permission("x/1")), Duration.ZERO, () -> {
                });
    }

    @Test
    public void hasAllAndAnyPermissions() {
        AuthzContext ctx = authenticated(
                "alice",
                SimpleEntitlement.permission("a/1"),
                SimpleEntitlement.permission("b/*"));
        Assert.assertTrue(ctx.hasAllPermissions("a/1", "b/2"));
        Assert.assertFalse(ctx.hasAllPermissions("a/1", "c/1"));
        Assert.assertTrue(ctx.hasAnyPermission("c/1", "b/9"));
        Assert.assertFalse(ctx.hasAnyPermission("c/1", "d/1"));
    }

    @Test
    public void identityResolverUsesConfiguredEntitlements() throws Exception {
        factory = DefaultAuthzContextFactory.withEntitlementsByUid(Map.of(
                "bob", List.of(SimpleEntitlement.permission("vault/7"))));
        AuthzContextHolder.setFactory(factory);

        AuthzContext root = authenticated("root", SimpleEntitlement.permission("act-on-behalf/bob"));
        AuthzContext.bind(root);

        String uid = AuthzContext.actOnBehalfOf(identity("bob"), () -> {
            Assert.assertTrue(AuthzContext.obtain().hasPermission("vault/7"));
            return AuthzContext.obtain().getIdentity().get().getUid();
        });
        Assert.assertEquals(uid, "bob");
    }

    @Test
    public void temporaryPrivilegesUseContextClockForTtl() {
        Instant fixedNow = Instant.parse("2026-01-15T12:00:00Z");
        Clock fixed = Clock.fixed(fixedNow, ZoneOffset.UTC);

        DefaultAuthzContext root = DefaultAuthzContext.builder()
                .identity(identity("root"))
                .authenticated(true)
                .authenticationStrength(AuthenticationStrength.PASSWORD)
                .entitlements(List.of(
                        SimpleEntitlement.permission(DefaultAuthzContextFactory.ESCALATE_PERMISSION)))
                .clock(fixed)
                .build();
        AuthzContext.bind(root);

        AuthzContext.withTemporaryPrivileges(
                List.of(SimpleEntitlement.permission("orders/1")),
                Duration.ofMinutes(2),
                () -> {
                    DefaultAuthzContext cur = (DefaultAuthzContext) AuthzContext.obtain();
                    Assert.assertEquals(cur.getClock(), fixed);
                    Assert.assertEquals(cur.getValidTo().orElseThrow(), fixedNow.plus(Duration.ofMinutes(2)));
                    Assert.assertTrue(cur.hasPermission("orders/1"));
                    Assert.assertTrue(cur.isAuthenticated());
                });
    }

    @Test(expectedExceptions = AuthzException.class)
    public void actOnBehalfOfRejectsExpiredChildUsingContextClock() {
        Instant fixedNow = Instant.parse("2026-01-15T12:00:00Z");
        Clock fixed = Clock.fixed(fixedNow, ZoneOffset.UTC);

        DefaultAuthzContext root = DefaultAuthzContext.builder()
                .identity(identity("root"))
                .authenticated(true)
                .authenticationStrength(AuthenticationStrength.PASSWORD)
                .entitlements(List.of(SimpleEntitlement.permission("act-on-behalf/bob")))
                .clock(fixed)
                .build();
        AuthzContext.bind(root);

        DefaultAuthzContext expiredChild = DefaultAuthzContext.builder()
                .identity(identity("bob"))
                .authenticated(true)
                .authenticationStrength(AuthenticationStrength.PASSWORD)
                .entitlements(List.of())
                .validTo(fixedNow.minusSeconds(1))
                .clock(fixed)
                .build();

        AuthzContext.actOnBehalfOf(expiredChild, () -> {
        });
    }

    private static Identity identity(String uid) {
        Identity id = new Identity();
        id.setUid(uid);
        return id;
    }

    private AuthzContext authenticated(String uid, Entitlement... entitlements) {
        return factory.authenticated(
                identity(uid),
                List.of(),
                AuthenticationStrength.PASSWORD,
                SimpleSecurityAttributes.empty(),
                List.of(entitlements));
    }
}
