package locker.storage;

import locker.model.StorageRecord;
import locker.util.Validators;

import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class LockerRepository {
    public static final String DATA_FILE_NAME = "locker_data.txt";
    public static final String CORRUPT_BACKUP_SUFFIX = ".corrupt";
    private static final String TEMP_SUFFIX = ".tmp";
    private static final String SEPARATOR = ",";
    private static final int FIELD_COUNT = 4;

    private static final int MAX_LOCKER_ID = 100;

    private final Path file;
    public LockerRepository() {
        this(Path.of(DATA_FILE_NAME));
    }

    public LockerRepository(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("数据文件路径不能为空");
        }
        this.file = file.toAbsolutePath().normalize();
    }

    public Path getFile() {
        return file;
    }

    public boolean exists() {
        return Files.exists(file);
    }

    public List<StorageRecord> load() throws DataFileException {
        if (!Files.exists(file)) {
            return List.of();
        }

        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (MalformedInputException e) {
            throw new DataFileException("数据文件不是合法的 UTF-8 文本", e);
        } catch (IOException e) {
            throw new DataFileException("读取数据文件失败：" + describe(e), e);
        }

        List<StorageRecord> records = new ArrayList<>();
        Set<Integer> usedLockerIds = new HashSet<>();
        Set<String> usedCodes = new HashSet<>();

        for (int i = 0; i < lines.size(); i++) {
            int lineNo = i + 1;
            String line = stripBom(lines.get(i)).strip();
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split(SEPARATOR, -1);
            if (parts.length != FIELD_COUNT) {
                throw new DataFileException("第 " + lineNo + " 行字段数应为 " + FIELD_COUNT
                        + "（柜号,手机号,取件码,存件时间戳），实际为 " + parts.length);
            }

            int lockerId = parseLockerId(parts[0].strip(), lineNo);
            String phone = parts[1].strip();
            if (!Validators.isValidPhone(phone)) {
                throw new DataFileException("第 " + lineNo + " 行手机号不合法：「" + phone + "」");
            }
            String pickupCode = parts[2].strip().toUpperCase(Locale.ROOT);
            if (!Validators.isValidPickupCode(pickupCode)) {
                throw new DataFileException("第 " + lineNo + " 行取件码不合法：「" + parts[2].strip() + "」");
            }
            long storedAt = parseTimestamp(parts[3].strip(), lineNo);

            if (!usedLockerIds.add(lockerId)) {
                throw new DataFileException("第 " + lineNo + " 行柜号 " + lockerId + " 重复出现");
            }
            if (!usedCodes.add(pickupCode)) {
                throw new DataFileException("第 " + lineNo + " 行取件码 " + pickupCode + " 重复出现");
            }
            records.add(new StorageRecord(lockerId, phone, pickupCode, storedAt));
        }
        return records;
    }

    public void save(Collection<StorageRecord> records) throws DataFileException {
        StringBuilder sb = new StringBuilder();
        if (records != null) {
            for (StorageRecord record : records) {
                sb.append(format(record)).append('\n');
            }
        }

        Path parent = file.getParent();
        Path temp = file.resolveSibling(file.getFileName() + TEMP_SUFFIX);
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(temp, sb.toString(), StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {

                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {

            }
            throw new DataFileException("写入数据文件失败：" + describe(e), e);
        }
    }

    public Path backupCorruptedFile() throws DataFileException {
        if (!Files.exists(file)) {
            return null;
        }
        Path backup = file.resolveSibling(file.getFileName() + CORRUPT_BACKUP_SUFFIX);
        try {
            if (Files.exists(backup)) {
                Files.delete(backup);
            }
            Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
            return backup;
        } catch (IOException e) {
            throw new DataFileException("备份损坏文件失败：" + describe(e), e);
        }
    }

    public static String format(StorageRecord record) {
        if (record == null) {
            throw new IllegalArgumentException("记录不能为空");
        }
        return record.lockerId() + SEPARATOR + record.phone() + SEPARATOR
                + record.pickupCode() + SEPARATOR + record.storedAt();
    }

    private static int parseLockerId(String text, int lineNo) throws DataFileException {
        if (!Validators.isDigits(text)) {
            throw new DataFileException("第 " + lineNo + " 行柜号不是数字：「" + text + "」");
        }
        int lockerId;
        try {
            lockerId = Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new DataFileException("第 " + lineNo + " 行柜号超出整数范围：「" + text + "」", e);
        }
        if (lockerId < 1 || lockerId > MAX_LOCKER_ID) {
            throw new DataFileException("第 " + lineNo + " 行柜号 " + lockerId + " 超出 1-" + MAX_LOCKER_ID + " 范围");
        }
        return lockerId;
    }

    private static long parseTimestamp(String text, int lineNo) throws DataFileException {
        if (!Validators.isDigits(text)) {
            throw new DataFileException("第 " + lineNo + " 行存件时间戳不是数字：「" + text + "」");
        }
        long value;
        try {
            value = Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new DataFileException("第 " + lineNo + " 行存件时间戳超出 long 范围：「" + text + "」", e);
        }
        if (value <= 0L) {
            throw new DataFileException("第 " + lineNo + " 行存件时间戳必须为正数：「" + text + "」");
        }
        return value;
    }

    private static String stripBom(String line) {
        if (line != null && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
            return line.substring(1);
        }
        return line == null ? "" : line;
    }

    private static String describe(IOException e) {
        String message = e.getMessage();
        return (message == null || message.isBlank()) ? e.getClass().getSimpleName() : message;
    }
}
