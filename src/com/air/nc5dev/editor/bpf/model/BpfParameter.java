package com.air.nc5dev.editor.bpf.model;

import org.dom4j.Element;

/** Method parameter. Parameters intentionally have no id attribute. */
public final class BpfParameter implements BpfNode {
    private final Element element;

    /** Wraps a parameter element. */
    public BpfParameter(Element element) {
        this.element = element;
    }

    @Override
    public BpfNodeKind kind() {
        return BpfNodeKind.PARAMETER;
    }

    @Override
    public Element element() {
        return element;
    }

    @Override
    public BpfRef ref() {
        return BpfNodeFactory.refOf(element);
    }

    /** Returns the parameter name. */
    public String name() {
        return attr("name");
    }

    /** Returns the display name. */
    public String displayName() {
        return attr("displayName");
    }

    /** Returns the zero-based sequence, defaulting to zero for malformed values. */
    public int sequence() {
        try {
            return Integer.parseInt(attr("sequence"));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    /** Returns the owning operation id. */
    public String operationID() {
        return attr("operationID");
    }
}
