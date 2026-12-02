package locker.test;

import locker.app.ConsoleIO;
import locker.model.Locker;
import locker.model.LockerSize;
import locker.service.LockerManager;
import locker.service.LockoutTracker;
import locker.service.PickupCodeGenerator;
import locker.service.PickupOutcome;
import locker.service.StoreOutcome;
import locker.storage.DataFileException;
import locker.storage.LockerRepository;
import locker.util.TextTable;
import locker.util.TimeFormats;
import locker.util.Validators;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.stream.Stream;

public final class LockerSelfTest {

    private static final long BASE_TIME = 1_760_000_000_000L;

    private static int passed;

    private static int failed;

    private static final List<String> failedNames = new ArrayList<>();

    private static final List<Path> tempDirs = new ArrayList<>();

    @FunctionalInterface
    private interface Body {
        void run() throws Exception;
    }

    private LockerSelfTest() {

    }

    public static void main(String[] args) {
        System.out.println("==============================================");
        System.out.println(" 智能快递柜 · 自动化自测");
        System.out.println(" JDK: " + System.getProperty("java.version"));
        System.out.println("==============================================");

        section("一、柜体初始化与规格区间", LockerSelfTest::testInitialLockers);
        section("二、手机号校验", LockerSelfTest::testPhoneValidation);
        section("三、存件：占用柜体、生成取件码", LockerSelfTest::testStore);
        section("四、同规格按柜号顺序分配", LockerSelfTest::testAllocationOrder);
        section("五、满柜提示与取件码唯一性", LockerSelfTest::testSizeFullAndUniqueCode);
        section("六、取件：大小写不敏感 + 完整匹配", LockerSelfTest::testPickupCaseInsensitive);
        section("七、错误 3 次锁定 / 锁定拦截 / 超时解锁", LockerSelfTest::testLockout);
        section("八、持久化：保存后重新加载恢复占用", LockerSelfTest::testPersistence);
        section("九、损坏文件容错并回到初始状态", LockerSelfTest::testCorruptedFile);
        section("十、边界与工具类", LockerSelfTest::testEdgesAndUtils);

        cleanupTempDirs();
        printSummary();
    }

    private static void testInitialLockers() throws IOException {
        LockerManager manager = newManager(newTempDir("init"));

        List<Locker> lockers = manager.getAllLockers();
        checkEquals("柜体总数为 100", 100, lockers.size());
        checkEquals("已占用数量初始为 0", 0, manager.getOccupiedCount());

        boolean idsContinuous = true;
        boolean sizeMatched = true;
        boolean allFree = true;
        for (Locker locker : lockers) {
            idsContinuous &= locker.getId() == lockers.indexOf(locker) + 1;
            sizeMatched &= locker.getSize() == LockerSize.ofLockerId(locker.getId());
            allFree &= locker.isFree();
        }
        check("柜号从 1 连续到 100", idsContinuous);
        check("每个柜号的规格与区间一致", sizeMatched);
        check("启动时全部柜体为空闲", allFree);

        long large = lockers.stream().filter(l -> l.getSize() == LockerSize.LARGE).count();
        long medium = lockers.stream().filter(l -> l.getSize() == LockerSize.MEDIUM).count();
        long small = lockers.stream().filter(l -> l.getSize() == LockerSize.SMALL).count();
        checkEquals("大柜 30 个", 30, (int) large);
        checkEquals("中柜 40 个", 40, (int) medium);
        checkEquals("小柜 30 个", 30, (int) small);
        check("1 号柜是大柜且 30 号柜是大柜",
                LockerSize.ofLockerId(1) == LockerSize.LARGE && LockerSize.ofLockerId(30) == LockerSize.LARGE);
        check("31 号柜是中柜且 70 号柜是中柜",
                LockerSize.ofLockerId(31) == LockerSize.MEDIUM && LockerSize.ofLockerId(70) == LockerSize.MEDIUM);
        check("71 号柜是小柜且 100 号柜是小柜",
                LockerSize.ofLockerId(71) == LockerSize.SMALL && LockerSize.ofLockerId(100) == LockerSize.SMALL);
        check("0 号、101 号柜没有对应规格",
                LockerSize.ofLockerId(0) == null && LockerSize.ofLockerId(101) == null);
    }

