package locker.service;

import locker.model.Locker;
import locker.model.LockerSize;
import locker.model.StorageRecord;
import locker.storage.DataFileException;
import locker.storage.LockerRepository;
import locker.util.Validators;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongSupplier;

public class LockerManager {
    public static final int LOCKER_COUNT = 100;
    public static final int DEFAULT_MAX_PICKUP_FAILURES = 3;

    public static final long DEFAULT_LOCK_DURATION_MILLIS = 10_000L;

    private final LockerRepository repository;

    private final PickupCodeGenerator codeGenerator;

    private final LockoutTracker lockout;

    private final LongSupplier clock;
    private final List<Locker> lockers = new ArrayList<>(LOCKER_COUNT);
    private final Map<String, Locker> codeIndex = new HashMap<>();

    private String startupNotice;

    private Path corruptBackupPath;

    public LockerManager(LockerRepository repository) {
        this(repository, new PickupCodeGenerator(), System::currentTimeMillis,
                DEFAULT_MAX_PICKUP_FAILURES, DEFAULT_LOCK_DURATION_MILLIS);
    }

    public LockerManager(LockerRepository repository,
                         PickupCodeGenerator codeGenerator,
                         LongSupplier clock,
                         int maxPickupFailures,
                         long lockDurationMillis) {
        this.repository = Objects.requireNonNull(repository, "持久化层不能为空");
        this.codeGenerator = Objects.requireNonNull(codeGenerator, "取件码生成器不能为空");
        this.clock = Objects.requireNonNull(clock, "时间源不能为空");
        this.lockout = new LockoutTracker(maxPickupFailures, lockDurationMillis, clock);
        buildEmptyLockers();
    }

    public void initialize() {
        buildEmptyLockers();
        lockout.resetAll();
        startupNotice = null;
        corruptBackupPath = null;

        try {
            List<StorageRecord> records = repository.load();
            applyRecords(records);
        } catch (DataFileException e) {

            buildEmptyLockers();
            startupNotice = e.getMessage();
            try {
                corruptBackupPath = repository.backupCorruptedFile();
            } catch (DataFileException backupError) {
                startupNotice = startupNotice + "；损坏文件备份失败：" + backupError.getMessage();
            }
            try {

                repository.save(List.of());
            } catch (DataFileException ignored) {

            }
        }
    }

    private void applyRecords(List<StorageRecord> records) throws DataFileException {
        for (StorageRecord record : records) {
            Optional<Locker> maybe = findLocker(record.lockerId());
            if (maybe.isEmpty()) {
                throw new DataFileException("柜号 " + record.lockerId() + " 超出 1-" + LOCKER_COUNT + " 范围");
            }
            Locker locker = maybe.get();
            if (locker.isOccupied()) {
                throw new DataFileException("柜号 " + locker.getId() + " 在数据文件中重复出现");
            }
            String code = Validators.normalizePickupCode(record.pickupCode());
            if (codeIndex.containsKey(code)) {
                throw new DataFileException("取件码 " + code + " 在数据文件中重复出现");
            }
            locker.occupy(Validators.normalizePhone(record.phone()), code, record.storedAt());
            codeIndex.put(code, locker);
        }
    }

    private void buildEmptyLockers() {
        lockers.clear();
        codeIndex.clear();
        for (int id = 1; id <= LOCKER_COUNT; id++) {
            LockerSize size = LockerSize.ofLockerId(id);
            if (size == null) {
                throw new IllegalStateException("柜号 " + id + " 没有对应的规格，配置错误");
            }
            lockers.add(new Locker(id, size));
        }
    }

    public StoreOutcome store(String rawPhone, LockerSize size) {
        String phone = Validators.normalizePhone(rawPhone);
        if (!Validators.isValidPhone(phone)) {
            return StoreOutcome.failure(StoreOutcome.Reason.INVALID_PHONE,
                    "手机号必须是 11 位纯数字，当前输入不合法");
        }
        if (size == null) {
            return StoreOutcome.failure(StoreOutcome.Reason.INVALID_SIZE,
                    "请选择大、中、小三种包裹尺寸之一");
        }

        long lockedMillis = lockout.lockRemainingMillis(phone);
        if (lockedMillis > 0L) {
            return StoreOutcome.failure(StoreOutcome.Reason.LOCKED, lockedMessage(lockedMillis));
        }

        Locker target = findFirstFreeLocker(size);
        if (target == null) {
            return StoreOutcome.failure(StoreOutcome.Reason.SIZE_FULL,
                    size.getLabel() + "已全部占用，请更换包裹尺寸或稍后重试");
        }

        String code;
        try {
            code = codeGenerator.generate(codeIndex.keySet());
        } catch (IllegalStateException e) {
            return StoreOutcome.failure(StoreOutcome.Reason.CODE_GENERATION_FAILED,
                    "取件码生成失败，请稍后重试");
        }

        target.occupy(phone, code, clock.getAsLong());
        codeIndex.put(code, target);
        try {
            persist();
        } catch (DataFileException e) {

            target.release();
            codeIndex.remove(code);
            return StoreOutcome.failure(StoreOutcome.Reason.SAVE_FAILED,
                    "数据写入失败，本次存件已回滚：" + e.getMessage());
        }

        return StoreOutcome.success(target,
                "存件成功，请到 " + target.getId() + " 号柜（" + size.getLabel() + "）取件");
    }

