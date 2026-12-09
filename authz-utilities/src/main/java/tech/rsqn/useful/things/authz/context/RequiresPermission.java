package tech.rsqn.useful.things.authz.context;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Every value in {@link #allOf()} must pass {@link AuthzContext#hasPermission(String)}
 * after {@code {param}} is filled from the request. {@code platform/admin} (including
 * a held {@code platform/*}) satisfies the annotation without those checks.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface RequiresPermission {

    String[] allOf();

    /**
     * HTTP status for the handler to write. {@code -1} means the annotation set none.
     */
    int status() default -1;

    /**
     * Error code for the handler to write. Blank means {@code error/permission-denied}.
     */
    String error() default "";
}
