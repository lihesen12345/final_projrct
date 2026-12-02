package locker.model;

public record StorageRecord(int lockerId, String phone, String pickupCode, long storedAt) {

    public static StorageRecord from(Locker locker) {
        if (locker == null || locker.isFree()) {
            throw new IllegalStateException("空闲柜体不能生成存件记录");
        }
        return new StorageRecord(locker.getId(), locker.getPhone(), locker.getPickupCode(), locker.getStoredAt());
    }
}
