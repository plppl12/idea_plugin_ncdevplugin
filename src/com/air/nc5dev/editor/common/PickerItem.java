package com.air.nc5dev.editor.common;

/** Immutable generic option used by the shared searchable reference pickers. */
public final class PickerItem {
    private final String key;
    private final String label;
    private final String detail;
    private final String parentKey;
    /**
     * 实际写回调用方的值，可与 key 不同。用于"树键唯一、写回另一个字段"的场景，
     * 例如上级菜单：树按 pk_menuitem 唯一，写回却必须是 pk_menu。
     * 为空时回退到 key，保持所有既有调用方行为不变。
     */
    private final String writeBack;

    /** Creates a flat option. */
    public PickerItem(String key, String label, String detail) {
        this(key, label, detail, null);
    }

    /** Creates an option; parentKey is only used by the tree picker. */
    public PickerItem(String key, String label, String detail, String parentKey) {
        this(key, label, detail, parentKey, "");
    }

    /** Creates an option with a distinct write-back value. */
    public PickerItem(String key, String label, String detail, String parentKey, String writeBack) {
        this.key = key == null ? "" : key;
        this.label = label == null ? "" : label;
        this.detail = detail == null ? "" : detail;
        this.parentKey = parentKey == null || parentKey.trim().isEmpty() ? null : parentKey;
        this.writeBack = writeBack == null ? "" : writeBack;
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

    /** Value actually written back; falls back to key when not set. */
    public String writeBack() {
        return writeBack == null || writeBack.isEmpty() ? key : writeBack;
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
