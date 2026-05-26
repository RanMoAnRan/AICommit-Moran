package com.moran.aicommit.git;

import java.util.List;
import java.util.stream.Collectors;

public final class DiffSanitizer {
    private static final List<String> IGNORED_PATH_FRAGMENTS = List.of(
            "/node_modules/", "/target/", "/build/", "/.idea/"
    );

    private DiffSanitizer() {
    }

    public static String sanitize(String diff) {
        if (diff == null || diff.isBlank()) {
            return "";
        }
        String[] blocks = diff.split("\\ndiff --git ");
        return java.util.Arrays.stream(blocks)
                .filter(block -> IGNORED_PATH_FRAGMENTS.stream().noneMatch(block::contains))
                .collect(Collectors.joining("\ndiff --git "))
                .trim();
    }
}
