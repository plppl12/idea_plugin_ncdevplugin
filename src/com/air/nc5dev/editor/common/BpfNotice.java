package com.air.nc5dev.editor.common;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.UIUtil;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;

/** Small non-modal, read-only diagnostic dialog. */
public final class BpfNotice {
    private BpfNotice() {
    }

    /** Shows an error without blocking the editor event thread. */
    public static void error(@NotNull Project project, @NotNull String message) {
        show(project, "BPF 元数据", message, true);
    }

    /** Shows an informational message. */
    public static void info(@NotNull Project project, @NotNull String message) {
        show(project, "BPF 元数据", message, false);
    }

    private static void show(Project project, String title, String message, boolean error) {
        DialogWrapper dialog = new DialogWrapper(project) {
            {
                setModal(false);
                setTitle(title);
                setOKButtonText("关闭");
                init();
            }

            @Override
            protected JComponent createCenterPanel() {
                JPanel panel = new JPanel(new BorderLayout(0, JBUI.scale(8)));
                panel.setBorder(JBUI.Borders.empty(10));
                JLabel icon = new JLabel(error ? UIUtil.getErrorIcon() : UIUtil.getInformationIcon());
                panel.add(icon, BorderLayout.WEST);
                JTextArea area = new JTextArea(message);
                area.setEditable(false);
                area.setLineWrap(true);
                area.setWrapStyleWord(true);
                area.setRows(5);
                area.setColumns(50);
                area.setFont(UIManager.getFont("Label.font"));
                panel.add(new JScrollPane(area), BorderLayout.CENTER);
                return panel;
            }

            @Override
            protected Action[] createActions() {
                return new Action[]{getOKAction()};
            }
        };
        dialog.show();
    }
}
