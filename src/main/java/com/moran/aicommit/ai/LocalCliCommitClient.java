package com.moran.aicommit.ai;

import com.moran.aicommit.settings.AiCommitSettings;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class LocalCliCommitClient {
    private final AiCommitSettings settings;

    public LocalCliCommitClient(AiCommitSettings settings) {
        this.settings = settings;
    }

    public String generateCommitMessage(String prompt, String projectDir) throws Exception {
        AiCommitSettings.StateData state = settings.getState();
        return runCli(state.cliCommandTemplate, prompt, projectDir, state.cliTimeoutSeconds);
    }

    public String testConnection(String commandTemplate, String projectDir, int timeoutSeconds) throws Exception {
        return runCli(commandTemplate, "请只回复：AICommit-Moran OK", projectDir, timeoutSeconds);
    }

    private String runCli(String commandTemplate, String prompt, String projectDir, int timeoutSeconds) throws Exception {
        if (commandTemplate == null || commandTemplate.isBlank()) {
            throw new IllegalStateException("CLI 命令模板为空，请重新选择 CLI Preset");
        }
        Path promptFile = Files.createTempFile("ai-commit-prompt-", ".txt");
        Path outputFile = Files.createTempFile("ai-commit-output-", ".txt");
        Path logFile = Files.createTempFile("ai-commit-cli-log-", ".txt");
        try {
            Files.writeString(promptFile, prompt == null ? "" : prompt, StandardCharsets.UTF_8);
            Files.writeString(outputFile, "", StandardCharsets.UTF_8);
            String command = commandTemplate
                    .replace("{{promptFile}}", shellQuote(promptFile.toAbsolutePath().toString()))
                    .replace("{{outputFile}}", shellQuote(outputFile.toAbsolutePath().toString()))
                    .replace("{{prompt}}", shellQuote(prompt == null ? "" : prompt))
                    .replace("{{model}}", "")
                    .replace("{{projectDir}}", shellQuote(projectDir == null ? "" : projectDir));
            if (command.isBlank()) {
                throw new IllegalStateException("CLI 命令模板解析后为空，请重新选择 CLI Preset");
            }

            ProcessBuilder builder = new ProcessBuilder(shellPath(), "-lc", shellBootstrapCommand(command))
                    .redirectErrorStream(true)
                    .redirectOutput(logFile.toFile());
            if (projectDir != null && !projectDir.isBlank()) {
                builder.directory(new File(projectDir));
            }
            Process process = builder.start();
            boolean finished = process.waitFor(
                    AiCommitSettings.normalizeCliTimeoutSeconds(timeoutSeconds),
                    TimeUnit.SECONDS
            );
            if (!finished) {
                process.destroyForcibly();
                throw new IllegalStateException("本地 CLI 调用超时");
            }
            String output = readFile(logFile).trim();
            if (process.exitValue() != 0) {
                throw new IllegalStateException(buildFailureMessage(process.exitValue(), output));
            }
            String result = readResult(outputFile, output);
            if (result.isBlank()) {
                throw new IllegalStateException("本地 CLI 返回内容为空");
            }
            return result;
        } finally {
            Files.deleteIfExists(promptFile);
            Files.deleteIfExists(outputFile);
            Files.deleteIfExists(logFile);
        }
    }

    private String readResult(Path outputFile, String stdout) throws IOException {
        String fileOutput = readFile(outputFile).trim();
        if (!fileOutput.isBlank()) {
            return extractFinalMessage(fileOutput).trim();
        }
        return extractFinalMessage(stdout).trim();
    }

    private String extractFinalMessage(String stdout) {
        if (stdout == null || stdout.isBlank()) {
            return "";
        }
        String normalized = stripAnsi(stdout).replace("\r\n", "\n").trim();
        List<String> lines = Arrays.asList(normalized.split("\n"));

        int tokenIndex = lastIndexOfLine(lines, "tokens used");
        if (tokenIndex >= 0) {
            int start = tokenIndex + 1;
            if (start < lines.size() && lines.get(start).trim().matches("[\\d,]+")) {
                start++;
            }
            String tail = joinLines(lines, start, lines.size()).trim();
            if (!tail.isBlank()) {
                return tail;
            }
        }

        int codexIndex = lastIndexOfLine(lines, "codex");
        if (codexIndex >= 0) {
            int end = tokenIndex > codexIndex ? tokenIndex : lines.size();
            String candidate = joinLines(lines, codexIndex + 1, end).trim();
            if (!candidate.isBlank()) {
                return candidate;
            }
        }

        return normalized;
    }

    private int lastIndexOfLine(List<String> lines, String value) {
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (value.equals(lines.get(i).trim())) {
                return i;
            }
        }
        return -1;
    }

    private String joinLines(List<String> lines, int start, int end) {
        StringBuilder builder = new StringBuilder();
        for (int i = Math.max(0, start); i < Math.min(end, lines.size()); i++) {
            if (!builder.isEmpty()) {
                builder.append('\n');
            }
            builder.append(lines.get(i));
        }
        return builder.toString();
    }

    private String stripAnsi(String value) {
        return value.replaceAll("\\u001B\\[[;\\d]*m", "");
    }

    private String readFile(Path file) throws IOException {
        if (file == null || !Files.exists(file)) {
            return "";
        }
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private String shellPath() {
        return new File("/bin/zsh").exists() ? "/bin/zsh" : "/bin/sh";
    }

    private String shellBootstrapCommand(String command) {
        return "source ~/.zprofile >/dev/null 2>&1; source ~/.zshrc >/dev/null 2>&1; " + command;
    }

    private String shellQuote(String value) {
        return "'" + (value == null ? "" : value).replace("'", "'\"'\"'") + "'";
    }

    private String buildFailureMessage(int exitCode, String output) {
        String message = "本地 CLI 调用失败，退出码 " + exitCode + "：\n" + take(output, 1200);
        if (exitCode == 127 || output.contains("command not found") || output.contains("No such file or directory")) {
            message += "\n\n如果命令在终端可用但 IDEA 中不可用，请确认 ~/.zshrc / ~/.zprofile 中已经配置对应 PATH，" +
                    "或从终端启动 IDEA 后再试。";
        }
        return message;
    }

    private String take(String value, int length) {
        if (value == null || value.length() <= length) {
            return value == null ? "" : value;
        }
        return value.substring(0, length);
    }
}
