package locker.app;

import locker.model.Locker;
import locker.model.LockerSize;
import locker.service.LockerManager;
import locker.service.PickupOutcome;
import locker.service.StoreOutcome;
import locker.storage.LockerRepository;
import locker.util.TextTable;
import locker.util.TimeFormats;
import locker.util.Validators;

import java.nio.file.Files;
import java.util.List;
import java.util.Optional;

public final class ConsoleApp {
    private static final String ADMIN_PASSWORD = "admin123";
    private static final int BANNER_WIDTH = 46;

    private final ConsoleIO io;

    private final LockerManager manager;
    public ConsoleApp(ConsoleIO io, LockerManager manager) {
        this.io = io;
        this.manager = manager;
    }

    public static void main(String[] args) {
        ConsoleIO io = new ConsoleIO();
        try {
            LockerManager manager = new LockerManager(new LockerRepository());
            manager.initialize();
            new ConsoleApp(io, manager).run();
        } catch (RuntimeException | Error e) {
            io.println();
            io.println("[异常] 程序遇到未预期的问题，已安全退出：" + e);
        }
    }

    public void run() {
        printBanner();
        printStartupStatus();
        while (true) {
            printMainMenu();
            String choice = io.readLine("请选择：");
            if (choice == null) {
                io.println();
                io.println("输入已结束，程序正常退出。");
                return;
            }
            switch (choice.strip()) {
                case "1" -> handleStore();
                case "2" -> handlePickup();
                case "3" -> handleMyRecords();
                case "4" -> handleAdmin();
                case "0" -> {
                    io.println();
                    io.println("柜门已关好，感谢使用，再见。");
                    return;
                }
                default -> io.println("[提示] 无效选项，请输入 0-4 之间的数字。");
            }
        }
    }

    private void handleStore() {
        section("普通用户 · 存件");
        String phone = readPhone("输入 0 返回主菜单");
        if (phone == null) {
            return;
        }
        if (!Validators.isValidPhone(phone)) {
            io.println("[失败] 手机号格式错误：必须是 11 位纯数字。");
            return;
        }
        long lockedMillis = manager.lockRemainingMillis(phone);
        if (lockedMillis > 0L) {
            printLockedNotice(phone);
            return;
        }

        io.println("包裹尺寸：1. 大柜（1-30 号）  2. 中柜（31-70 号）  3. 小柜（71-100 号）");
        String sizeText = io.readLine("请选择包裹尺寸（1/2/3，输入 0 返回主菜单）：");
        if (sizeText == null) {
            return;
        }
        if ("0".equals(sizeText.strip())) {
            return;
        }
        LockerSize size = LockerSize.parse(sizeText);
        if (size == null) {
            io.println("[失败] 无效的尺寸，请输入 1（大）、2（中）或 3（小）。");
            return;
        }

        StoreOutcome outcome = manager.store(phone, size);
        if (!outcome.isSuccess()) {

            String prefix = outcome.getReason() == StoreOutcome.Reason.LOCKED ? "[锁定] " : "[失败] ";
            io.println(prefix + outcome.getMessage());
            return;
        }
        Locker locker = outcome.getLocker();
        io.println("[成功] " + outcome.getMessage());
        io.println("       柜号：" + locker.getId() + "（" + locker.getSize().getLabel() + "）");
        io.println("       取件码：" + locker.getPickupCode());
        io.println("       手机号：" + locker.getPhone());
        io.println("       存件时间：" + TimeFormats.format(locker.getStoredAt()));
        io.println("       提示：取件码为 6 位数字与大写字母混合，取件时大小写不敏感。");
    }

