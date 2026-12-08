package com.air.nc5dev.editor.bpf.model;

import org.dom4j.Element;

/** Reference from a business operation to a method. Its id is the target operation id. */
public final class BpfRefOperation implements BpfNode {
    private final Element element;

    /** Wraps a refoperation element. */
    public BpfRefOperation(Element element) {
        this.element = element;
    }

    @Override
    public BpfNodeKind kind() {
        return BpfNodeKind.REFOPERATION;
    }

    @Override
    public Element element() {
        return element;
    }

    @Override
    public BpfRef ref() {
        return BpfNodeFactory.refOf(element);
    }

    /** Returns the referenced operation id, not an independent reference UUID. */
    public String id() {
        return attr("id");
    }

    /** Returns the referenced interface id. */
    public String opItfID() {
        return attr("opItfID");
    }

    /** Returns the owning business-operation id. */
    public String ownerElementID() {
        return attr("ownerElementID");
    }
}
