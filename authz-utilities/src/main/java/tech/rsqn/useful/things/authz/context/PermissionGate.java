package tech.rsqn.useful.things.authz.context;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runs a {@link RequiresPermission} annotation against the entitlements already on the context.
 * Does not read a database. Does not change {@link PermissionMatcher}.
 */
public final class PermissionGate {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z0-9_]+)}");
    private static final String INVALID = "error/permission-invalid";
    private static final String DENIED = "error/permission-denied";

    private PermissionGate() {
    }

    public static void check(AuthzContext context, RequiresPermission annotation, Map<String, String> requestValues) {
        if (context == null) {
            throw new IllegalArgumentException("context is required");
        }
        if (annotation == null) {
            throw new IllegalArgumentException("annotation is required");
        }
        String[] required = annotation.allOf();
        if (required == null || required.length == 0) {
            throw denied(INVALID, null, "annotation allOf is empty");
        }
        String[] resolved = new String[required.length];
        for (int i = 0; i < required.length; i++) {
            resolved[i] = substitute(required[i], requestValues == null ? Map.of() : requestValues);
        }
        if (context.hasPermission("platform/admin")) {
            return;
        }
        for (String permission : resolved) {
            if (!context.hasPermission(permission)) {
                throw denied(errorCode(annotation), status(annotation), "missing entitlement: " + permission);
            }
        }
    }

    private static String substitute(String template, Map<String, String> requestValues) {
        if (template == null || template.isBlank()) {
            throw denied(INVALID, null, "annotation permission is blank");
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder resolved = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = requestValues.get(key);
            if (value == null || value.isBlank()) {
                throw denied(INVALID, null, "missing request value: " + key);
            }
            matcher.appendReplacement(resolved, Matcher.quoteReplacement(value.trim()));
        }
        matcher.appendTail(resolved);
        return legalEntitlement(resolved.toString());
    }

    private static String legalEntitlement(String raw) {
        String trimmed = raw.trim();
        if (trimmed.contains("**") || trimmed.indexOf('*') != trimmed.lastIndexOf('*')) {
            throw denied(INVALID, null, "entitlement name must not contain '**': " + trimmed);
        }
        int slash = trimmed.indexOf('/');
        if (slash < 0 || trimmed.indexOf('/', slash + 1) >= 0) {
            throw denied(INVALID, null, "entitlement name must contain one '/': " + trimmed);
        }
        if (trimmed.substring(0, slash).isBlank() || trimmed.substring(slash + 1).isBlank()) {
            throw denied(INVALID, null, "entitlement name has a blank side: " + trimmed);
        }
        return trimmed;
    }

    private static String errorCode(RequiresPermission annotation) {
        String error = annotation.error();
        if (error == null || error.isBlank()) {
            return DENIED;
        }
        return error.trim();
    }

    private static Integer status(RequiresPermission annotation) {
        int status = annotation.status();
        if (status < 0) {
            return null;
        }
        return status;
    }

    private static PermissionDeniedException denied(String errorCode, Integer status, String message) {
        return new PermissionDeniedException(errorCode, status, message);
    }
}
