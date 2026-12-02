package locker.service;

import java.util.Objects;
import java.util.Random;
import java.util.Set;

public final class PickupCodeGenerator {
    public static final int CODE_LENGTH = 6;
    private static final String DIGITS = "0123456789";
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String ALPHABET = DIGITS + LETTERS;
    private static final int MAX_ATTEMPTS = 5000;

    private final Random random;
    public PickupCodeGenerator() {
        this(new Random());
    }

    public PickupCodeGenerator(Random random) {
        this.random = Objects.requireNonNull(random, "随机源不能为空");
    }

    public String generate(Set<String> usedCodes) {
        Set<String> used = usedCodes == null ? Set.of() : usedCodes;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String candidate = randomCandidate();
            if (!used.contains(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("连续 " + MAX_ATTEMPTS + " 次生成的取件码都与现有记录重复");
    }

    private String randomCandidate() {
        char[] chars = new char[CODE_LENGTH];

        chars[0] = DIGITS.charAt(random.nextInt(DIGITS.length()));
        chars[1] = LETTERS.charAt(random.nextInt(LETTERS.length()));
        for (int i = 2; i < CODE_LENGTH; i++) {
            chars[i] = ALPHABET.charAt(random.nextInt(ALPHABET.length()));
        }

        for (int i = chars.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char temp = chars[i];
            chars[i] = chars[j];
            chars[j] = temp;
        }
        return new String(chars);
    }
}