    private void handlePickup() {
        section("普通用户 · 取件");
        String phone = readPhone("输入 0 返回主菜单");
        if (phone == null) {
            return;
        }
        if (!Validators.isValidPhone(phone)) {
            io.println("[失败] 手机号格式错误：必须是 11 位纯数字。");
            return;
        }
        long lockedMillis = manager.lockRemainingMillis(phone);
        if (lockedMillis > 0L) {
            printLockedNotice(phone);
            return;
        }

        String code = io.readLine("请输入 6 位取件码（输入 0 返回主菜单）：");
        if (code == null) {
            return;
        }
        if ("0".equals(code.strip())) {
            return;
        }

        PickupOutcome outcome = manager.pickup(phone, code);
        if (outcome.isSuccess()) {
            io.println("[成功] " + outcome.getMessage());
            io.println("       柜号：" + outcome.getLocker().getId()
                    + "（" + outcome.getLocker().getSize().getLabel() + "）");
            io.println("       取件码：" + outcome.getPickupCode() + "（已失效）");
            io.println("       该柜体已恢复空闲，存件记录已从数据文件移除。");
            return;
        }
        switch (outcome.getReason()) {
            case LOCKED -> {
                io.println("[锁定] " + outcome.getMessage());
                io.println("       本次为该手机号第 " + outcome.getFailureCount() + " 次输错取件码。");
            }
            case CODE_NOT_FOUND -> {
                io.println("[失败] " + outcome.getMessage());
                io.println("       这是第 " + outcome.getFailureCount() + " 次输错，还可尝试 "
                        + outcome.getRemainingAttempts() + " 次。");
            }
            default -> io.println("[失败] " + outcome.getMessage());
        }
    }

    private void handleMyRecords() {
        section("普通用户 · 我的存件记录");
        String phone = readPhone("输入 0 返回主菜单");
        if (phone == null) {
            return;
        }
        if (!Validators.isValidPhone(phone)) {
            io.println("[失败] 手机号格式错误：必须是 11 位纯数字。");
            return;
        }
        long lockedMillis = manager.lockRemainingMillis(phone);
        if (lockedMillis > 0L) {
            printLockedNotice(phone);
            return;
        }

        List<Locker> records = manager.findRecordsByPhone(phone);
        if (records.isEmpty()) {
            io.println("[提示] 手机号 " + phone + " 当前没有未取件的存件记录。");
            return;
        }
        TextTable table = new TextTable("柜号", "规格", "取件码", "存件时间");
        for (Locker locker : records) {
            table.addRow(String.valueOf(locker.getId()), locker.getSize().getLabel(),
                    locker.getPickupCode(), TimeFormats.format(locker.getStoredAt()));
        }
        io.println("手机号 " + phone + " 共 " + records.size() + " 条未取件记录：");
        io.println(table.render());
    }

    private void handleAdmin() {
        section("管理员入口");
        String password = io.readLine("请输入管理员密码（输入 0 返回主菜单）：");
        if (password == null) {
            return;
        }
        if ("0".equals(password.strip())) {
            return;
        }
        if (!ADMIN_PASSWORD.equals(password.strip())) {
            io.println("[失败] 管理员密码错误，已返回主菜单。");
            return;
        }
        io.println("[成功] 管理员验证通过。");

        while (true) {
            io.println();
            io.println("--- 管理员菜单 ---");
            io.println("  1. 查看全部柜体状态");
            io.println("  2. 按柜号查询存件时间");
            io.println("  0. 返回主菜单");
            String choice = io.readLine("请选择：");
            if (choice == null) {
                return;
            }
            switch (choice.strip()) {
                case "1" -> printAllLockers();
                case "2" -> queryLockerById();
                case "0" -> {
                    return;
                }
                default -> io.println("[提示] 无效选项，请输入 0-2 之间的数字。");
            }
        }
    }

    private void printAllLockers() {
        List<Locker> all = manager.getAllLockers();
        TextTable table = new TextTable("柜号", "规格", "状态", "手机号", "取件码", "存件时间");
        for (Locker locker : all) {
            if (locker.isOccupied()) {
                table.addRow(String.valueOf(locker.getId()), locker.getSize().getLabel(), "占用",
                        locker.getPhone(), locker.getPickupCode(), TimeFormats.format(locker.getStoredAt()));
            } else {
                table.addRow(String.valueOf(locker.getId()), locker.getSize().getLabel(), "空闲",
                        TimeFormats.EMPTY, TimeFormats.EMPTY, TimeFormats.EMPTY);
            }
        }
        io.println();
        io.println("全部柜体状态（共 " + all.size() + " 个，空闲柜体的关联信息显示为 " + TimeFormats.EMPTY + "）：");
        io.println(table.render());
        io.println("统计：大柜 " + LockerSize.LARGE.getCapacity() + " 个（占用 "
                + manager.getOccupiedCount(LockerSize.LARGE) + "），中柜 "
                + LockerSize.MEDIUM.getCapacity() + " 个（占用 " + manager.getOccupiedCount(LockerSize.MEDIUM)
                + "），小柜 " + LockerSize.SMALL.getCapacity() + " 个（占用 "
                + manager.getOccupiedCount(LockerSize.SMALL) + "）");
    }

