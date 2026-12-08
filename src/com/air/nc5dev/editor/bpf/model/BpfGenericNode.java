package com.air.nc5dev.editor.bpf.model;

import org.dom4j.Element;

/** Wrapper for auxiliary model nodes and preserved extensions. */
public final class BpfGenericNode implements BpfNode {
    private final Element element;

    /** Wraps an element without changing or normalizing its content. */
    public BpfGenericNode(Element element) {
        this.element = element;
    }

    @Override
    public BpfNodeKind kind() {
        switch (tagName().toLowerCase(java.util.Locale.ROOT)) {
            case "busiactivity":
                return BpfNodeKind.ACTIVITY;
            case "notecell":
                return BpfNodeKind.NOTE;
            case "opitfimpl":
                return BpfNodeKind.IMPLEMENTATION;
            default:
                return BpfNodeKind.UNKNOWN;
        }
    }

    @Override
    public Element element() {
        return element;
    }

    @Override
    public BpfRef ref() {
        return BpfNodeFactory.refOf(element);
    }

    /** Returns the original tag spelling. */
    public String tagName() {
        return element.getName();
    }
}
