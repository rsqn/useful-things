package tech.rsqn.useful.things.authz.context;

import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.authz.models.Identity;

import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Map;

public class PermissionGateTest {

    private DefaultAuthzContextFactory factory;

    @BeforeMethod
    public void setUp() {
        factory = new DefaultAuthzContextFactory();
    }

    @Test
    public void shouldDenyWhenPlaceholderMissing() {
        AuthzContext context = authenticated("admin", "platform/*");
        PermissionDeniedException error = Assert.expectThrows(
                PermissionDeniedException.class,
                () -> PermissionGate.check(context, annotation(new String[] {"product/{productId}"}, "", -1), Map.of()));
        Assert.assertEquals(error.errorCode(), "error/permission-invalid");
        Assert.assertFalse(error.status().isPresent());
    }

    @Test
    public void shouldAllowWhenPlatformStarHeld() {
        AuthzContext context = authenticated("admin", "platform/*");
        PermissionGate.check(
                context,
                annotation(new String[] {"product/{productId}", "tenant/{tenantId}"}, "", -1),
                Map.of("productId", "slideparty", "tenantId", "acme"));
    }

    @Test
    public void shouldDenyWhenCallerHoldsOnlyTheProduct() {
        AuthzContext context = authenticated("product-admin", "product/slideparty");
        PermissionDeniedException error = Assert.expectThrows(
                PermissionDeniedException.class,
                () -> PermissionGate.check(
                        context,
                        annotation(new String[] {"product/{productId}", "tenant/{tenantId}"}, "error/nope", 409),
                        Map.of("productId", "slideparty", "tenantId", "acme")));
        Assert.assertEquals(error.errorCode(), "error/nope");
        Assert.assertEquals(error.status().orElseThrow(), Integer.valueOf(409));
    }

    @Test
    public void shouldAllowWhenProductAndTenantAreHeld() {
        AuthzContext context = authenticated("tenant-admin", "product/slideparty", "tenant/acme");
        PermissionGate.check(
                context,
                annotation(new String[] {"product/{productId}", "tenant/{tenantId}"}, "", -1),
                Map.of("productId", "slideparty", "tenantId", "acme"));
    }

    @Test
    public void shouldDenyWhenSubstitutedNameHasASecondSlash() {
        AuthzContext context = authenticated("admin", "platform/*");
        PermissionDeniedException error = Assert.expectThrows(
                PermissionDeniedException.class,
                () -> PermissionGate.check(
                        context,
                        annotation(new String[] {"product/{productId}"}, "", -1),
                        Map.of("productId", "slide/party")));
        Assert.assertEquals(error.errorCode(), "error/permission-invalid");
    }

    private AuthzContext authenticated(String uid, String... names) {
        Entitlement[] entitlements = new Entitlement[names.length];
        for (int i = 0; i < names.length; i++) {
            entitlements[i] = SimpleEntitlement.permission(names[i]);
        }
        Identity identity = new Identity();
        identity.setUid(uid);
        return factory.authenticated(
                identity,
                List.of(),
                AuthenticationStrength.PASSWORD,
                SimpleSecurityAttributes.empty(),
                List.of(entitlements));
    }

    private static RequiresPermission annotation(String[] allOf, String error, int status) {
        return new RequiresPermission() {
            @Override
            public String[] allOf() {
                return allOf;
            }

            @Override
            public int status() {
                return status;
            }

            @Override
            public String error() {
                return error;
            }

            @Override
            public Class<? extends Annotation> annotationType() {
                return RequiresPermission.class;
            }
        };
    }
}
