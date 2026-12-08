package com.air.nc5dev.editor.bpf.model;

public enum BpfRelationKind {
    DEPENDENCY("依赖", "dependConnection", "depend connection"),
    COMPOSITION("组合", "convergeconnection", "converge connection"),
    ASSOCIATION("关联", "relation", "relation"),
    IMPLEMENTATION("实现", "busiitfconnection", "busiItf connection"),
    NOTE("注释连接", "noteConnection", "note connection");

    public final String label;
    final String tag;
    final String xmlName;

    BpfRelationKind(String label, String tag, String xmlName) {
        this.label = label;
        this.tag = tag;
        this.xmlName = xmlName;
    }

    public static BpfRelationKind of(String tag) {
        for (BpfRelationKind kind : values()) {
            if (kind.tag.equalsIgnoreCase(tag)) {
                return kind;
            }
        }
        return null;
    }
}
