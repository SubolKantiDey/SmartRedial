package com.smartclinic.redial;

/** Pure policy: only an explicitly busy, never-connected call is eligible. */
public final class RetryPolicy {
    public static final int MAX_ATTEMPTS = 100;
    public static final int MIN_DELAY_SECONDS = 0;
    public static final int MAX_DELAY_SECONDS = 120;
    public static final long MAX_SESSION_MS = 20 * 60_000L;
    private RetryPolicy() {}
    public enum Result { BUSY, CONNECTED, OTHER }
    public static boolean canRetry(Result result, boolean enabled, boolean visible,
            int attempted, int limit, long elapsedMs, long delayMs) {
        return result == Result.BUSY && enabled && visible && attempted >= 1
                && attempted < limit && limit <= MAX_ATTEMPTS
                && elapsedMs >= 0 && delayMs >= MIN_DELAY_SECONDS * 1000L
                && delayMs <= MAX_DELAY_SECONDS * 1000L
                && elapsedMs < MAX_SESSION_MS && delayMs < MAX_SESSION_MS - elapsedMs;
    }
    public static boolean validConfig(int attempts, int delaySeconds) {
        return attempts >= 1 && attempts <= MAX_ATTEMPTS
                && delaySeconds >= MIN_DELAY_SECONDS && delaySeconds <= MAX_DELAY_SECONDS;
    }
}
