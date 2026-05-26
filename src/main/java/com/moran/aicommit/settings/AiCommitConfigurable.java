package com.moran.aicommit.settings;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.ui.Messages;
import com.intellij.ui.components.JBPasswordField;
import com.moran.aicommit.ai.AiCommitClient;
import com.moran.aicommit.ai.LocalCliCommitClient;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class AiCommitConfigurable implements Configurable {
    private static final String[] PROVIDER_TYPES = {
            AiCommitSettings.PROVIDER_OPENAI_COMPATIBLE,
            AiCommitSettings.PROVIDER_LOCAL_CLI
    };
    private static final String[] CLI_PRESETS = {
            AiCommitSettings.CLI_PRESET_CLAUDE,
            AiCommitSettings.CLI_PRESET_GEMINI,
            AiCommitSettings.CLI_PRESET_CODEX
    };
    private static final String[] LANGUAGES = {"中文", "English", "日本語", "한국어"};
    private static final String[] COMMIT_STYLES = {
            "Conventional Commit",
            "简洁中文",
            "详细中文",
            "English Conventional Commit",
            "Custom"
    };

    private final AiCommitSettings settings = AiCommitSettings.getInstance();
    private JComboBox<String> providerTypeComboBox;
    private JComboBox<String> cliPresetComboBox;
    private JTextField cliCommandTemplateField;
    private JTextField cliTimeoutSecondsField;
    private JTextField baseUrlField;
    private JComboBox<String> modelComboBox;
    private JComboBox<String> languageComboBox;
    private JComboBox<String> commitStyleComboBox;
    private JTextArea customPromptTemplateArea;
    private JTextField maxDiffCharsField;
    private JTextField temperatureField;
    private JTextArea sensitiveIgnorePatternsArea;
    private JBPasswordField apiKeyField;
    private JButton testConnectionButton;
    private JButton refreshModelsButton;
    private JButton testCliButton;
    private final List<JComponent> openAiOnlyComponents = new ArrayList<>();
    private final List<JComponent> localCliOnlyComponents = new ArrayList<>();
    private final List<JComponent> customPromptOnlyComponents = new ArrayList<>();

    @Override
    public String getDisplayName() {
        return "AICommit-Moran";
    }

    @Override
    public @Nullable JComponent createComponent() {
        openAiOnlyComponents.clear();
        localCliOnlyComponents.clear();
        customPromptOnlyComponents.clear();

        providerTypeComboBox = new JComboBox<>(PROVIDER_TYPES);
        providerTypeComboBox.setSelectedItem(settings.getState().providerType);
        providerTypeComboBox.addActionListener(event -> updateVisibility());

        cliPresetComboBox = new JComboBox<>(CLI_PRESETS);
        cliPresetComboBox.setSelectedItem(AiCommitSettings.normalizeCliPreset(settings.getState().cliPreset));
        cliPresetComboBox.addActionListener(event -> applyCliPreset(true));
        cliCommandTemplateField = new JTextField(AiCommitSettings.defaultCommandForPreset(getComboBoxText(cliPresetComboBox)), 36);
        cliTimeoutSecondsField = new JTextField(String.valueOf(settings.getState().cliTimeoutSeconds), 36);

        baseUrlField = new JTextField(settings.getState().baseUrl, 36);
        modelComboBox = new JComboBox<>();
        modelComboBox.setEditable(true);
        setComboBoxText(modelComboBox, settings.getState().model);

        languageComboBox = new JComboBox<>(LANGUAGES);
        languageComboBox.setEditable(false);
        languageComboBox.setSelectedItem(settings.getState().language == null || settings.getState().language.isBlank() ? "中文" : settings.getState().language);

        commitStyleComboBox = new JComboBox<>(COMMIT_STYLES);
        commitStyleComboBox.setEditable(false);
        commitStyleComboBox.setSelectedItem(settings.getState().commitStyle == null || settings.getState().commitStyle.isBlank()
                ? AiCommitSettings.DEFAULT_COMMIT_STYLE
                : settings.getState().commitStyle);
        commitStyleComboBox.addActionListener(event -> updateVisibility());

        customPromptTemplateArea = new JTextArea(settings.getState().customPromptTemplate, 9, 36);
        customPromptTemplateArea.setLineWrap(true);
        customPromptTemplateArea.setWrapStyleWord(true);

        maxDiffCharsField = new JTextField(String.valueOf(settings.getState().maxDiffChars), 36);
        temperatureField = new JTextField(String.valueOf(settings.getState().temperature), 36);
        sensitiveIgnorePatternsArea = new JTextArea(settings.getState().sensitiveIgnorePatterns, 7, 36);
        sensitiveIgnorePatternsArea.setLineWrap(false);
        apiKeyField = new JBPasswordField();
        apiKeyField.setText(settings.getApiKey());
        testConnectionButton = new JButton("测试连接");
        testConnectionButton.addActionListener(event -> testConnection());
        refreshModelsButton = new JButton("刷新模型列表");
        refreshModelsButton.addActionListener(event -> refreshModels(true));
        testCliButton = new JButton("测试 CLI");
        testCliButton.addActionListener(event -> testCli());

        JPanel panel = new JPanel(new GridBagLayout());
        addRow(panel, 0, "Provider Type:", providerTypeComboBox, "OpenAI Compatible 使用 Base URL/API Key；Local CLI 调用本机 claude/gemini/codex 命令。");
        openAiOnlyComponents.addAll(addRow(panel, 1, "Base URL:", baseUrlField, "OpenAI-compatible API 地址，例如：https://api.openai.com/v1"));
        openAiOnlyComponents.addAll(addRow(panel, 2, "API Key:", apiKeyField, "API 密钥会保存到 JetBrains PasswordSafe，不写入项目文件。"));
        openAiOnlyComponents.addAll(addModelRow(panel, 3));
        localCliOnlyComponents.addAll(addCliPresetRow(panel, 4));
        localCliOnlyComponents.addAll(addRow(panel, 6, "CLI Timeout Seconds:", cliTimeoutSecondsField, "本地 CLI 超时时间，范围 10-600 秒。"));
        addRow(panel, 7, "Language:", languageComboBox, "提交信息输出语言，默认：中文。");
        addRow(panel, 8, "Commit Style:", commitStyleComboBox, "提交风格模板；选择 Custom 时使用下面的自定义 Prompt 模板。");
        customPromptOnlyComponents.addAll(addRow(panel, 9, "Custom Prompt Template:", new JScrollPane(customPromptTemplateArea), "支持变量：{{diff}}、{{language}}、{{commitStyle}}。选择 Custom 时生效。"));
        addRow(panel, 10, "Max Diff Chars:", maxDiffCharsField, "发送给模型的最大 diff 字符数，范围 1000-100000，默认 12000。");
        openAiOnlyComponents.addAll(addRow(panel, 11, "Temperature:", temperatureField, "生成随机性，范围 0-2，默认 0.2。"));
        addRow(panel, 12, "Sensitive Ignore Patterns:", new JScrollPane(sensitiveIgnorePatternsArea), "每行一个 glob 规则，支持 * 和 ?，以 # 开头为注释；匹配到的文件不会发送给 AI。");
        updateVisibility();
        refreshModels(false);
        return panel;
    }

    private List<JComponent> addRow(JPanel panel, int row, String label, JComponent field, String helpText) {
        int baseRow = row * 2;
        GridBagConstraints labelConstraints = new GridBagConstraints();
        labelConstraints.gridx = 0;
        labelConstraints.gridy = baseRow;
        labelConstraints.insets = new Insets(4, 4, 4, 8);
        labelConstraints.anchor = GridBagConstraints.WEST;
        JLabel labelComponent = new JLabel(label);
        panel.add(labelComponent, labelConstraints);

        GridBagConstraints fieldConstraints = new GridBagConstraints();
        fieldConstraints.gridx = 1;
        fieldConstraints.gridy = baseRow;
        fieldConstraints.insets = new Insets(4, 4, 4, 4);
        fieldConstraints.fill = GridBagConstraints.HORIZONTAL;
        fieldConstraints.weightx = 1.0;
        panel.add(field, fieldConstraints);

        GridBagConstraints helpConstraints = new GridBagConstraints();
        helpConstraints.gridx = 1;
        helpConstraints.gridy = baseRow + 1;
        helpConstraints.insets = new Insets(0, 4, 6, 4);
        helpConstraints.anchor = GridBagConstraints.WEST;
        JLabel helpLabel = new JLabel(helpText);
        helpLabel.setForeground(Color.GRAY);
        panel.add(helpLabel, helpConstraints);
        return List.of(labelComponent, field, helpLabel);
    }

    private List<JComponent> addModelRow(JPanel panel, int row) {
        JPanel modelPanel = new JPanel(new BorderLayout(8, 0));
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttonPanel.add(refreshModelsButton);
        buttonPanel.add(testConnectionButton);
        modelPanel.add(modelComboBox, BorderLayout.CENTER);
        modelPanel.add(buttonPanel, BorderLayout.EAST);
        return addRow(panel, row, "Model:", modelPanel, "选好模型后可直接测试连接；如果中转站不支持 /models，也可以手动输入。");
    }

    private List<JComponent> addCliPresetRow(JPanel panel, int row) {
        JPanel cliPanel = new JPanel(new BorderLayout(8, 0));
        cliPanel.add(cliPresetComboBox, BorderLayout.CENTER);
        cliPanel.add(testCliButton, BorderLayout.EAST);
        return addRow(panel, row, "CLI Preset:", cliPanel, "选择本机 CLI：Claude Code、Gemini CLI 或 Codex CLI。选好后可直接测试 CLI。");
    }

    private void updateVisibility() {
        boolean localCli = AiCommitSettings.PROVIDER_LOCAL_CLI.equals(getComboBoxText(providerTypeComboBox));
        setComponentsVisible(openAiOnlyComponents, !localCli);
        setComponentsVisible(localCliOnlyComponents, localCli);
        if (refreshModelsButton != null) {
            refreshModelsButton.setVisible(!localCli);
        }
        if (testConnectionButton != null) {
            testConnectionButton.setVisible(!localCli);
        }
        if (testCliButton != null) {
            testCliButton.setVisible(localCli);
        }

        boolean customStyle = AiCommitSettings.CUSTOM_COMMIT_STYLE.equals(getComboBoxText(commitStyleComboBox));
        setComponentsVisible(customPromptOnlyComponents, customStyle);

        JComponent root = providerTypeComboBox == null ? null : (JComponent) SwingUtilities.getAncestorOfClass(JPanel.class, providerTypeComboBox);
        if (root != null) {
            root.revalidate();
            root.repaint();
        }
    }

    private void setComponentsVisible(List<JComponent> components, boolean visible) {
        for (JComponent component : components) {
            component.setVisible(visible);
        }
    }

    @Override
    public boolean isModified() {
        return !settings.getState().providerType.equals(getComboBoxText(providerTypeComboBox))
                || !AiCommitSettings.normalizeCliPreset(settings.getState().cliPreset).equals(getComboBoxText(cliPresetComboBox))
                || !settings.getState().cliCommandTemplate.equals(selectedCliCommandTemplate())
                || settings.getState().cliTimeoutSeconds != parseCliTimeoutSeconds()
                || !settings.getState().baseUrl.equals(AiCommitSettings.normalizeBaseUrl(baseUrlField.getText()))
                || !settings.getState().model.equals(getComboBoxText(modelComboBox))
                || !settings.getState().language.equals(getComboBoxText(languageComboBox))
                || !settings.getState().commitStyle.equals(getComboBoxText(commitStyleComboBox))
                || !settings.getState().customPromptTemplate.equals(customPromptTemplateArea.getText().trim())
                || settings.getState().maxDiffChars != parseMaxDiffChars()
                || Double.compare(settings.getState().temperature, parseTemperature()) != 0
                || !settings.getState().sensitiveIgnorePatterns.equals(sensitiveIgnorePatternsArea.getText().trim())
                || !settings.getApiKey().equals(new String(apiKeyField.getPassword()));
    }

    @Override
    public void apply() {
        settings.getState().baseUrl = AiCommitSettings.normalizeBaseUrl(baseUrlField.getText());
        settings.getState().providerType = getComboBoxText(providerTypeComboBox).isBlank()
                ? AiCommitSettings.PROVIDER_OPENAI_COMPATIBLE
                : getComboBoxText(providerTypeComboBox);
        settings.getState().cliPreset = AiCommitSettings.normalizeCliPreset(getComboBoxText(cliPresetComboBox));
        settings.getState().cliCommandTemplate = selectedCliCommandTemplate();
        settings.getState().cliTimeoutSeconds = parseCliTimeoutSeconds();
        settings.getState().model = getComboBoxText(modelComboBox);
        settings.getState().language = getComboBoxText(languageComboBox).isBlank() ? "中文" : getComboBoxText(languageComboBox);
        settings.getState().commitStyle = getComboBoxText(commitStyleComboBox).isBlank()
                ? AiCommitSettings.DEFAULT_COMMIT_STYLE
                : getComboBoxText(commitStyleComboBox);
        settings.getState().customPromptTemplate = customPromptTemplateArea.getText().trim().isBlank()
                ? AiCommitSettings.DEFAULT_CUSTOM_PROMPT_TEMPLATE
                : customPromptTemplateArea.getText().trim();
        settings.getState().maxDiffChars = parseMaxDiffChars();
        settings.getState().temperature = parseTemperature();
        settings.getState().sensitiveIgnorePatterns = sensitiveIgnorePatternsArea.getText().trim().isBlank()
                ? AiCommitSettings.DEFAULT_SENSITIVE_IGNORE_PATTERNS
                : sensitiveIgnorePatternsArea.getText().trim();
        settings.setApiKey(new String(apiKeyField.getPassword()));
        reset();
    }

    @Override
    public void reset() {
        baseUrlField.setText(settings.getState().baseUrl);
        providerTypeComboBox.setSelectedItem(settings.getState().providerType);
        cliPresetComboBox.setSelectedItem(AiCommitSettings.normalizeCliPreset(settings.getState().cliPreset));
        cliCommandTemplateField.setText(selectedCliCommandTemplate());
        cliTimeoutSecondsField.setText(String.valueOf(settings.getState().cliTimeoutSeconds));
        setComboBoxText(modelComboBox, settings.getState().model);
        languageComboBox.setSelectedItem(settings.getState().language);
        commitStyleComboBox.setSelectedItem(settings.getState().commitStyle);
        customPromptTemplateArea.setText(settings.getState().customPromptTemplate);
        maxDiffCharsField.setText(String.valueOf(settings.getState().maxDiffChars));
        temperatureField.setText(String.valueOf(settings.getState().temperature));
        sensitiveIgnorePatternsArea.setText(settings.getState().sensitiveIgnorePatterns);
        apiKeyField.setText(settings.getApiKey());
        updateVisibility();
    }

    @Override
    public void disposeUIResources() {
        if (apiKeyField != null) {
            Arrays.fill(apiKeyField.getPassword(), '\0');
        }
    }

    private void testConnection() {
        if (AiCommitSettings.PROVIDER_LOCAL_CLI.equals(getComboBoxText(providerTypeComboBox))) {
            testCli();
            return;
        }
        String baseUrl = AiCommitSettings.normalizeBaseUrl(baseUrlField.getText());
        String apiKey = new String(apiKeyField.getPassword());
        String model = getComboBoxText(modelComboBox);
        double temperature = parseTemperature();

        if (baseUrl.isBlank() || apiKey.isBlank() || model.isBlank()) {
            Messages.showWarningDialog("请先填写 Base URL、API Key 和 Model。", "AICommit-Moran");
            return;
        }

        testConnectionButton.setEnabled(false);
        ProgressManager.getInstance().run(new Task.Backgroundable(null, "Testing AICommit-Moran Connection", true) {
            @Override
            public void run(ProgressIndicator indicator) {
                try {
                    indicator.setText("正在测试 AI 接口连接...");
                    String response = new AiCommitClient(settings).testConnection(baseUrl, apiKey, model, temperature);
                    ApplicationManager.getApplication().invokeLater(() -> {
                        testConnectionButton.setEnabled(true);
                        Messages.showInfoMessage("连接成功，模型返回：\n" + take(response, 300), "AICommit-Moran");
                    });
                } catch (Exception ex) {
                    ApplicationManager.getApplication().invokeLater(() -> {
                        testConnectionButton.setEnabled(true);
                        Messages.showErrorDialog(take(ex.getMessage() == null ? "连接失败" : ex.getMessage(), 800), "AICommit-Moran");
                    });
                }
            }
        });
    }

    private void testCli() {
        applyCliPreset(true);
        String commandTemplate = selectedCliCommandTemplate();
        int timeoutSeconds = parseCliTimeoutSeconds();
        if (commandTemplate.isBlank()) {
            Messages.showWarningDialog("请先选择 CLI Preset。", "AICommit-Moran");
            return;
        }

        testCliButton.setEnabled(false);
        ProgressManager.getInstance().run(new Task.Backgroundable(null, "Testing AICommit-Moran CLI", true) {
            @Override
            public void run(ProgressIndicator indicator) {
                try {
                    indicator.setText("正在测试本地 CLI...");
                    String response = new LocalCliCommitClient(settings).testConnection(commandTemplate, null, timeoutSeconds);
                    ApplicationManager.getApplication().invokeLater(() -> {
                        testCliButton.setEnabled(true);
                        Messages.showInfoMessage("CLI 调用成功，返回：\n" + take(response, 300), "AICommit-Moran");
                    });
                } catch (Exception ex) {
                    ApplicationManager.getApplication().invokeLater(() -> {
                        testCliButton.setEnabled(true);
                        Messages.showErrorDialog(take(ex.getMessage() == null ? "CLI 调用失败" : ex.getMessage(), 1000), "AICommit-Moran");
                    });
                }
            }
        });
    }

    private void applyCliPreset(boolean force) {
        if (cliPresetComboBox == null || cliCommandTemplateField == null) {
            return;
        }
        if (force || cliCommandTemplateField.getText().trim().isBlank()) {
            cliCommandTemplateField.setText(selectedCliCommandTemplate());
        }
    }

    private String selectedCliCommandTemplate() {
        return AiCommitSettings.defaultCommandForPreset(AiCommitSettings.normalizeCliPreset(getComboBoxText(cliPresetComboBox)));
    }

    private void refreshModels(boolean showResult) {
        if (AiCommitSettings.PROVIDER_LOCAL_CLI.equals(getComboBoxText(providerTypeComboBox))) {
            return;
        }
        String baseUrl = AiCommitSettings.normalizeBaseUrl(baseUrlField.getText());
        String apiKey = new String(apiKeyField.getPassword());
        if (baseUrl.isBlank() || apiKey.isBlank()) {
            if (showResult) {
                Messages.showWarningDialog("请先填写 Base URL 和 API Key。", "AICommit-Moran");
            }
            return;
        }

        refreshModelsButton.setEnabled(false);
        ProgressManager.getInstance().run(new Task.Backgroundable(null, "Loading AICommit-Moran Models", true) {
            @Override
            public void run(ProgressIndicator indicator) {
                try {
                    indicator.setText("正在获取模型列表...");
                    List<String> models = new AiCommitClient(settings).listModels(baseUrl, apiKey);
                    ApplicationManager.getApplication().invokeLater(() -> {
                        refreshModelsButton.setEnabled(true);
                        updateModels(models);
                        if (showResult) {
                            Messages.showInfoMessage("已获取 " + models.size() + " 个模型。", "AICommit-Moran");
                        }
                    });
                } catch (Exception ex) {
                    ApplicationManager.getApplication().invokeLater(() -> {
                        refreshModelsButton.setEnabled(true);
                        if (showResult) {
                            Messages.showErrorDialog(take(ex.getMessage() == null ? "获取模型列表失败" : ex.getMessage(), 800), "AICommit-Moran");
                        }
                    });
                }
            }
        });
    }

    private void updateModels(List<String> models) {
        String current = getComboBoxText(modelComboBox);
        modelComboBox.removeAllItems();
        for (String model : models) {
            modelComboBox.addItem(model);
        }
        if (!current.isBlank()) {
            setComboBoxText(modelComboBox, current);
        } else if (!models.isEmpty()) {
            modelComboBox.setSelectedIndex(0);
        }
    }

    private String getComboBoxText(JComboBox<String> comboBox) {
        Object item = comboBox.isEditable() ? comboBox.getEditor().getItem() : comboBox.getSelectedItem();
        if (item == null) {
            item = comboBox.getSelectedItem();
        }
        return item == null ? "" : item.toString().trim();
    }

    private void setComboBoxText(JComboBox<String> comboBox, String value) {
        comboBox.setSelectedItem(value == null ? "" : value.trim());
    }

    private int parseMaxDiffChars() {
        return AiCommitSettings.normalizeMaxDiffChars(parseInt(maxDiffCharsField.getText(), AiCommitSettings.DEFAULT_MAX_DIFF_CHARS));
    }

    private double parseTemperature() {
        return AiCommitSettings.normalizeTemperature(parseDouble(temperatureField.getText(), AiCommitSettings.DEFAULT_TEMPERATURE));
    }

    private int parseCliTimeoutSeconds() {
        return AiCommitSettings.normalizeCliTimeoutSeconds(parseInt(cliTimeoutSecondsField.getText(), AiCommitSettings.DEFAULT_CLI_TIMEOUT_SECONDS));
    }

    private int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private double parseDouble(String value, double fallback) {
        try {
            return Double.parseDouble(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private String take(String value, int length) {
        if (value == null || value.length() <= length) {
            return value == null ? "" : value;
        }
        return value.substring(0, length);
    }
}