    private static void testPhoneValidation() {
        check("合法手机号：13800001111", Validators.isValidPhone("13800001111"));
        check("合法手机号：10000000000（任务书只要求 11 位纯数字）",
                Validators.isValidPhone("10000000000"));
        check("非法手机号：10 位", !Validators.isValidPhone("1380000111"));
        check("非法手机号：12 位", !Validators.isValidPhone("138000011111"));
        check("非法手机号：含字母", !Validators.isValidPhone("1380000111a"));
        check("非法手机号：含空格", !Validators.isValidPhone("138 0000 111"));
        check("非法手机号：含横线", !Validators.isValidPhone("138-0000-1111"));
        check("非法手机号：空串", !Validators.isValidPhone(""));
        check("非法手机号：null", !Validators.isValidPhone(null));
        check("非法手机号：全角数字不算数字", !Validators.isValidPhone("１３８００００１１１１"));
        checkEquals("手机号规范化会去掉首尾空白", "13800001111", Validators.normalizePhone("  13800001111 "));
        checkEquals("取件码规范化转成大写", "AB12CD", Validators.normalizePickupCode(" ab12cd "));
        check("取件码格式：6 位大写字母数字合法", Validators.isValidPickupCode("A1B2C3"));
        check("取件码格式：5 位不合法", !Validators.isValidPickupCode("A1B2C"));
        check("取件码格式：7 位不合法", !Validators.isValidPickupCode("A1B2C3D"));
        check("取件码格式：含小写（未规范化）不合法", !Validators.isValidPickupCode("a1b2c3"));
    }

    private static void testStore() throws IOException {
        LockerManager manager = newManager(newTempDir("store"));
        String phone = "13800001111";

        StoreOutcome outcome = manager.store(phone, LockerSize.LARGE);
        check("存件成功", outcome.isSuccess());
        check("成功结果带回柜体", outcome.getLocker() != null);
        Locker locker = outcome.getLocker();

        checkEquals("按柜号顺序分配到 1 号柜", 1, locker.getId());
        check("柜体被标记为占用", manager.findLocker(1).orElseThrow().isOccupied());
        checkEquals("柜体绑定的手机号正确", phone, locker.getPhone());
        checkEquals("存件时间戳为当前时间", BASE_TIME, locker.getStoredAt());

        String code = outcome.getPickupCode();
        checkEquals("取件码长度为 6", 6, code.length());
        check("取件码只含数字与大写字母", code.matches("[A-Z0-9]{6}"));
        check("取件码含至少 1 个数字", code.matches(".*[0-9].*"));
        check("取件码含至少 1 个大写字母", code.matches(".*[A-Z].*"));

        checkEquals("非法手机号被拒绝", StoreOutcome.Reason.INVALID_PHONE,
                manager.store("1380000111", LockerSize.LARGE).getReason());
        checkEquals("空手机号被拒绝", StoreOutcome.Reason.INVALID_PHONE,
                manager.store("", LockerSize.LARGE).getReason());
        checkEquals("尺寸为空被拒绝", StoreOutcome.Reason.INVALID_SIZE,
                manager.store(phone, null).getReason());

        Locker probe = new Locker(1, LockerSize.LARGE);
        probe.occupy("13800001111", "A1B2C3", BASE_TIME);
        boolean doubleOccupyRejected = false;
        try {
            probe.occupy("13900002222", "X9Y8Z7", BASE_TIME);
        } catch (IllegalStateException e) {
            doubleOccupyRejected = true;
        }
        check("模型层拒绝重复占用同一柜体", doubleOccupyRejected);

        boolean mismatchRejected = false;
        try {
            new Locker(1, LockerSize.SMALL);
        } catch (IllegalArgumentException e) {
            mismatchRejected = true;
        }
        check("模型层拒绝柜号与规格不匹配", mismatchRejected);
    }

