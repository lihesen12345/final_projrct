package locker.util;

import java.util.Locale;
import java.util.regex.Pattern;

public final class Validators {
    public static final int PHONE_LENGTH = 11;
    public static final int PICKUP_CODE_LENGTH = 6;

    private static final Pattern PHONE_PATTERN = Pattern.compile("[0-9]{11}");
    private static final Pattern PICKUP_CODE_PATTERN = Pattern.compile("[A-Z0-9]{6}");

    private Validators() {

    }

    public static String normalizePhone(String raw) {
        return raw == null ? null : raw.strip();
    }

    public static boolean isValidPhone(String phone) {
        return phone != null && PHONE_PATTERN.matcher(phone).matches();
    }

    public static String normalizePickupCode(String raw) {
        return raw == null ? null : raw.strip().toUpperCase(Locale.ROOT);
    }

    public static boolean isValidPickupCode(String code) {
        return code != null && PICKUP_CODE_PATTERN.matcher(code).matches();
    }

    public static boolean isDigits(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }
}
