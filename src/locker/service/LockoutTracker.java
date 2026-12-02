package locker.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

public final class LockoutTracker {

    private final int maxFailures;

    private final long lockDurationMillis;

    private final LongSupplier clock;
    private final Map<String, State> states = new HashMap<>();
    private static final class State {
        private int failures;

        private long lockedUntil;
    }

    public LockoutTracker(int maxFailures, long lockDurationMillis, LongSupplier clock) {
        if (maxFailures <= 0) {
            throw new IllegalArgumentException("最大错误次数必须大于 0");
        }
        if (lockDurationMillis < 0) {
            throw new IllegalArgumentException("锁定时长不能为负数");
        }
        this.maxFailures = maxFailures;
        this.lockDurationMillis = lockDurationMillis;
        this.clock = Objects.requireNonNull(clock, "时间源不能为空");
    }

    public synchronized boolean isLocked(String phone) {
        return lockRemainingMillis(phone) > 0L;
    }

    public synchronized long lockRemainingMillis(String phone) {
        if (phone == null) {
            return 0L;
        }
        State state = states.get(phone);
        if (state == null || state.lockedUntil == 0L) {
            return 0L;
        }
        long now = clock.getAsLong();
        if (now >= state.lockedUntil) {
            states.remove(phone);
            return 0L;
        }
        return state.lockedUntil - now;
    }

    public synchronized int recordFailure(String phone) {
        if (phone == null) {
            return 0;
        }
        if (lockRemainingMillis(phone) > 0L) {
            return failureCount(phone);
        }
        State state = states.computeIfAbsent(phone, key -> new State());
        state.failures++;
        if (state.failures >= maxFailures) {
            state.lockedUntil = clock.getAsLong() + lockDurationMillis;
        }
        return state.failures;
    }

    public synchronized int failureCount(String phone) {
        if (phone == null) {
            return 0;
        }
        State state = states.get(phone);
        return state == null ? 0 : state.failures;
    }

    public synchronized int remainingAttempts(String phone) {
        return Math.max(0, maxFailures - failureCount(phone));
    }

    public synchronized void reset(String phone) {
        if (phone != null) {
            states.remove(phone);
        }
    }

    public synchronized void resetAll() {
        states.clear();
    }

    public int getMaxFailures() {
        return maxFailures;
    }

    public long getLockDurationMillis() {
        return lockDurationMillis;
    }

    public static long toDisplaySeconds(long millis) {
        if (millis <= 0L) {
            return 0L;
        }
        return (millis + 999L) / 1000L;
    }
}