    private Locker findFirstFreeLocker(LockerSize size) {
        for (Locker locker : lockers) {
            if (locker.getSize() == size && locker.isFree()) {
                return locker;
            }
        }
        return null;
    }

    public PickupOutcome pickup(String rawPhone, String rawCode) {
        String phone = Validators.normalizePhone(rawPhone);
        if (!Validators.isValidPhone(phone)) {
            return PickupOutcome.invalidPhone("手机号必须是 11 位纯数字，当前输入不合法");
        }

        long lockedMillis = lockout.lockRemainingMillis(phone);
        if (lockedMillis > 0L) {
            return PickupOutcome.locked(lockedMessage(lockedMillis),
                    lockout.failureCount(phone), LockoutTracker.toDisplaySeconds(lockedMillis));
        }

        String code = Validators.normalizePickupCode(rawCode);
        Locker target = Validators.isValidPickupCode(code) ? codeIndex.get(code) : null;

        if (target == null) {
            int failures = lockout.recordFailure(phone);
            long remainMillis = lockout.lockRemainingMillis(phone);
            if (remainMillis > 0L) {
                return PickupOutcome.locked(lockedMessage(remainMillis), failures,
                        LockoutTracker.toDisplaySeconds(remainMillis));
            }
            return PickupOutcome.codeNotFound(
                    "取件码不正确（需完整 6 位，大小写不敏感）",
                    failures, lockout.remainingAttempts(phone));
        }

        String ownerPhone = target.getPhone();
        String ownerCode = target.getPickupCode();
        long storedAt = target.getStoredAt();

        target.release();
        codeIndex.remove(ownerCode);
        try {
            persist();
        } catch (DataFileException e) {
            target.occupy(ownerPhone, ownerCode, storedAt);
            codeIndex.put(ownerCode, target);
            return PickupOutcome.saveFailed("数据写入失败，本次取件已回滚：" + e.getMessage());
        }

        lockout.reset(phone);
        return PickupOutcome.success(target, ownerCode,
                "取件成功，" + target.getId() + " 号柜已打开，请取走包裹");
    }

    public List<Locker> findRecordsByPhone(String rawPhone) {
        String phone = Validators.normalizePhone(rawPhone);
        if (!Validators.isValidPhone(phone)) {
            return List.of();
        }
        List<Locker> result = new ArrayList<>();
        for (Locker locker : lockers) {
            if (locker.isOccupied() && phone.equals(locker.getPhone())) {
                result.add(locker);
            }
        }
        result.sort(Comparator.comparingLong(Locker::getStoredAt).thenComparingInt(Locker::getId));
        return result;
    }

    public List<Locker> getAllLockers() {
        return Collections.unmodifiableList(lockers);
    }

    public Optional<Locker> findLocker(int lockerId) {
        if (lockerId < 1 || lockerId > LOCKER_COUNT) {
            return Optional.empty();
        }
        return Optional.of(lockers.get(lockerId - 1));
    }

    public int getOccupiedCount() {
        int count = 0;
        for (Locker locker : lockers) {
            if (locker.isOccupied()) {
                count++;
            }
        }
        return count;
    }

    public int getOccupiedCount(LockerSize size) {
        int count = 0;
        for (Locker locker : lockers) {
            if (locker.getSize() == size && locker.isOccupied()) {
                count++;
            }
        }
        return count;
    }

    public boolean isLocked(String phone) {
        return lockout.lockRemainingMillis(Validators.normalizePhone(phone)) > 0L;
    }

    public long lockRemainingMillis(String phone) {
        return lockout.lockRemainingMillis(Validators.normalizePhone(phone));
    }

    public long lockRemainingSeconds(String phone) {
        return LockoutTracker.toDisplaySeconds(lockRemainingMillis(phone));
    }

    public int getMaxPickupFailures() {
        return lockout.getMaxFailures();
    }

    public long getLockDurationMillis() {
        return lockout.getLockDurationMillis();
    }

    public String getStartupNotice() {
        return startupNotice;
    }

    public Path getCorruptBackupPath() {
        return corruptBackupPath;
    }

    public Path getDataFile() {
        return repository.getFile();
    }

    private void persist() throws DataFileException {
        List<StorageRecord> records = new ArrayList<>();
        for (Locker locker : lockers) {
            if (locker.isOccupied()) {
                records.add(StorageRecord.from(locker));
            }
        }
        repository.save(records);
    }

    private static String lockedMessage(long millis) {
        return "该手机号因连续输错取件码已被锁定，剩余 "
                + LockoutTracker.toDisplaySeconds(millis) + " 秒，请稍后再试";
    }
}
