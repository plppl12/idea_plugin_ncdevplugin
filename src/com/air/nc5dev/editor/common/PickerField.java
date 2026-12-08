package com.air.nc5dev.editor.common;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.util.ui.JBUI;

import javax.swing.JButton;
import javax.swing.JPanel;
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
    private String key;

    /** Creates a single-selection field with no selection callback. */
    public PickerField(Project project, String title, List<PickerItem> items, Mode mode) {
        this(project, title, items, mode, null);
    }

    /** Creates a field and notifies the callback after a successful selection. */
    public PickerField(Project project, String title, List<PickerItem> items, Mode mode,
                       Consumer<PickerItem> onSelected) {
        super(new BorderLayout(JBUI.scale(4), 0));
        this.project = project;
        this.title = title == null ? "选择" : title;
        this.items = SearchPickers.fromItems(items);
        this.mode = mode == null ? Mode.TABLE : mode;
        this.onSelected = onSelected;
        this.key = "";
        this.input = new TextFieldWithBrowseButton();
        this.clear = new JButton("清空");
        input.getTextField().setColumns(24);
        input.getTextField().setEditable(false);
        clear.setEnabled(false);
        add(input, BorderLayout.CENTER);
        add(clear, BorderLayout.EAST);
        input.addActionListener(event -> browse());
        clear.addActionListener(event -> {
            setValue("", "");
        });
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

    /** Returns the persisted value (PickerItem.key). */
    public String getKey() {
        return key;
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

    /** Sets the persisted key and its displayed label. */
    public void setValue(String value, String label) {
        this.key = value == null ? "" : value;
        String shown = label == null || label.trim().isEmpty() ? this.key : label;
        input.setText(shown);
        input.setToolTipText(shown);
        clear.setEnabled(!this.key.isEmpty());
    }

    /** Clears both persisted key and displayed label. */
    public void clear() {
        setValue("", "");
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        input.setEnabled(enabled);
        clear.setEnabled(enabled && !key.isEmpty());
    }

    /** Tiny holder to keep the browse callback side-effect free. */
    private static final class DialogWrapperSelection {
        private PickerItem item;
    }
}
