package com.moran.aicommit.settings;

import com.intellij.credentialStore.CredentialAttributes;
import com.intellij.credentialStore.Credentials;
import com.intellij.ide.passwordSafe.PasswordSafe;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import org.jetbrains.annotations.NotNull;

@Service(Service.Level.APP)
@State(name = "AiCommitSettings", storages = @Storage("aiCommitSettings.xml"))
public final class AiCommitSettings implements PersistentStateComponent<AiCommitSettings.StateData> {
    public static final int DEFAULT_MAX_DIFF_CHARS = 12000;
    public static final int MIN_MAX_DIFF_CHARS = 1000;
    public static final int MAX_MAX_DIFF_CHARS = 100000;
    public static final double DEFAULT_TEMPERATURE = 0.2;
    public static final double MIN_TEMPERATURE = 0.0;
    public static final double MAX_TEMPERATURE = 2.0;
    public static final String DEFAULT_COMMIT_STYLE = "Conventional Commit";
    public static final String CUSTOM_COMMIT_STYLE = "Custom";
    public static final String PROVIDER_OPENAI_COMPATIBLE = "OpenAI Compatible";
    public static final String PROVIDER_LOCAL_CLI = "Local CLI";
    public static final String CLI_PRESET_CLAUDE = "Claude Code";
    public static final String CLI_PRESET_GEMINI = "Gemini CLI";
    public static final String CLI_PRESET_CODEX = "Codex CLI";
    public static final String DEFAULT_CLI_COMMAND_TEMPLATE = "claude -p \"$(cat {{promptFile}})\" > {{outputFile}}";
    public static final int DEFAULT_CLI_TIMEOUT_SECONDS = 120;
    public static final int MIN_CLI_TIMEOUT_SECONDS = 10;
    public static final int MAX_CLI_TIMEOUT_SECONDS = 600;
    public static final String DEFAULT_CUSTOM_PROMPT_TEMPLATE = """
            请根据下面的 Git diff 生成一个{{language}}提交信息。

            团队格式示例：
            [模块] 动作说明

            要求：
            1. 只输出 commit message，不要输出解释。
            2. 不要编造 diff 中不存在的内容。

            Git diff:
            {{diff}}
            """.trim();
    public static final String DEFAULT_SENSITIVE_IGNORE_PATTERNS = """
            .env
            .env.*
            *.pem
            *.key
            *.p12
            *.pfx
            *.jks
            *.keystore
            id_rsa
            id_ed25519
            *secret*
            *password*
            *passwd*
            *token*
            *credential*
            """.trim();

    private StateData state = new StateData();

    public static final class StateData {
        public String baseUrl = "https://api.openai.com/v1";
        public String model = "";
        public String providerType = PROVIDER_OPENAI_COMPATIBLE;
        public String cliPreset = CLI_PRESET_CLAUDE;
        public String cliCommandTemplate = DEFAULT_CLI_COMMAND_TEMPLATE;
        public int cliTimeoutSeconds = DEFAULT_CLI_TIMEOUT_SECONDS;
        public String language = "中文";
        public String commitStyle = DEFAULT_COMMIT_STYLE;
        public String customPromptTemplate = DEFAULT_CUSTOM_PROMPT_TEMPLATE;
        public String sensitiveIgnorePatterns = DEFAULT_SENSITIVE_IGNORE_PATTERNS;
        public int maxDiffChars = DEFAULT_MAX_DIFF_CHARS;
        public double temperature = DEFAULT_TEMPERATURE;
    }

    @Override
    public StateData getState() {
        return state;
    }

    @Override
    public void loadState(@NotNull StateData state) {
        this.state = state;
        this.state.cliPreset = normalizeCliPreset(this.state.cliPreset);
        this.state.cliCommandTemplate = defaultCommandForPreset(this.state.cliPreset);
    }

    public static boolean isLegacyCliCommand(String preset, String commandTemplate) {
        if (commandTemplate == null) {
            return false;
        }
        String command = commandTemplate.trim();
        if (CLI_PRESET_CLAUDE.equals(preset)) {
            return "claude -p {{promptFile}}".equals(command)
                    || "claude -p \"$(cat {{promptFile}})\"".equals(command);
        }
        if (CLI_PRESET_GEMINI.equals(preset)) {
            return "gemini -p {{promptFile}}".equals(command)
                    || "gemini -p \"$(cat {{promptFile}})\"".equals(command);
        }
        if (CLI_PRESET_CODEX.equals(preset)) {
            return "codex exec --skip-git-repo-check - < {{promptFile}}".equals(command)
                    || "codex exec --skip-git-repo-check {{promptFile}}".equals(command);
        }
        return false;
    }

    public boolean isConfigured() {
        if (PROVIDER_LOCAL_CLI.equals(state.providerType)) {
            return !defaultCommandForPreset(normalizeCliPreset(state.cliPreset)).isBlank();
        }
        return !state.baseUrl.isBlank() && !state.model.isBlank() && !getApiKey().isBlank();
    }

    public static String normalizeCliPreset(String preset) {
        if (CLI_PRESET_GEMINI.equals(preset)) {
            return CLI_PRESET_GEMINI;
        }
        if (CLI_PRESET_CODEX.equals(preset)) {
            return CLI_PRESET_CODEX;
        }
        return CLI_PRESET_CLAUDE;
    }

    public static String normalizeBaseUrl(String baseUrl) {
        String result = baseUrl == null ? "" : baseUrl.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    public static int normalizeMaxDiffChars(int maxDiffChars) {
        return Math.max(MIN_MAX_DIFF_CHARS, Math.min(MAX_MAX_DIFF_CHARS, maxDiffChars));
    }

    public static double normalizeTemperature(double temperature) {
        return Math.max(MIN_TEMPERATURE, Math.min(MAX_TEMPERATURE, temperature));
    }

    public static int normalizeCliTimeoutSeconds(int timeoutSeconds) {
        return Math.max(MIN_CLI_TIMEOUT_SECONDS, Math.min(MAX_CLI_TIMEOUT_SECONDS, timeoutSeconds));
    }

    public static String defaultCommandForPreset(String preset) {
        return switch (normalizeCliPreset(preset)) {
            case CLI_PRESET_GEMINI -> "gemini -p \"$(cat {{promptFile}})\" > {{outputFile}}";
            case CLI_PRESET_CODEX -> "codex exec --skip-git-repo-check --color never --output-last-message {{outputFile}} - < {{promptFile}}";
            default -> DEFAULT_CLI_COMMAND_TEMPLATE;
        };
    }

    public String getApiKey() {
        String password = PasswordSafe.getInstance().getPassword(credentialAttributes());
        return password == null ? "" : password;
    }

    public void setApiKey(String apiKey) {
        PasswordSafe.getInstance().set(credentialAttributes(), new Credentials("ai-commit", apiKey == null ? "" : apiKey));
    }

    private CredentialAttributes credentialAttributes() {
        return new CredentialAttributes("AI Commit OpenAI Compatible API Key");
    }

    public static AiCommitSettings getInstance() {
        return ApplicationManager.getApplication().getService(AiCommitSettings.class);
    }
}
