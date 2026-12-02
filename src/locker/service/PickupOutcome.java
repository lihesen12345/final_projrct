package locker.service;

import locker.model.Locker;

public final class PickupOutcome {

    public enum Reason {

        INVALID_PHONE,

        LOCKED,

        CODE_NOT_FOUND,

        SAVE_FAILED
    }

    private final boolean success;

    private final Locker locker;

    private final String pickupCode;

    private final Reason reason;

    private final String message;

    private final int failureCount;

    private final int remainingAttempts;

    private final long lockSecondsRemaining;

    private PickupOutcome(boolean success, Locker locker, String pickupCode, Reason reason, String message,
                          int failureCount, int remainingAttempts, long lockSecondsRemaining) {
        this.success = success;
        this.locker = locker;
        this.pickupCode = pickupCode;
        this.reason = reason;
        this.message = message;
        this.failureCount = failureCount;
        this.remainingAttempts = remainingAttempts;
        this.lockSecondsRemaining = lockSecondsRemaining;
    }

    public static PickupOutcome success(Locker locker, String pickupCode, String message) {
        return new PickupOutcome(true, locker, pickupCode, null, message, 0, 0, 0L);
    }

    public static PickupOutcome invalidPhone(String message) {
        return new PickupOutcome(false, null, null, Reason.INVALID_PHONE, message, 0, 0, 0L);
    }

    public static PickupOutcome locked(String message, int failureCount, long lockSecondsRemaining) {
        return new PickupOutcome(false, null, null, Reason.LOCKED, message,
                failureCount, 0, lockSecondsRemaining);
    }

    public static PickupOutcome codeNotFound(String message, int failureCount, int remainingAttempts) {
        return new PickupOutcome(false, null, null, Reason.CODE_NOT_FOUND, message,
                failureCount, remainingAttempts, 0L);
    }

    public static PickupOutcome saveFailed(String message) {
        return new PickupOutcome(false, null, null, Reason.SAVE_FAILED, message, 0, 0, 0L);
    }

    public boolean isSuccess() {
        return success;
    }

    public Locker getLocker() {
        return locker;
    }

    public String getPickupCode() {
        return pickupCode;
    }

    public Reason getReason() {
        return reason;
    }

    public String getMessage() {
        return message;
    }

    public int getFailureCount() {
        return failureCount;
    }

    public int getRemainingAttempts() {
        return remainingAttempts;
    }

    public long getLockSecondsRemaining() {
        return lockSecondsRemaining;
    }
}
