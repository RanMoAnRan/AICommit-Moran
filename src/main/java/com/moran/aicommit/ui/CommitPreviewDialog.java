package com.moran.aicommit.ui;

import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;

public class CommitPreviewDialog extends DialogWrapper {
    private final JTextArea textArea;
    private final Runnable regenerateAction;

    public CommitPreviewDialog(Project project, String message, Runnable regenerateAction) {
        super(project);
        this.regenerateAction = regenerateAction;
        this.textArea = new JTextArea(message, 12, 72);
        this.textArea.setLineWrap(true);
        this.textArea.setWrapStyleWord(true);
        setTitle("AICommit-Moran Message");
        init();
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(new JScrollPane(textArea), BorderLayout.CENTER);
        return panel;
    }

    @Override
    protected Action[] createActions() {
        return new Action[]{new DialogWrapperAction("复制") {
            @Override
            protected void doAction(java.awt.event.ActionEvent e) {
                CopyPasteManager.getInstance().setContents(new StringSelection(textArea.getText()));
                close(OK_EXIT_CODE);
            }
        }, new DialogWrapperAction("重新生成") {
            @Override
            protected void doAction(java.awt.event.ActionEvent e) {
                close(CANCEL_EXIT_CODE);
                if (regenerateAction != null) {
                    regenerateAction.run();
                }
            }
        }, getOKAction(), getCancelAction()};
    }
}
