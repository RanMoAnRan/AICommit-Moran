package com.moran.aicommit.git;

import java.util.List;

public record DiffResult(String diff, List<String> skippedSensitivePaths) {
    public static DiffResult empty() {
        return new DiffResult("", List.of());
    }
}
