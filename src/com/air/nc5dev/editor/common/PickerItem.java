package com.air.nc5dev.editor.common;

/** Immutable generic option used by the shared searchable reference pickers. */
public final class PickerItem {
    private final String key;
    private final String label;
    private final String detail;
    private final String parentKey;

    /** Creates a flat option. */
    public PickerItem(String key, String label, String detail) {
        this(key, label, detail, null);
    }

    /** Creates an option; parentKey is only used by the tree picker. */
    public PickerItem(String key, String label, String detail, String parentKey) {
        this.key = key == null ? "" : key;
        this.label = label == null ? "" : label;
        this.detail = detail == null ? "" : detail;
        this.parentKey = parentKey == null || parentKey.trim().isEmpty() ? null : parentKey;
    }

    /** Stable value written back to the caller's field. */
    public String key() {
        return key;
    }

    /** Human-readable name displayed in the table/tree. */
    public String label() {
        return label;
    }

    /** Location or extra detail shown in the third table column. */
    public String detail() {
        return detail;
    }

    /** Parent key for hierarchical pickers, or null for root nodes. */
    public String parentKey() {
        return parentKey;
    }

    @Override
    public String toString() {
        if (label.isEmpty()) {
            return key;
        }
        if (key.isEmpty() || key.equals(label)) {
            return label;
        }
        return key + "  " + label;
    }
}