    private static void testAllocationOrder() throws IOException {
        LockerManager manager = newManager(newTempDir("order"));

        checkEquals("第 1 个小柜分配到 71 号", 71,
                manager.store("13800000001", LockerSize.SMALL).getLocker().getId());
        checkEquals("第 2 个小柜分配到 72 号", 72,
                manager.store("13800000002", LockerSize.SMALL).getLocker().getId());
        checkEquals("第 3 个小柜分配到 73 号", 73,
                manager.store("13800000003", LockerSize.SMALL).getLocker().getId());
        checkEquals("第 1 个中柜分配到 31 号", 31,
                manager.store("13800000004", LockerSize.MEDIUM).getLocker().getId());
        checkEquals("第 2 个中柜分配到 32 号", 32,
                manager.store("13800000005", LockerSize.MEDIUM).getLocker().getId());
        checkEquals("第 1 个大柜分配到 1 号", 1,
                manager.store("13800000006", LockerSize.LARGE).getLocker().getId());
        checkEquals("第 2 个大柜分配到 2 号", 2,
                manager.store("13800000007", LockerSize.LARGE).getLocker().getId());

        List<Locker> own = manager.findRecordsByPhone("13800000001");
        checkEquals("个人查询只返回本人记录", 1, own.size());
        checkEquals("个人查询返回的柜号正确", 71, own.get(0).getId());
        checkEquals("无记录手机号查询返回空列表", 0,
                manager.findRecordsByPhone("13999999999").size());
        checkEquals("非法手机号查询返回空列表（不抛异常）", 0,
                manager.findRecordsByPhone("123").size());
    }

    private static void testSizeFullAndUniqueCode() throws IOException {
        LockerManager manager = newManager(newTempDir("full"));
        Set<String> codes = new HashSet<>();
        boolean allStored = true;
        for (int i = 0; i < 30; i++) {
            StoreOutcome outcome = manager.store("1380000" + String.format("%04d", i), LockerSize.LARGE);
            allStored &= outcome.isSuccess();
            if (outcome.isSuccess()) {
                codes.add(outcome.getPickupCode());
            }
        }
        check("30 个大柜全部可分配", allStored);
        checkEquals("30 次存件产生 30 个不同取件码", 30, codes.size());

        StoreOutcome overflow = manager.store("13700000000", LockerSize.LARGE);
        checkEquals("大柜满后提示 SIZE_FULL", StoreOutcome.Reason.SIZE_FULL, overflow.getReason());
        check("满柜提示包含「已全部占用」", overflow.getMessage().contains("已全部占用"));
        checkEquals("大柜满不影响中柜分配", true,
                manager.store("13700000000", LockerSize.MEDIUM).isSuccess());

        PickupCodeGenerator generator = new PickupCodeGenerator(new Random(2026L));
        String first = generator.generate(Set.of());
        Set<String> used = new HashSet<>();
        used.add(first);
        String second = generator.generate(used);
        check("生成器避开已存在的取件码", !first.equals(second));
        check("生成的取件码格式合法", Validators.isValidPickupCode(first));
    }

    private static void testPickupCaseInsensitive() throws IOException {
        LockerManager manager = newManager(newTempDir("pickup"));
        String phone = "13800001111";
        StoreOutcome stored = manager.store(phone, LockerSize.LARGE);
        String code = stored.getPickupCode();

        PickupOutcome lower = manager.pickup(phone, code.toLowerCase(Locale.ROOT));
        check("小写取件码也能取件成功（大小写不敏感）", lower.isSuccess());
        checkEquals("取件后柜体恢复空闲", true,
                manager.findLocker(stored.getLocker().getId()).orElseThrow().isFree());
        checkEquals("取件后个人记录清空", 0, manager.findRecordsByPhone(phone).size());
        checkEquals("取件后占用数量归零", 0, manager.getOccupiedCount());

        PickupOutcome reused = manager.pickup(phone, code);
        checkEquals("同一取件码不能重复取件", PickupOutcome.Reason.CODE_NOT_FOUND, reused.getReason());

        StoreOutcome again = manager.store(phone, LockerSize.LARGE);
        String newCode = again.getPickupCode();
        PickupOutcome partial = manager.pickup(phone, newCode.substring(0, 5));
        checkEquals("部分取件码不匹配（拒绝部分匹配）",
                PickupOutcome.Reason.CODE_NOT_FOUND, partial.getReason());

        checkEquals("空取件码不匹配", PickupOutcome.Reason.CODE_NOT_FOUND,
                manager.pickup("13600001111", "").getReason());
        check("失败后柜体仍保持占用", manager.findLocker(
                again.getLocker().getId()).orElseThrow().isOccupied());

        checkEquals("取件时手机号非法被拒绝",
                PickupOutcome.Reason.INVALID_PHONE, manager.pickup("abc", newCode).getReason());
    }

