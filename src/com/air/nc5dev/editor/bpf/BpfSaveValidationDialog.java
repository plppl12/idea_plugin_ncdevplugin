package com.air.nc5dev.editor.bpf;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** Save validation prompt. Async confirmation is the preferred non-modal API. */
public final class BpfSaveValidationDialog {
    /** User decision for a validation prompt. */
    public enum Decision { VALID, FORCE, CANCEL }

    private BpfSaveValidationDialog() {
    }

    /** Modal confirmation for an explicit IDE save action. */
    public static Decision confirm(@NotNull Project project, @NotNull List<String> errors, String candidateXml) {
        List<String> safeErrors = errors == null ? Collections.emptyList() : errors;
        Decision[] result = {Decision.CANCEL};
        DialogWrapper dialog = createDialog(project, safeErrors, candidateXml, value -> result[0] = value);
        dialog.setModal(true);
        dialog.showAndGet();
        return result[0];
    }

    /** Shows the validation prompt without blocking the EDT and reports every decision by callback. */
    public static void confirmAsync(@NotNull Project project, @NotNull List<String> errors, String candidateXml,
                                    @NotNull Consumer<Decision> callback) {
        List<String> safeErrors = errors == null ? Collections.emptyList() : errors;
        DialogWrapper dialog = createDialog(project, safeErrors, candidateXml, callback);
        dialog.show();
    }

    private static DialogWrapper createDialog(Project project, List<String> errors, String candidateXml,
                                               Consumer<Decision> callback) {
        JPanel panel = new JPanel(new BorderLayout(0, JBUI.scale(8)));
        panel.setBorder(JBUI.Borders.empty(8));
        JTextArea messages = new JTextArea(errors.isEmpty()
                ? "校验通过，可以保存。" : String.join("\n", errors));
        messages.setEditable(false);
        messages.setLineWrap(true);
        messages.setRows(Math.max(2, Math.min(8, errors.size())));
        panel.add(new JScrollPane(messages), BorderLayout.NORTH);
        if (candidateXml != null) {
            JTextArea preview = new JTextArea(candidateXml);
            preview.setEditable(false);
            preview.setFont(UIManager.getFont("Monospaced.font"));
            panel.add(new JScrollPane(preview), BorderLayout.CENTER);
            panel.setPreferredSize(new Dimension(760, 520));
        }
        java.util.concurrent.atomic.AtomicBoolean answered = new java.util.concurrent.atomic.AtomicBoolean(false);
        Consumer<Decision> safeCallback = value -> {
            if (answered.compareAndSet(false, true)) {
                callback.accept(value);
            }
        };
        return new DialogWrapper(project) {
            {
                setModal(false);
                setTitle("BPF 保存校验");
                setOKButtonText("保存");
                setCancelButtonText("取消");
                init();
            }

            @Override
            protected JComponent createCenterPanel() {
                return panel;
            }

            @Override
            protected void doOKAction() {
                super.doOKAction();
                safeCallback.accept(Decision.VALID);
            }

            @Override
            public void doCancelAction() {
                super.doCancelAction();
                safeCallback.accept(Decision.CANCEL);
            }

            @Override
            protected Action[] createActions() {
                if (errors.isEmpty()) {
                    return new Action[]{getOKAction()};
                }
                return new Action[]{new DialogWrapperAction("仍然保存") {
                    @Override
                    protected void doAction(java.awt.event.ActionEvent event) {
                        close(DialogWrapper.CANCEL_EXIT_CODE);
                        safeCallback.accept(Decision.FORCE);
                    }
                }, getCancelAction()};
            }
        };
    }
}
