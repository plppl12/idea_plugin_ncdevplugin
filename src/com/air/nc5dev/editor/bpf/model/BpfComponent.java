package com.air.nc5dev.editor.bpf.model;

import org.dom4j.Element;

/** Root component metadata. */
public final class BpfComponent implements BpfNode {
    private final Element element;

    /** Wraps the component root. */
    public BpfComponent(Element element) {
        this.element = element;
    }

    @Override
    public BpfNodeKind kind() {
        return BpfNodeKind.COMPONENT;
    }

    @Override
    public Element element() {
        return element;
    }

    @Override
    public BpfRef ref() {
        return BpfNodeFactory.refOf(element);
    }

    /** Returns the persisted model version, defaulting to zero when absent. */
    public long version() {
        try {
            return Long.parseLong(attr("version"));
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    /** Returns the component name. */
    public String name() {
        return attr("name");
    }

    /** Changes the component name using the source attribute spelling. */
    public boolean setName(String name) {
        return setAttr("name", name);
    }
}
