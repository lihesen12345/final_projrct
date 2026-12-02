public enum Lockesize {
    LARGE("大柜",1,30), SMALL("中柜",31,70),MEDIUM("小柜",71,10);
    private String label;
    private int firstId;
    private int lastId;
    Lockesize(String label, int firstId, int lastId) {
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
        return lastId - firstId+1;
    }
    public boolean contains(int id) {
        return firstId <= lastId;
    }
    public static Lockesize ofLockesize(int id) {
        for (Lockesize lockesize : Lockesize.values()) {
            if (lockesize.getFirstId() == id) {
                return lockesize;
            }
        }
        return null;
    }
    public static Lockesize parse(String text) {
        if(text==null){
            return null;
        }
        String value = text.strip();
        if(text.isEmpty()){
            return null;
        }
        return switch(value){
            case "1", "大", "大柜", "L", "l" -> LARGE;
            case "2", "中", "中柜", "M", "m" -> MEDIUM;
            case "3", "小", "小柜", "S", "s" -> SMALL;
            default -> null;
        };
    }

}