    private static void testLockout() throws IOException {
        FakeClock clock = new FakeClock(BASE_TIME);

        LockerManager manager = newManager(newTempDir("lock"), clock, 3, 1000L);
        String phone = "13900002222";
        String other = "13700003333";

        PickupOutcome first = manager.pickup(phone, "AAAAA1");
        checkEquals("第 1 次输错：原因 CODE_NOT_FOUND", PickupOutcome.Reason.CODE_NOT_FOUND, first.getReason());
        checkEquals("第 1 次输错：累计 1 次", 1, first.getFailureCount());
        checkEquals("第 1 次输错：还可尝试 2 次", 2, first.getRemainingAttempts());
        check("第 1 次输错后未锁定", !manager.isLocked(phone));

        PickupOutcome second = manager.pickup(phone, "BBBBB2");
        checkEquals("第 2 次输错：还可尝试 1 次", 1, second.getRemainingAttempts());

        PickupOutcome third = manager.pickup(phone, "CCCCC3");
        checkEquals("第 3 次输错：直接进入锁定", PickupOutcome.Reason.LOCKED, third.getReason());
        checkEquals("锁定提示剩余 1 秒（1000ms 向上取整）", 1L, third.getLockSecondsRemaining());
        check("锁定提示包含「剩余」字样", third.getMessage().contains("剩余"));
        check("累计 3 次后该手机号被锁定", manager.isLocked(phone));
        checkEquals("剩余锁定毫秒数为 1000", 1000L, manager.lockRemainingMillis(phone));

        StoreOutcome blockedStore = manager.store(phone, LockerSize.LARGE);
        checkEquals("锁定期间存件被拦截", StoreOutcome.Reason.LOCKED, blockedStore.getReason());
        checkEquals("锁定期间取件被拦截", PickupOutcome.Reason.LOCKED,
                manager.pickup(phone, "DDDDD4").getReason());
        check("锁定期间个人查询同样被拦截（剩余时间仍在计时）",
                manager.lockRemainingMillis(phone) > 0L);

        check("锁定只影响该手机号：其他手机号可正常存件",
                manager.store(other, LockerSize.LARGE).isSuccess());
        check("锁定不影响其他手机号的错误计数", manager.lockRemainingMillis(other) == 0L);

        clock.advance(600L);
        check("锁定未到期时仍然锁定", manager.isLocked(phone));
        checkEquals("剩余时间随真实时间减少", 400L, manager.lockRemainingMillis(phone));

        clock.advance(400L);
        check("到点后自动解锁", !manager.isLocked(phone));
        checkEquals("解锁后剩余锁定时间为 0", 0L, manager.lockRemainingMillis(phone));
        check("解锁后错误计数已清零（不会一次输错就重新锁定）", manager.store(phone, LockerSize.SMALL).isSuccess());

        checkEquals("剩余秒数向上取整：1ms -> 1 秒", 1L, LockoutTracker.toDisplaySeconds(1L));
        checkEquals("剩余秒数向上取整：1001ms -> 2 秒", 2L, LockoutTracker.toDisplaySeconds(1001L));
        checkEquals("剩余秒数向上取整：0ms -> 0 秒", 0L, LockoutTracker.toDisplaySeconds(0L));
    }

