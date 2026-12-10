package com.air.nc5dev.editor.common;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.util.ui.JBUI;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.util.List;
import java.util.function.Consumer;

/** Text field with a folder-browse button that opens a generic searchable picker. */
public final class PickerField extends JPanel {
    /** Result-area shape, matching the table/tree picker dialogs. */
    public enum Mode { TABLE, TREE }

    private final Project project;
    private final String title;
    private final List<PickerItem> items;
    private final Mode mode;
    private final Consumer<PickerItem> onSelected;
    private final TextFieldWithBrowseButton input;
    private final JButton clear;
    /**
     * 编码模式：文本框允许手工输入，选中参照后框内显示并回写编码（key）而不是名称（label）。
     * 普通参照字段保持只读、显示名称、回写编码的原行为，互不影响。
     */
    private final boolean codeMode;
    private String key;
    /** 录入格式提示；回填/选择参照时不能被当前值覆盖。 */
    private String hint = "";

    /** Creates a single-selection field with no selection callback. */
    public PickerField(Project project, String title, List<PickerItem> items, Mode mode) {
        this(project, title, items, mode, null);
    }

    /** Creates a field and notifies the callback after a successful selection. */
    public PickerField(Project project, String title, List<PickerItem> items, Mode mode,
                       Consumer<PickerItem> onSelected) {
        this(project, title, items, mode, onSelected, false);
    }

    /** Creates an editable code field whose displayed and persisted value is the item key. */
    public PickerField(Project project, String title, List<PickerItem> items, Mode mode, boolean codeMode) {
        this(project, title, items, mode, null, codeMode);
    }

    /** Creates a field with an optional selection callback and an optional code mode. */
    public PickerField(Project project, String title, List<PickerItem> items, Mode mode,
                       Consumer<PickerItem> onSelected, boolean codeMode) {
        super(new BorderLayout(JBUI.scale(4), 0));
        this.project = project;
        this.title = title == null ? "选择" : title;
        this.items = SearchPickers.fromItems(items);
        this.mode = mode == null ? Mode.TABLE : mode;
        this.onSelected = onSelected;
        this.codeMode = codeMode;
        this.key = "";
        this.input = new TextFieldWithBrowseButton();
        this.clear = new JButton("清空");
        input.getTextField().setColumns(24);
        input.getTextField().setEditable(codeMode);
        clear.setEnabled(false);
        add(input, BorderLayout.CENTER);
        add(clear, BorderLayout.EAST);
        input.addActionListener(event -> browse());
        clear.addActionListener(event -> {
            setValue("", "");
        });
        if (codeMode) {
            // 手工输入编码时同步「清空」按钮可用状态。
            input.getTextField().getDocument().addDocumentListener(new DocumentListener() {
                @Override
                public void insertUpdate(DocumentEvent event) {
                    updateClear();
                }

                @Override
                public void removeUpdate(DocumentEvent event) {
                    updateClear();
                }

                @Override
                public void changedUpdate(DocumentEvent event) {
                    updateClear();
                }

                private void updateClear() {
                    clear.setEnabled(input.getTextField().isEnabled() && !currentText().isEmpty());
                }
            });
        }
    }

    private void browse() {
        DialogWrapperSelection selection = openPicker();
        PickerItem item = selection.item;
        if (item == null) {
            return;
        }
        setValue(item.key(), item.label());
        if (onSelected != null) {
            onSelected.accept(item);
        }
    }

    private DialogWrapperSelection openPicker() {
        DialogWrapperSelection result = new DialogWrapperSelection();
        if (mode == Mode.TREE) {
            SearchTreePickerDialog dialog = new SearchTreePickerDialog(project, title, items, false);
            if (dialog.showAndGet()) {
                List<PickerItem> picked = dialog.selection();
                result.item = picked.isEmpty() ? null : picked.get(0);
            }
        } else {
            SearchTablePickerDialog dialog = new SearchTablePickerDialog(project, title, items, false);
            if (dialog.showAndGet()) {
                List<PickerItem> picked = dialog.selection();
                result.item = picked.isEmpty() ? null : picked.get(0);
            }
        }
        return result;
    }

    /** Returns the persisted value: the editable text in code mode, otherwise PickerItem.key. */
    public String getKey() {
        return codeMode ? currentText() : key;
    }

    /** Backward-compatible text setter: resolves a known key to its label. */
    public void setText(String value) {
        String next = value == null ? "" : value;
        for (PickerItem item : items) {
            if (item.key().equals(next)) {
                setValue(item.key(), item.label());
                return;
            }
        }
        setValue(next, next);
    }

    /** Sets the persisted key and its displayed label (code mode displays and persists the key). */
    public void setValue(String value, String label) {
        this.key = value == null ? "" : value;
        String shown = codeMode || label == null || label.trim().isEmpty() ? this.key : label;
        input.setText(shown);
        input.setToolTipText(hint.isBlank() ? shown
                : hint + (shown.isEmpty() ? "" : "（当前：" + shown + "）"));
        clear.setEnabled(!this.key.isEmpty());
    }

    /** 悬浮提示固定显示录入格式，选中/回填参照后仍保留。 */
    public void setHint(String text) {
        this.hint = text == null ? "" : text;
        String shown = input.getText();
        setToolTipText(this.hint);
        input.setToolTipText(this.hint.isBlank() ? shown
                : this.hint + (shown == null || shown.isEmpty() ? "" : "（当前：" + shown + "）"));
    }

    /** Clears both persisted key and displayed label. */
    public void clear() {
        setValue("", "");
    }

    /** Registers a listener on the underlying text document (used for derived-field syncing). */
    public void addTextChangeListener(DocumentListener listener) {
        input.getTextField().getDocument().addDocumentListener(listener);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        input.setEnabled(enabled);
        clear.setEnabled(enabled && !(codeMode ? currentText().isEmpty() : key.isEmpty()));
    }

    private String currentText() {
        String text = input.getText();
        return text == null ? "" : text.trim();
    }

    /** Tiny holder to keep the browse callback side-effect free. */
    private static final class DialogWrapperSelection {
        private PickerItem item;
    }
}