    private void queryLockerById() {
        String input = io.readLine("请输入柜号（1-100，输入 0 返回）：");
        if (input == null) {
            return;
        }
        String text = input.strip();
        if ("0".equals(text)) {
            return;
        }
        if (!Validators.isDigits(text)) {
            io.println("[失败] 柜号必须是数字。");
            return;
        }
        int lockerId;
        try {
            lockerId = Integer.parseInt(text);
        } catch (NumberFormatException e) {
            io.println("[失败] 柜号数值超出范围。");
            return;
        }
        Optional<Locker> maybe = manager.findLocker(lockerId);
        if (maybe.isEmpty()) {
            io.println("[失败] 无效柜号：柜号范围是 1-" + LockerManager.LOCKER_COUNT + "。");
            return;
        }
        Locker locker = maybe.get();
        if (locker.isFree()) {
            io.println("[提示] " + lockerId + " 号柜（" + locker.getSize().getLabel()
                    + "）当前为空闲，没有存件时间。");
            return;
        }
        io.println("柜号：" + locker.getId() + "（" + locker.getSize().getLabel() + "）");
        io.println("手机号：" + locker.getPhone());
        io.println("取件码：" + locker.getPickupCode());
        io.println("存件时间：" + TimeFormats.format(locker.getStoredAt()) + "（精确到秒）");
    }

    private void printBanner() {
        String line = "+" + "-".repeat(BANNER_WIDTH - 2) + "+";
        io.println(line);
        io.println("|" + TextTable.center("智能快递柜 · 自助服务终端", BANNER_WIDTH - 2) + "|");
        io.println("|" + TextTable.center("存件 / 取件 / 记录查询 / 柜体管理", BANNER_WIDTH - 2) + "|");
        io.println(line);
    }

    private void printStartupStatus() {
        if (manager.getStartupNotice() != null) {
            io.println("[警告] 历史数据加载失败：" + manager.getStartupNotice());
            if (manager.getCorruptBackupPath() != null) {
                io.println("       已将损坏文件备份为 "
                        + manager.getCorruptBackupPath().getFileName());
            }
            io.println("       已启用全新的初始状态（100 个柜体全部空闲）。");
        }
        String fileName = manager.getDataFile().getFileName().toString();
        int occupied = manager.getOccupiedCount();
        String state;
        if (occupied > 0) {
            state = "已从 " + fileName + " 恢复 " + occupied + " 条占用记录";
        } else if (Files.exists(manager.getDataFile())) {
            state = fileName + " 无占用记录（使用初始状态）";
        } else {
            state = "暂无历史文件，使用初始状态";
        }
        io.println("[状态] 数据文件：" + fileName + "，" + state);
        io.println("[状态] 柜体：共 " + LockerManager.LOCKER_COUNT + " 个，空闲 "
                + (LockerManager.LOCKER_COUNT - occupied) + " 个，占用 " + occupied + " 个");
    }

    private void printMainMenu() {
        io.println();
        io.println("+--------------------------------------------+");
        io.println("|               主  菜  单                   |");
        io.println("+--------------------------------------------+");
        io.println("  1. 存件（普通用户）");
        io.println("  2. 取件（普通用户）");
        io.println("  3. 我的存件记录（普通用户）");
        io.println("  4. 管理员入口");
        io.println("  0. 退出");
        io.println("+--------------------------------------------+");
    }

    private void section(String title) {
        io.println();
        io.println("【" + title + "】");
    }

    private void printLockedNotice(String phone) {
        io.println("[锁定] 该手机号因连续输错取件码已被锁定，剩余 "
                + manager.lockRemainingSeconds(phone) + " 秒，请稍后再试。");
    }

    private String readPhone(String hint) {
        String prompt = "请输入 11 位手机号" + (hint == null || hint.isEmpty() ? "" : "（" + hint + "）") + "：";
        String input = io.readLine(prompt);
        if (input == null) {
            return null;
        }
        String phone = input.strip();
        return phone.isEmpty() || "0".equals(phone) ? null : phone;
    }
}
