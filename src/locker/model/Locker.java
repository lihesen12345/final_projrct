package locker.model;

public class Locker {
    private final int id;
    private final LockerSize size;
    private boolean occupied;

    private String phone;

    private String pickupCode;
    private long storedAt;

    public Locker(int id, LockerSize size) {
        if (size == null) {
            throw new IllegalArgumentException("柜体规格不能为空");
        }
        if (!size.contains(id)) {
            throw new IllegalArgumentException("柜号 " + id + " 与规格 " + size.getLabel() + " 不匹配");
        }
        this.id = id;
        this.size = size;
    }

    public int getId() {
        return id;
    }

    public LockerSize getSize() {
        return size;
    }

    public boolean isOccupied() {
        return occupied;
    }

    public boolean isFree() {
        return !occupied;
    }

    public String getPhone() {
        return phone;
    }

    public String getPickupCode() {
        return pickupCode;
    }

    public long getStoredAt() {
        return storedAt;
    }

    public void occupy(String phone, String pickupCode, long storedAt) {
        if (occupied) {
            throw new IllegalStateException("柜体 " + id + " 已被占用，不能重复存件");
        }
        this.occupied = true;
        this.phone = phone;
        this.pickupCode = pickupCode;
        this.storedAt = storedAt;
    }

    public void release() {
        this.occupied = false;
        this.phone = null;
        this.pickupCode = null;
        this.storedAt = 0L;
    }

    @Override
    public String toString() {
        if (!occupied) {
            return "Locker{柜号=" + id + ", 规格=" + size.getLabel() + ", 空闲}";
        }
        return "Locker{柜号=" + id + ", 规格=" + size.getLabel() + ", 手机号=" + phone
                + ", 取件码=" + pickupCode + ", 存件时间=" + storedAt + "}";
    }
}
