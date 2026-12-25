package io.github.angle084.weatherbridge.hook;

import java.util.Locale;
import io.github.angle084.weatherbridge.Contract;

/** One synchronous map eligibility query per layout pass. Use a separate instance per feature. */
final class AqiWindow {
    private final ThreadLocal<Boolean> pending = new ThreadLocal<>();

    @FunctionalInterface
    interface Call { Object run() throws Throwable; }

    Object duringLayout(boolean enabled, Call original) throws Throwable {
        Boolean outer = pending.get();
        pending.set(enabled);
        try {
            return original.run();
        } finally {
            if (outer == null) pending.remove();
            else pending.set(outer);
        }
    }

    boolean active() { return Boolean.TRUE.equals(pending.get()); }

    boolean take(String packageName, long version, Locale locale) {
        return take(packageName, version, locale == null || Locale.SIMPLIFIED_CHINESE.equals(locale));
    }

    boolean take(String packageName, long version, boolean alreadySimplified) {
        if (!active()) return false;
        pending.set(false);
        return Contract.CORE.equals(packageName) && version == Contract.CORE_VERSION && !alreadySimplified;
    }
}
