package com.campusflow.common.tenancy;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

/**
 * Holds the data-access scope of the current thread. Every pooled JDBC
 * connection is stamped with this scope (see {@link TenantAwareDataSource}),
 * and PostgreSQL row-level security filters rows accordingly.
 */
public final class TenantContext {

    public enum Kind { NONE, TENANT, PLATFORM, SYSTEM }

    public record Scope(Kind kind, UUID institutionId) {
        public String dbValue() {
            return switch (kind) {
                case TENANT -> institutionId.toString();
                case PLATFORM -> "PLATFORM";
                case SYSTEM -> "*";
                case NONE -> "";
            };
        }
    }

    private static final Scope NONE = new Scope(Kind.NONE, null);
    private static final ThreadLocal<Scope> CURRENT = ThreadLocal.withInitial(() -> NONE);

    private TenantContext() {}

    public static Scope current() { return CURRENT.get(); }

    public static UUID requireInstitutionId() {
        Scope s = CURRENT.get();
        if (s.kind() != Kind.TENANT) {
            throw new IllegalStateException("No institution in the current request context");
        }
        return s.institutionId();
    }

    public static void setTenant(UUID institutionId) { CURRENT.set(new Scope(Kind.TENANT, institutionId)); }
    public static void setPlatform() { CURRENT.set(new Scope(Kind.PLATFORM, null)); }
    public static void clear() { CURRENT.set(NONE); }

    /** Runs trusted system work (schedulers, seeding, verified webhooks) across tenants. */
    public static <T> T asSystem(Supplier<T> work) { return with(new Scope(Kind.SYSTEM, null), work); }

    public static void asSystem(Runnable work) { with(new Scope(Kind.SYSTEM, null), () -> { work.run(); return null; }); }

    public static <T> T asTenant(UUID institutionId, Supplier<T> work) { return with(new Scope(Kind.TENANT, institutionId), work); }

    public static void asTenant(UUID institutionId, Runnable work) {
        with(new Scope(Kind.TENANT, institutionId), () -> { work.run(); return null; });
    }

    public static <T> T call(Scope scope, Callable<T> work) throws Exception {
        Scope previous = CURRENT.get();
        CURRENT.set(scope);
        try { return work.call(); } finally { CURRENT.set(previous); }
    }

    private static <T> T with(Scope scope, Supplier<T> work) {
        Scope previous = CURRENT.get();
        CURRENT.set(scope);
        try { return work.get(); } finally { CURRENT.set(previous); }
    }
}
