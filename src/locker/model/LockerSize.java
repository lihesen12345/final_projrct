package locker.model;

public enum LockerSize {

    LARGE("大柜", 1, 30),
    MEDIUM("中柜", 31, 70),
    SMALL("小柜", 71, 100);

    private final String label;
    private final int firstId;
    private final int lastId;

    LockerSize(String label, int firstId, int lastId) {
        this.label = label;
        this.firstId = firstId;
        this.lastId = lastId;
    }

    public String getLabel() {
        return label;
    }

    public int getFirstId() {
        return firstId;
    }

    public int getLastId() {
        return lastId;
    }

    public int getCapacity() {
        return lastId - firstId + 1;
    }

    public boolean contains(int lockerId) {
        return lockerId >= firstId && lockerId <= lastId;
    }

    public static LockerSize ofLockerId(int lockerId) {
        for (LockerSize size : values()) {
            if (size.contains(lockerId)) {
                return size;
            }
        }
        return null;
    }

    public static LockerSize parse(String text) {
        if (text == null) {
            return null;
        }
        String value = text.strip();
        if (value.isEmpty()) {
            return null;
        }
        return switch (value) {
            case "1", "大", "大柜", "L", "l" -> LARGE;
            case "2", "中", "中柜", "M", "m" -> MEDIUM;
            case "3", "小", "小柜", "S", "s" -> SMALL;
            default -> null;
        };
    }
}
