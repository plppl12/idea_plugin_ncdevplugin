package com.air.nc5dev.editor.bpf.model;

import org.dom4j.Element;

/** Diagram link with separate graphical and semantic endpoints in the XML. */
public final class BpfDependConnection implements BpfNode {
    private final Element element;

    /** Wraps a dependConnection element. */
    public BpfDependConnection(Element element) {
        this.element = element;
    }

    @Override
    public BpfNodeKind kind() {
        return BpfNodeKind.DEPENDCONNECTION;
    }

    @Override
    public Element element() {
        return element;
    }

    @Override
    public BpfRef ref() {
        return BpfNodeFactory.refOf(element);
    }

    public String source() {
        return attr("source");
    }

    public String target() {
        return attr("target");
    }

    public String points() {
        return attr("points");
    }
}
