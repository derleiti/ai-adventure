package me.ailinux.adventure;

/** Foreground availability checks do not download or install an update. */
final class UpdateCheckPolicy {
    static final String ENABLED = "automatic_update_checks";
    static final String LAST_ATTEMPT = "automatic_update_last_attempt";
    private static final long PERIOD_MS = 24L * 60 * 60 * 1000;

    private UpdateCheckPolicy() {}

    static boolean due(boolean enabled, long lastAttempt, long now) {
        return enabled && now > 0
            && (lastAttempt <= 0 || now < lastAttempt || now - lastAttempt >= PERIOD_MS);
    }
}
