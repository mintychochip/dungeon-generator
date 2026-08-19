package dev.dungeonlab.dungeoneer.core.compiled;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small dependency-free JSON parser for trusted compiled specs. */
public final class Json {
    private Json() {
    }

    public static Object parse(String text) {
        Parser parser = new Parser(text);
        Object value = parser.value();
        parser.skipWhitespace();
        if (!parser.done()) {
            throw parser.error("trailing content");
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(Object value, String path) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        throw new IllegalArgumentException(path + " must be an object");
    }

    @SuppressWarnings("unchecked")
    public static List<Object> array(Object value, String path) {
        if (value instanceof List<?> list) {
            return (List<Object>) list;
        }
        throw new IllegalArgumentException(path + " must be an array");
    }

    static String string(Object value, String path) {
        if (value instanceof String string) return string;
        throw new IllegalArgumentException(path + " must be a string");
    }

    static long integer(Object value, String path) {
        if (value instanceof Number number && number.doubleValue() == number.longValue()) {
            return number.longValue();
        }
        throw new IllegalArgumentException(path + " must be an integer");
    }

    static double number(Object value, String path) {
        if (value instanceof Number number) return number.doubleValue();
        throw new IllegalArgumentException(path + " must be a number");
    }

    public static String requiredString(Map<String, Object> object, String key, String path) {
        Object value = object.get(key);
        if (value == null) throw new IllegalArgumentException(path + "." + key + " is required");
        return string(value, path + "." + key);
    }

    public static long requiredInteger(Map<String, Object> object, String key, String path) {
        Object value = object.get(key);
        if (value == null) throw new IllegalArgumentException(path + "." + key + " is required");
        return integer(value, path + "." + key);
    }

    static void requireOnly(Map<String, Object> object, String path, String... allowed) {
        outer:
        for (String key : object.keySet()) {
            for (String candidate : allowed) {
                if (key.equals(candidate)) continue outer;
            }
            throw new IllegalArgumentException(path + " has unknown field '" + key + "'");
        }
    }

    private static final class Parser {
        private final String text;
        private int index;

        private Parser(String text) {
            this.text = text;
        }

        private Object value() {
            skipWhitespace();
            if (done()) throw error("expected a JSON value");
            return switch (text.charAt(index)) {
                case '{' -> objectValue();
                case '[' -> arrayValue();
                case '"' -> stringValue();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> numberValue();
            };
        }

        private Map<String, Object> objectValue() {
            expect('{');
            Map<String, Object> result = new LinkedHashMap<>();
            skipWhitespace();
            if (consume('}')) return result;
            while (true) {
                skipWhitespace();
                if (done() || text.charAt(index) != '"') throw error("object key must be a string");
                String key = stringValue();
                skipWhitespace();
                expect(':');
                if (result.put(key, value()) != null) throw error("duplicate object key '" + key + "'");
                skipWhitespace();
                if (consume('}')) return result;
                expect(',');
            }
        }

        private List<Object> arrayValue() {
            expect('[');
            List<Object> result = new ArrayList<>();
            skipWhitespace();
            if (consume(']')) return result;
            while (true) {
                result.add(value());
                skipWhitespace();
                if (consume(']')) return result;
                expect(',');
            }
        }

        private String stringValue() {
            expect('"');
            StringBuilder result = new StringBuilder();
            while (!done()) {
                char ch = text.charAt(index++);
                if (ch == '"') return result.toString();
                if (ch < 0x20) throw error("control character in string");
                if (ch != '\\') {
                    result.append(ch);
                    continue;
                }
                if (done()) throw error("unterminated escape");
                char escape = text.charAt(index++);
                switch (escape) {
                    case '"', '\\', '/' -> result.append(escape);
                    case 'b' -> result.append('\b');
                    case 'f' -> result.append('\f');
                    case 'n' -> result.append('\n');
                    case 'r' -> result.append('\r');
                    case 't' -> result.append('\t');
                    case 'u' -> result.append(unicodeEscape());
                    default -> throw error("invalid escape \\" + escape + "'");
                }
            }
            throw error("unterminated string");
        }

        private char unicodeEscape() {
            if (index + 4 > text.length()) throw error("short unicode escape");
            String hex = text.substring(index, index + 4);
            index += 4;
            try {
                return (char) Integer.parseInt(hex, 16);
            } catch (NumberFormatException exception) {
                throw error("invalid unicode escape");
            }
        }

        private Object numberValue() {
            int start = index;
            if (consume('-')) {
                if (done()) throw error("invalid number");
            }
            if (consume('0')) {
                if (!done() && Character.isDigit(text.charAt(index))) throw error("leading zero in number");
            } else {
                requireDigit();
                while (!done() && Character.isDigit(text.charAt(index))) index++;
            }
            boolean decimal = false;
            if (consume('.')) {
                decimal = true;
                requireDigit();
                while (!done() && Character.isDigit(text.charAt(index))) index++;
            }
            if (!done() && (text.charAt(index) == 'e' || text.charAt(index) == 'E')) {
                decimal = true;
                index++;
                if (!done() && (text.charAt(index) == '+' || text.charAt(index) == '-')) index++;
                requireDigit();
                while (!done() && Character.isDigit(text.charAt(index))) index++;
            }
            String literal = text.substring(start, index);
            try {
                return decimal ? Double.parseDouble(literal) : Long.parseLong(literal);
            } catch (NumberFormatException exception) {
                throw error("invalid number");
            }
        }

        private Object literal(String literal, Object result) {
            if (!text.startsWith(literal, index)) throw error("expected " + literal);
            index += literal.length();
            return result;
        }

        private void requireDigit() {
            if (done() || !Character.isDigit(text.charAt(index))) throw error("expected digit");
        }

        private void expect(char expected) {
            if (done() || text.charAt(index) != expected) throw error("expected '" + expected + "'");
            index++;
        }

        private boolean consume(char value) {
            if (!done() && text.charAt(index) == value) {
                index++;
                return true;
            }
            return false;
        }

        private void skipWhitespace() {
            while (!done() && Character.isWhitespace(text.charAt(index))) index++;
        }

        private boolean done() {
            return index >= text.length();
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " at character " + index);
        }
    }
}
