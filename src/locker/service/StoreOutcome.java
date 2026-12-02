package locker.service;

import locker.model.Locker;

public final class StoreOutcome {

    public enum Reason {

        INVALID_PHONE,
        INVALID_SIZE,

        LOCKED,
        SIZE_FULL,

        CODE_GENERATION_FAILED,

        SAVE_FAILED
    }

    private final boolean success;

    private final Locker locker;

    private final Reason reason;

    private final String message;

    private StoreOutcome(boolean success, Locker locker, Reason reason, String message) {
        this.success = success;
        this.locker = locker;
        this.reason = reason;
        this.message = message;
    }

    public static StoreOutcome success(Locker locker, String message) {
        return new StoreOutcome(true, locker, null, message);
    }

    public static StoreOutcome failure(Reason reason, String message) {
        return new StoreOutcome(false, null, reason, message);
    }

    public boolean isSuccess() {
        return success;
    }

    public Locker getLocker() {
        return locker;
    }

    public Reason getReason() {
        return reason;
    }

    public String getMessage() {
        return message;
    }

    public String getPickupCode() {
        return locker == null ? null : locker.getPickupCode();
    }
}