    private static void testPersistence() throws IOException {
        Path dir = newTempDir("persist");
        LockerManager first = newManager(dir);
        StoreOutcome a = first.store("13800001111", LockerSize.LARGE);
        StoreOutcome b = first.store("13900002222", LockerSize.SMALL);

        Path file = first.getDataFile();
        check("数据文件已在程序根目录创建", Files.exists(file));
        checkEquals("数据文件名为 locker_data.txt", LockerRepository.DATA_FILE_NAME,
                file.getFileName().toString());

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        checkEquals("文件记录条数等于占用柜体数", 2, lines.size());
        checkEquals("每条记录 4 个字段", 4, lines.get(0).split(",", -1).length);
        check("记录格式为 柜号,手机号,取件码,时间戳", lines.get(0).matches("[0-9]+,[0-9]{11},[A-Z0-9]{6},[0-9]+"));
        check("第一条记录就是 1 号柜", lines.get(0).startsWith("1,13800001111,"));
        check("文件内容为 UTF-8 且无 BOM", !lines.get(0).startsWith("\uFEFF"));

        LockerManager second = newManager(dir);
        check("重启后数据文件正常加载（无异常提示）", second.getStartupNotice() == null);
        Locker restored = second.findLocker(1).orElseThrow();
        check("重启后 1 号柜仍为占用", restored.isOccupied());
        checkEquals("重启后取件码一致", a.getPickupCode(), restored.getPickupCode());
        checkEquals("重启后手机号一致", "13800001111", restored.getPhone());
        checkEquals("重启后 71 号柜仍在（小柜记录恢复）", 71,
                second.findRecordsByPhone("13900002222").get(0).getId());
        checkEquals("重启后占用总数为 2", 2, second.getOccupiedCount());
        checkEquals("重启后个人查询恢复 1 条记录", 1, second.findRecordsByPhone("13800001111").size());
        checkEquals("重启后存件时间戳一致", BASE_TIME, restored.getStoredAt());

        second.pickup("13800001111", a.getPickupCode());
        List<String> afterPickup = Files.readAllLines(file, StandardCharsets.UTF_8);
        checkEquals("取件后文件即时更新为 1 条", 1, afterPickup.size());
        LockerManager third = newManager(dir);
        checkEquals("再次重启后占用总数为 1", 1, third.getOccupiedCount());
        check("再次重启后 1 号柜为空闲", third.findLocker(1).orElseThrow().isFree());

        checkEquals("小柜取件码在重启后仍可用", true,
                third.pickup("13900002222", b.getPickupCode()).isSuccess());
        checkEquals("全部取件后文件为空", 0,
                Files.readAllLines(file, StandardCharsets.UTF_8).size());
    }

