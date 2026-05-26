package com.moran.aicommit.git;

public final class DiffTruncator {
    private DiffTruncator() {
    }

    public static String truncate(String diff, int maxChars) {
        if (diff == null || diff.isBlank()) {
            return "";
        }
        int limit = Math.max(1000, maxChars);
        if (diff.length() <= limit) {
            return diff;
        }
        return diff.substring(0, limit) + "\n\n[Diff 已被截断，请只根据已提供内容生成提交信息]";
    }
}
