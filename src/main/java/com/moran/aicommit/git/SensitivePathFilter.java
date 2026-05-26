package com.moran.aicommit.git;

import java.util.Locale;
import java.util.regex.Pattern;

public final class SensitivePathFilter {
    private SensitivePathFilter() {
    }

    public static boolean isSensitive(String path, String patternsText) {
        if (path == null || path.isBlank() || patternsText == null || patternsText.isBlank()) {
            return false;
        }
        String normalized = path.replace('\\', '/').toLowerCase(Locale.ROOT);
        for (String line : patternsText.split("\\R")) {
            String pattern = line.trim();
            if (pattern.isBlank() || pattern.startsWith("#")) {
                continue;
            }
            if (matches(normalized, pattern.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(String path, String pattern) {
        String normalizedPattern = pattern.replace('\\', '/');
        if (normalizedPattern.endsWith("/")) {
            return path.startsWith(normalizedPattern) || path.contains("/" + normalizedPattern);
        }
        String regex = globToRegex(normalizedPattern);
        return Pattern.matches(regex, path) || Pattern.matches("(.*/)?" + regex, path);
    }

    private static String globToRegex(String glob) {
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            char ch = glob.charAt(i);
            switch (ch) {
                case '*' -> regex.append(".*");
                case '?' -> regex.append('.');
                case '.', '(', ')', '+', '|', '^', '$', '@', '%', '{', '}', '[', ']', '\\' -> regex.append('\\').append(ch);
                default -> regex.append(ch);
            }
        }
        return regex.toString();
    }
}
