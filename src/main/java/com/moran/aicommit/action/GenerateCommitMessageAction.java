package com.moran.aicommit.action;

import com.intellij.notification.Notification;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vcs.CommitMessageI;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsDataKeys;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.vcs.commit.CommitWorkflowUi;
import com.moran.aicommit.ai.AiCommitClient;
import com.moran.aicommit.ai.LocalCliCommitClient;
import com.moran.aicommit.ai.PromptBuilder;
import com.moran.aicommit.git.DiffResult;
import com.moran.aicommit.git.GitDiffService;
import com.moran.aicommit.settings.AiCommitSettings;
import com.moran.aicommit.ui.CommitPreviewDialog;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class GenerateCommitMessageAction extends AnAction {
    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        if (project == null) {
            return;
        }

        AiCommitSettings settings = AiCommitSettings.getInstance();
        if (!settings.isConfigured()) {
            String message = AiCommitSettings.PROVIDER_LOCAL_CLI.equals(settings.getState().providerType)
                    ? "请先在 Settings -> Tools -> AICommit-Moran 中选择 CLI Preset。"
                    : "请先在 Settings -> Tools -> AICommit-Moran 中配置 Base URL、API Key 和 Model。";
            Messages.showWarningDialog(project, message, "AICommit-Moran");
            return;
        }

        CommitMessageTarget target = CommitMessageTarget.from(e);
        generate(project, settings, target);
    }

    private void generate(Project project, AiCommitSettings settings, CommitMessageTarget target) {
        ProgressManager.getInstance().run(new Task.Backgroundable(project, "Generating AICommit-Moran Message", true) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    indicator.setText("读取 Git diff...");
                    GitDiffService gitDiffService = new GitDiffService(project, settings.getState().sensitiveIgnorePatterns);
                    DiffResult diffResult = target.hasCommitWorkflow() && target.hasIncludedFiles()
                            ? gitDiffService.getDiffForChanges(target.getIncludedChanges(), target.getIncludedUnversionedFiles(), settings.getState().maxDiffChars)
                            : gitDiffService.getCurrentDiff(settings.getState().maxDiffChars);
                    String diff = diffResult.diff();
                    if (diff == null || diff.isBlank()) {
                        showInfo(project, "未检测到 Git 变更，请先修改文件后再生成 Commit Message。");
                        return;
                    }

                    indicator.setText("调用 AI 生成提交信息...");
                    String prompt = PromptBuilder.build(diff, settings.getState().language, settings.getState().commitStyle, settings.getState().customPromptTemplate);
                    String message = AiCommitSettings.PROVIDER_LOCAL_CLI.equals(settings.getState().providerType)
                            ? new LocalCliCommitClient(settings).generateCommitMessage(prompt, project.getBasePath())
                            : new AiCommitClient(settings).generateCommitMessage(prompt);
                    ApplicationManager.getApplication().invokeLater(() -> handleGeneratedMessage(project, message, settings, target, diffResult.skippedSensitivePaths()));
                } catch (Exception ex) {
                    showError(project, ex.getMessage() == null ? "生成 Commit Message 失败" : ex.getMessage());
                }
            }
        });
    }

    private void handleGeneratedMessage(Project project, String message, AiCommitSettings settings, CommitMessageTarget target, List<String> skippedSensitivePaths) {
        if (target.write(message)) {
            notifyInfo(project, "已写入 Commit Message", buildSkippedSensitiveNote(skippedSensitivePaths));
            return;
        }
        if (target.wasWriteCancelled()) {
            notifyInfo(project, "已取消写入 Commit Message", "");
            return;
        }
        new CommitPreviewDialog(project, message, () -> generate(project, settings, target)).show();
    }

    private void showInfo(Project project, String message) {
        ApplicationManager.getApplication().invokeLater(() -> Messages.showInfoMessage(project, message, "AICommit-Moran"));
    }

    private void showError(Project project, String message) {
        ApplicationManager.getApplication().invokeLater(() -> Messages.showErrorDialog(project, message, "AICommit-Moran"));
    }

    private void notifyInfo(Project project, String title, String content) {
        new Notification("AICommit-Moran", title, content == null ? "" : content, NotificationType.INFORMATION).notify(project);
    }

    private String buildSkippedSensitiveNote(List<String> skippedSensitivePaths) {
        if (skippedSensitivePaths == null || skippedSensitivePaths.isEmpty()) {
            return "";
        }
        return "已跳过疑似敏感文件：" + String.join(", ", skippedSensitivePaths);
    }

    private static final class CommitMessageTarget {
        private final CommitMessageI commitMessageControl;
        private final CommitWorkflowUi commitWorkflowUi;
        private boolean writeCancelled;

        private CommitMessageTarget(CommitMessageI commitMessageControl, CommitWorkflowUi commitWorkflowUi) {
            this.commitMessageControl = commitMessageControl;
            this.commitWorkflowUi = commitWorkflowUi;
        }

        static CommitMessageTarget from(AnActionEvent event) {
            return new CommitMessageTarget(
                    event.getData(VcsDataKeys.COMMIT_MESSAGE_CONTROL),
                    event.getData(VcsDataKeys.COMMIT_WORKFLOW_UI)
            );
        }

        boolean write(String message) {
            writeCancelled = false;
            if (message == null || message.isBlank()) {
                return false;
            }
            String currentMessage = getCurrentMessage();
            String finalMessage = message;
            if (!currentMessage.isBlank()) {
                int choice = Messages.showDialog(
                        "Commit Message 已有内容，要如何处理？",
                        "AICommit-Moran",
                        new String[]{"覆盖", "追加到下方", "取消"},
                        0,
                        Messages.getQuestionIcon()
                );
                if (choice == 1) {
                    finalMessage = currentMessage.stripTrailing() + "\n\n" + message;
                } else if (choice != 0) {
                    writeCancelled = true;
                    return false;
                }
            }
            if (commitWorkflowUi != null && commitWorkflowUi.getCommitMessageUi() != null) {
                commitWorkflowUi.getCommitMessageUi().setText(finalMessage);
                commitWorkflowUi.getCommitMessageUi().focus();
                return true;
            }
            if (commitMessageControl != null) {
                commitMessageControl.setCommitMessage(finalMessage);
                return true;
            }
            return false;
        }

        boolean wasWriteCancelled() {
            return writeCancelled;
        }

        String getCurrentMessage() {
            if (commitWorkflowUi != null && commitWorkflowUi.getCommitMessageUi() != null) {
                String text = commitWorkflowUi.getCommitMessageUi().getText();
                return text == null ? "" : text.trim();
            }
            return "";
        }

        boolean hasCommitWorkflow() {
            return commitWorkflowUi != null;
        }

        boolean hasIncludedFiles() {
            return !getIncludedChanges().isEmpty() || !getIncludedUnversionedFiles().isEmpty();
        }

        List<Change> getIncludedChanges() {
            if (commitWorkflowUi == null) {
                return List.of();
            }
            return commitWorkflowUi.getIncludedChanges();
        }

        List<FilePath> getIncludedUnversionedFiles() {
            if (commitWorkflowUi == null) {
                return List.of();
            }
            return commitWorkflowUi.getIncludedUnversionedFiles();
        }
    }
}
