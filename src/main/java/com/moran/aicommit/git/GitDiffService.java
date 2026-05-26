package com.moran.aicommit.git;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vcs.changes.ContentRevision;

import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public class GitDiffService {
    private final Project project;
    private final String sensitiveIgnorePatterns;

    public GitDiffService(Project project, String sensitiveIgnorePatterns) {
        this.project = project;
        this.sensitiveIgnorePatterns = sensitiveIgnorePatterns;
    }

    public DiffResult getCurrentDiff(int maxChars) throws Exception {
        String basePath = project.getBasePath();
        if (basePath == null || basePath.isBlank()) {
            return DiffResult.empty();
        }
        File workDir = new File(basePath);
        List<String> allPaths = collectAllChangedPaths(workDir);
        FilteredPaths filteredPaths = filterSensitivePaths(allPaths);
        if (filteredPaths.safePaths().isEmpty()) {
            return new DiffResult("", filteredPaths.skippedSensitivePaths());
        }
        String unstaged = runGitDiff(workDir, false, filteredPaths.safePaths());
        String staged = runGitDiff(workDir, true, filteredPaths.safePaths());
        String raw = joinDiffs(unstaged, staged);
        return new DiffResult(DiffTruncator.truncate(DiffSanitizer.sanitize(raw), maxChars), filteredPaths.skippedSensitivePaths());
    }

    public DiffResult getDiffForChanges(List<Change> changes, List<FilePath> unversionedFiles, int maxChars) throws Exception {
        String basePath = project.getBasePath();
        if (basePath == null || basePath.isBlank()) {
            return DiffResult.empty();
        }
        File workDir = new File(basePath);
        List<String> paths = collectRelativePaths(workDir, changes);
        paths.addAll(collectRelativeFilePaths(workDir, unversionedFiles));

        FilteredPaths filteredPaths = filterSensitivePaths(paths);
        String raw = "";
        if (!filteredPaths.safePaths().isEmpty()) {
            String unstaged = runGitDiff(workDir, false, filteredPaths.safePaths());
            String staged = runGitDiff(workDir, true, filteredPaths.safePaths());
            raw = joinDiffs(unstaged, staged);
        }
        String unversioned = buildUnversionedSection(workDir, filteredPaths.safePaths());
        if (!unversioned.isBlank()) {
            raw = raw.isBlank() ? unversioned : raw + "\n\n" + unversioned;
        }
        return new DiffResult(DiffTruncator.truncate(DiffSanitizer.sanitize(raw), maxChars), filteredPaths.skippedSensitivePaths());
    }

    private String joinDiffs(String unstaged, String staged) {
        StringBuilder sb = new StringBuilder();
        if (unstaged != null && !unstaged.isBlank()) {
            sb.append("[Unstaged changes]\n").append(unstaged.trim()).append("\n");
        }
        if (staged != null && !staged.isBlank()) {
            if (!sb.isEmpty()) {
                sb.append("\n");
            }
            sb.append("[Staged changes]\n").append(staged.trim()).append("\n");
        }
        return sb.toString();
    }

    private String runGitDiff(File workDir, boolean staged) throws Exception {
        return runGitDiff(workDir, staged, List.of("."));
    }

    private List<String> collectAllChangedPaths(File workDir) throws Exception {
        Set<String> paths = new LinkedHashSet<>();
        collectGitDiffNames(paths, workDir, false);
        collectGitDiffNames(paths, workDir, true);
        if (paths.isEmpty()) {
            paths.add(".");
        }
        return new ArrayList<>(paths);
    }

    private void collectGitDiffNames(Set<String> paths, File workDir, boolean staged) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.add("diff");
        if (staged) {
            command.add("--cached");
        }
        command.add("--name-only");
        command.add("--");
        Process process = new ProcessBuilder(command)
                .directory(workDir)
                .redirectErrorStream(true)
                .start();
        byte[] bytes = process.getInputStream().readAllBytes();
        boolean finished = process.waitFor(15, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IllegalStateException("读取 Git diff 文件列表超时");
        }
        String output = new String(bytes, StandardCharsets.UTF_8);
        if (process.exitValue() != 0) {
            throw new IllegalStateException("当前项目不是 Git 仓库，或无法读取 Git diff 文件列表：\n" + output);
        }
        for (String line : output.split("\\R")) {
            String path = line.trim();
            if (!path.isBlank()) {
                paths.add(path);
            }
        }
    }

    private String runGitDiff(File workDir, boolean staged, List<String> paths) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.add("diff");
        if (staged) {
            command.add("--cached");
        }
        command.add("--");
        command.addAll(paths);
        ProcessBuilder builder = new ProcessBuilder(command);
        Process process = builder
                .directory(workDir)
                .redirectErrorStream(true)
                .start();
        byte[] bytes = process.getInputStream().readAllBytes();
        boolean finished = process.waitFor(15, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IllegalStateException("读取 Git diff 超时");
        }
        String output = new String(bytes, StandardCharsets.UTF_8);
        if (process.exitValue() != 0) {
            throw new IllegalStateException("当前项目不是 Git 仓库，或无法读取 Git diff：\n" + output);
        }
        return output;
    }

    private List<String> collectRelativePaths(File workDir, List<Change> changes) {
        Set<String> paths = new LinkedHashSet<>();
        if (changes == null) {
            return new ArrayList<>(paths);
        }
        for (Change change : changes) {
            addPath(paths, workDir, change.getBeforeRevision());
            addPath(paths, workDir, change.getAfterRevision());
        }
        return new ArrayList<>(paths);
    }

    private List<String> collectRelativeFilePaths(File workDir, List<FilePath> filePaths) {
        Set<String> paths = new LinkedHashSet<>();
        if (filePaths == null) {
            return new ArrayList<>(paths);
        }
        for (FilePath filePath : filePaths) {
            if (filePath == null) {
                continue;
            }
            String relative = toRelativePath(workDir, filePath.getIOFile());
            if (relative != null && !relative.isBlank()) {
                paths.add(relative);
            }
        }
        return new ArrayList<>(paths);
    }

    private void addPath(Set<String> paths, File workDir, ContentRevision revision) {
        if (revision == null || revision.getFile() == null) {
            return;
        }
        FilePath filePath = revision.getFile();
        String relative = toRelativePath(workDir, filePath.getIOFile());
        if (relative != null && !relative.isBlank()) {
            paths.add(relative);
        }
    }

    private String toRelativePath(File workDir, File file) {
        try {
            return workDir.toPath().toAbsolutePath().normalize()
                    .relativize(file.toPath().toAbsolutePath().normalize())
                    .toString()
                    .replace(File.separatorChar, '/');
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private FilteredPaths filterSensitivePaths(List<String> paths) {
        Set<String> safePaths = new LinkedHashSet<>();
        Set<String> skippedSensitivePaths = new LinkedHashSet<>();
        for (String path : paths) {
            if (SensitivePathFilter.isSensitive(path, sensitiveIgnorePatterns)) {
                skippedSensitivePaths.add(path);
            } else {
                safePaths.add(path);
            }
        }
        return new FilteredPaths(new ArrayList<>(safePaths), new ArrayList<>(skippedSensitivePaths));
    }

    private String buildUnversionedSection(File workDir, List<String> paths) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (String path : paths) {
            File file = new File(workDir, path);
            if (!file.isFile()) {
                continue;
            }
            String status = runGitStatus(workDir, path).trim();
            if (!status.startsWith("??")) {
                continue;
            }
            if (sb.isEmpty()) {
                sb.append("[Unversioned files]\n");
            }
            sb.append("diff --git a/").append(path).append(" b/").append(path).append("\n")
                    .append("new file mode 100644\n")
                    .append("--- /dev/null\n")
                    .append("+++ b/").append(path).append("\n")
                    .append("@@ new file @@\n")
                    .append(Files.readString(file.toPath(), StandardCharsets.UTF_8))
                    .append("\n");
        }
        return sb.toString().trim();
    }

    private String runGitStatus(File workDir, String path) throws Exception {
        Process process = new ProcessBuilder("git", "status", "--porcelain", "--", path)
                .directory(workDir)
                .redirectErrorStream(true)
                .start();
        byte[] bytes = process.getInputStream().readAllBytes();
        boolean finished = process.waitFor(15, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IllegalStateException("读取 Git status 超时");
        }
        String output = new String(bytes, StandardCharsets.UTF_8);
        if (process.exitValue() != 0) {
            throw new IllegalStateException("当前项目不是 Git 仓库，或无法读取 Git status：\n" + output);
        }
        return output;
    }

    private record FilteredPaths(List<String> safePaths, List<String> skippedSensitivePaths) {
    }
}
