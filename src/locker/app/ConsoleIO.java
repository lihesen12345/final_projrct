package locker.app;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;

public final class ConsoleIO {
    private static final String STDIN_ENCODING_PROPERTY = "stdin.encoding";

    private static final String NATIVE_ENCODING_PROPERTY = "native.encoding";

    private static final String ECHO_INPUT_ENV = "LOCKER_ECHO_STDIN";

    private final BufferedReader reader;

    private final boolean echoInput;
    public ConsoleIO() {
        this.reader = new BufferedReader(new InputStreamReader(System.in, resolveConsoleCharset()));
        this.echoInput = "true".equalsIgnoreCase(System.getenv(ECHO_INPUT_ENV));
    }

    public static Charset resolveConsoleCharset() {
        Charset fromStdin = lookup(STDIN_ENCODING_PROPERTY);
        if (fromStdin != null) {
            return fromStdin;
        }
        Charset fromNative = lookup(NATIVE_ENCODING_PROPERTY);
        if (fromNative != null) {
            return fromNative;
        }
        return Charset.defaultCharset();
    }

    private static Charset lookup(String propertyName) {
        String name = System.getProperty(propertyName);
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            return Charset.forName(name);
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            return null;
        }
    }

    public String readLine(String prompt) {
        print(prompt);
        try {
            String line = reader.readLine();
            if (line != null && echoInput) {
                System.out.println(line);
            }
            return line;
        } catch (IOException e) {
            println();
            println("[异常] 读取键盘输入失败：" + e.getMessage());
            return null;
        }
    }

    public void print(String text) {
        System.out.print(text);
        System.out.flush();
    }

    public void println(String text) {
        System.out.println(text);
        System.out.flush();
    }

    public void println() {
        System.out.println();
        System.out.flush();
    }
}
