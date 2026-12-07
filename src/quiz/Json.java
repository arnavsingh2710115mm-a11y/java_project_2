/*
 * Kept for Review 2: required by WebStore (quiz snapshots and answers)
 * and ProjectTest (user profile JSON serialization checks).
 */
package quiz;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight, dependency-free JSON encoder and decoder.
 * <p>
 * Kept for Review 2 because {@link WebStore} uses it to serialize quiz snapshots and saved
 * answers in SQL, and {@code ProjectTest} verifies user profile JSON serialization with it.
 */
public final class Json {

    private Json() {
        // Utility class
    }

    /**
     * Parses a JSON string into Java objects ({@link Map}, {@link List}, {@link String},
     * {@link BigDecimal}, {@link Boolean}, or {@code null}).
     *
     * @param source JSON text to parse
     * @return decoded Java value
     */
    public static Object parse(String source) {
        Parser parser = new Parser(source);
        Object value = parser.value(0);
        parser.skipWhitespace();
        if (parser.position != source.length()) {
            throw new IllegalArgumentException("Invalid JSON.");
        }
        return value;
    }

    /**
     * Serializes a Java value into a compact JSON string.
     *
     * @param value value to encode
     * @return JSON string representation
     */
    public static String write(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String text) {
            return encodeString(text);
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value instanceof Map<?, ?> map) {
            List<String> entries = new ArrayList<>();
            map.forEach((key, entryValue) -> entries.add(write(key.toString()) + ":" + write(entryValue)));
            return "{" + String.join(",", entries) + "}";
        }
        if (value instanceof Iterable<?> iterable) {
            List<String> items = new ArrayList<>();
            iterable.forEach(item -> items.add(write(item)));
            return "[" + String.join(",", items) + "]";
        }
        if (value instanceof Object[] array) {
            return write(Arrays.asList(array));
        }
        throw new IllegalArgumentException("Unsupported JSON value.");
    }

    /**
     * Validates that a parsed JSON value is a JSON object and returns it as a map.
     *
     * @param value parsed JSON value
     * @return map representing the JSON object
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(Object value) {
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException("Expected an object.");
        }
        return (Map<String, Object>) value;
    }

    /**
     * Reads a required string property from a decoded JSON object map.
     *
     * @param map decoded JSON object
     * @param key property name
     * @return string value
     */
    public static String string(Map<String, Object> map, String key) {
        if (!(map.get(key) instanceof String text)) {
            throw new IllegalArgumentException("Missing field: " + key);
        }
        return text;
    }

    /**
     * Reads a required integer property from a decoded JSON object map.
     *
     * @param map decoded JSON object
     * @param key property name
     * @return integer value
     */
    public static int number(Map<String, Object> map, String key) {
        if (!(map.get(key) instanceof Number num) || num.doubleValue() != num.intValue()) {
            throw new IllegalArgumentException("Invalid number: " + key);
        }
        return num.intValue();
    }

    private static String encodeString(String text) {
        StringBuilder builder = new StringBuilder("\"");
        for (char ch : text.toCharArray()) {
            switch (ch) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> {
                    if (ch < 32) {
                        builder.append(String.format("\\u%04x", (int) ch));
                    } else {
                        builder.append(ch);
                    }
                }
            }
        }
        builder.append('"');
        return builder.toString();
    }

    private static final class Parser {

        private final String input;
        private int position;

        Parser(String input) {
            this.input = input;
        }

        void skipWhitespace() {
            while (position < input.length() && Character.isWhitespace(input.charAt(position))) {
                position++;
            }
        }

        boolean consume(char expected) {
            skipWhitespace();
            if (position < input.length() && input.charAt(position) == expected) {
                position++;
                return true;
            }
            return false;
        }

        Object value(int depth) {
            if (depth > 40) {
                throw new IllegalArgumentException("JSON nesting limit exceeded.");
            }
            skipWhitespace();
            if (position >= input.length()) {
                throw new IllegalArgumentException("Incomplete JSON.");
            }

            char current = input.charAt(position);
            if (current == '"') {
                return readString();
            }
            if (consume('{')) {
                return readObject(depth);
            }
            if (consume('[')) {
                return readArray(depth);
            }
            for (String literal : List.of("true", "false", "null")) {
                if (input.startsWith(literal, position)) {
                    position += literal.length();
                    if (literal.equals("null")) {
                        return null;
                    }
                    return literal.equals("true");
                }
            }
            return readNumber();
        }

        private Map<String, Object> readObject(int depth) {
            Map<String, Object> map = new LinkedHashMap<>();
            if (consume('}')) {
                return map;
            }
            do {
                skipWhitespace();
                String key = readString();
                if (!consume(':')) {
                    fail();
                }
                map.put(key, value(depth + 1));
            } while (consume(','));

            if (!consume('}')) {
                fail();
            }
            return map;
        }

        private List<Object> readArray(int depth) {
            List<Object> list = new ArrayList<>();
            if (consume(']')) {
                return list;
            }
            do {
                list.add(value(depth + 1));
            } while (consume(','));

            if (!consume(']')) {
                fail();
            }
            return list;
        }

        private BigDecimal readNumber() {
            int start = position;
            if (position < input.length() && input.charAt(position) == '-') {
                position++;
            }
            while (position < input.length() && Character.isDigit(input.charAt(position))) {
                position++;
            }
            if (position < input.length() && input.charAt(position) == '.') {
                position++;
                while (position < input.length() && Character.isDigit(input.charAt(position))) {
                    position++;
                }
            }
            if (position < input.length() && (input.charAt(position) == 'e' || input.charAt(position) == 'E')) {
                position++;
                if (position < input.length() && (input.charAt(position) == '+' || input.charAt(position) == '-')) {
                    position++;
                }
                while (position < input.length() && Character.isDigit(input.charAt(position))) {
                    position++;
                }
            }
            try {
                return new BigDecimal(input.substring(start, position));
            } catch (Exception e) {
                throw new IllegalArgumentException("Invalid JSON number.");
            }
        }

        private String readString() {
            if (!consume('"')) {
                fail();
            }
            StringBuilder builder = new StringBuilder();
            while (position < input.length()) {
                char ch = input.charAt(position++);
                if (ch == '"') {
                    return builder.toString();
                }
                if (ch < 32) {
                    fail();
                }
                if (ch == '\\') {
                    if (position >= input.length()) {
                        fail();
                    }
                    char escaped = input.charAt(position++);
                    switch (escaped) {
                        case '"', '\\', '/' -> builder.append(escaped);
                        case 'b' -> builder.append('\b');
                        case 'f' -> builder.append('\f');
                        case 'n' -> builder.append('\n');
                        case 'r' -> builder.append('\r');
                        case 't' -> builder.append('\t');
                        case 'u' -> {
                            if (position + 4 > input.length()) {
                                fail();
                            }
                            try {
                                int codePoint = Integer.parseInt(input.substring(position, position + 4), 16);
                                builder.append((char) codePoint);
                            } catch (Exception e) {
                                fail();
                            }
                            position += 4;
                        }
                        default -> fail();
                    }
                } else {
                    builder.append(ch);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string.");
        }

        private void fail() {
            throw new IllegalArgumentException("Invalid JSON.");
        }
    }
}