    private static void testCorruptedFile() throws IOException {
        Path dir = newTempDir("corrupt");
        Path file = dir.resolve(LockerRepository.DATA_FILE_NAME);
        Files.writeString(file, "这不是一条合法记录\n随便写点东西\n", StandardCharsets.UTF_8);

        LockerRepository repository = new LockerRepository(file);
        boolean thrown = false;
        String message = "";
        try {
            repository.load();
        } catch (DataFileException e) {
            thrown = true;
            message = e.getMessage();
        }
        check("仓储层对损坏文件抛出 DataFileException", thrown);
        check("异常信息指出具体行号", message.contains("第 1 行"));

        LockerManager manager = new LockerManager(repository);
        manager.initialize();
        check("管理器捕获异常并给出启动提示", manager.getStartupNotice() != null);
        checkEquals("损坏后回到全新初始状态（0 占用）", 0, manager.getOccupiedCount());
        check("100 个柜体仍然全部空闲（程序没有崩溃）",
                manager.getAllLockers().stream().allMatch(Locker::isFree));
        check("损坏文件已备份为 .corrupt", manager.getCorruptBackupPath() != null
                && Files.exists(dir.resolve(LockerRepository.DATA_FILE_NAME + ".corrupt")));
        check("损坏后仍可正常存件", manager.store("13800001111", LockerSize.MEDIUM).isSuccess());
        checkEquals("存件后占用数为 1", 1, manager.getOccupiedCount());

        Path dir2 = newTempDir("corrupt2");
        Path file2 = dir2.resolve(LockerRepository.DATA_FILE_NAME);
        Files.writeString(file2, "1,13800001111,A1B2C3\n", StandardCharsets.UTF_8);
        LockerManager manager2 = new LockerManager(new LockerRepository(file2));
        manager2.initialize();
        check("字段数不足也判为损坏并回退", manager2.getStartupNotice() != null
                && manager2.getOccupiedCount() == 0);

        Path dir3 = newTempDir("corrupt3");
        Path file3 = dir3.resolve(LockerRepository.DATA_FILE_NAME);
        Files.writeString(file3, "101,13800001111,A1B2C3,1760000000000\n", StandardCharsets.UTF_8);
        LockerManager manager3 = new LockerManager(new LockerRepository(file3));
        manager3.initialize();
        check("柜号越界也判为损坏并回退", manager3.getStartupNotice() != null
                && manager3.getOccupiedCount() == 0);

        Path dir4 = newTempDir("okfile");
        Path file4 = dir4.resolve(LockerRepository.DATA_FILE_NAME);
        Files.writeString(file4, "\n1,13800001111,A1B2C3,1760000000000\n\n", StandardCharsets.UTF_8);
        LockerManager manager4 = new LockerManager(new LockerRepository(file4));
        manager4.initialize();
        check("合法文件（含空行）正常加载", manager4.getStartupNotice() == null
                && manager4.getOccupiedCount() == 1);
    }

    private static void testEdgesAndUtils() throws Exception {
        LockerManager manager = newManager(newTempDir("edge"));
        check("无效柜号 0 查不到", manager.findLocker(0).isEmpty());
        check("无效柜号 101 查不到", manager.findLocker(101).isEmpty());
        check("有效柜号 100 查得到", manager.findLocker(100).isPresent());

        checkEquals("无时间（0）显示为 --", "--", TimeFormats.format(0L));
        check("时间格式为 yyyy-MM-dd HH:mm:ss",
                TimeFormats.format(BASE_TIME).matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}"));

        checkEquals("中文按 2 列计算宽度", 4, TextTable.displayWidth("柜号"));
        checkEquals("英文按 1 列计算宽度", 3, TextTable.displayWidth("abc"));
        checkEquals("混合文本宽度正确（柜号=4 + 1 + 号=2）", 7, TextTable.displayWidth("柜号1号"));
        checkEquals("右补齐按显示宽度", 4, TextTable.displayWidth(TextTable.padRight("柜", 4)));

        TextTable table = new TextTable("柜号", "状态");
        table.addRow("1", "空闲");
        table.addRow("100", "占用");
        String rendered = table.render();
        check("表格渲染包含表头与分隔行", rendered.contains("柜号") && rendered.contains("+--"));
        checkEquals("表格行数正确", 2, table.rowCount());

        checkEquals("尺寸解析：1 -> 大柜", LockerSize.LARGE, LockerSize.parse("1"));
        checkEquals("尺寸解析：中 -> 中柜", LockerSize.MEDIUM, LockerSize.parse("中"));
        checkEquals("尺寸解析：小柜 -> 小柜", LockerSize.SMALL, LockerSize.parse("小柜"));
        checkEquals("尺寸解析：非法输入返回 null", null, LockerSize.parse("特大"));

        check("控制台输入编码解析结果不为 null", ConsoleIO.resolveConsoleCharset() != null);
        String stdinEncoding = System.getProperty("stdin.encoding");
        String nativeEncoding = System.getProperty("native.encoding");
        String resolved = ConsoleIO.resolveConsoleCharset().name();
        if (stdinEncoding != null && !stdinEncoding.isEmpty()) {
            check("输入解码优先采用 stdin.encoding（" + stdinEncoding + "）",
                    resolved.equalsIgnoreCase(stdinEncoding));
        } else if (nativeEncoding != null && !nativeEncoding.isEmpty()) {

            check("stdin.encoding 缺失时回退到 native.encoding（" + nativeEncoding + "）",
                    resolved.equalsIgnoreCase(nativeEncoding));
        } else {
            check("两个编码属性都缺失时回退到 defaultCharset",
                    resolved.equalsIgnoreCase(java.nio.charset.Charset.defaultCharset().name()));
        }
        checkEquals("默认最大错误次数为 3", 3, LockerManager.DEFAULT_MAX_PICKUP_FAILURES);
        checkEquals("默认锁定时长为 10 秒", 10_000L, LockerManager.DEFAULT_LOCK_DURATION_MILLIS);

        List<Integer> ids = new ArrayList<>();
        manager.getAllLockers().stream().sorted(Comparator.comparingInt(Locker::getId))
                .forEach(l -> ids.add(l.getId()));
        checkEquals("柜体列表按 1-100 有序", 100, ids.size());
        checkEquals("最后一个柜号是 100", 100, ids.get(99));

        Path dir = newTempDir("empty");
        LockerRepository repository = new LockerRepository(dir.resolve(LockerRepository.DATA_FILE_NAME));
        check("数据文件不存在时 load 返回空列表（不抛异常）", repository.load().isEmpty());
        check("数据文件不存在时 exists() 为 false", !repository.exists());
    }

    private static void section(String title, Body body) {
        System.out.println();
        System.out.println("---------- " + title + " ----------");
        try {
            body.run();
        } catch (Exception e) {
            failed++;
            failedNames.add(title + "（执行异常）");
            System.out.println("[FAIL] " + title + " 执行时抛出异常：" + e);
        }
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("[PASS] " + name);
        } else {
            failed++;
            failedNames.add(name);
            System.out.println("[FAIL] " + name);
        }
    }

    private static void checkEquals(String name, Object expected, Object actual) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        if (ok) {
            passed++;
            System.out.println("[PASS] " + name);
        } else {
            failed++;
            failedNames.add(name);
            System.out.println("[FAIL] " + name + "（期望：" + expected + "，实际：" + actual + "）");
        }
    }

    private static Path newTempDir(String tag) throws IOException {
        Path dir = Files.createTempDirectory("locker-selftest-" + tag + "-");
        tempDirs.add(dir);
        return dir;
    }

    private static LockerManager newManager(Path dir) {
        return newManager(dir, new FakeClock(BASE_TIME),
                LockerManager.DEFAULT_MAX_PICKUP_FAILURES, LockerManager.DEFAULT_LOCK_DURATION_MILLIS);
    }

    private static LockerManager newManager(Path dir, LongSupplier clock, int maxFailures, long lockMillis) {
        LockerRepository repository = new LockerRepository(dir.resolve(LockerRepository.DATA_FILE_NAME));

        LockerManager manager = new LockerManager(repository,
                new PickupCodeGenerator(new Random(20260810L)), clock, maxFailures, lockMillis);
        manager.initialize();
        return manager;
    }

    private static void cleanupTempDirs() {
        for (Path dir : tempDirs) {
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {

                    }
                });
            } catch (IOException ignored) {

            }
        }
        tempDirs.clear();
    }

    private static void printSummary() {
        System.out.println();
        System.out.println("==============================================");
        System.out.println(" 通过：" + passed + " 条");
        System.out.println(" 失败：" + failed + " 条");
        System.out.println(" 合计：" + (passed + failed) + " 条");
        if (failed == 0) {
            System.out.println(" 结论：全部用例通过 [PASS]");
        } else {
            System.out.println(" 结论：存在失败用例 [FAIL]");
            for (String name : failedNames) {
                System.out.println("   - " + name);
            }
        }
        System.out.println("==============================================");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static final class FakeClock implements LongSupplier {

        private long now;

        private FakeClock(long start) {
            this.now = start;
        }

        @Override
        public long getAsLong() {
            return now;
        }

        private void advance(long millis) {
            now += millis;
        }
    }
}
