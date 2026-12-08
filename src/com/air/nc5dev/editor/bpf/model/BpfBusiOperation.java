package com.air.nc5dev.editor.bpf.model;

import org.dom4j.Element;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Business operation and its reference list. */
public final class BpfBusiOperation implements BpfNode {
    private final Element element;

    /** Wraps a busioperation element. */
    public BpfBusiOperation(Element element) {
        this.element = element;
    }

    @Override
    public BpfNodeKind kind() {
        return BpfNodeKind.BUSIOPERATION;
    }

    @Override
    public Element element() {
        return element;
    }

    @Override
    public BpfRef ref() {
        return BpfNodeFactory.refOf(element);
    }

    /** Returns references in document order. */
    public List<BpfRefOperation> refs() {
        Element list = element.element("refoperationlist");
        if (list == null) {
            return Collections.emptyList();
        }
        List<BpfRefOperation> result = new ArrayList<>();
        for (Element child : list.elements("refoperation")) {
            result.add(new BpfRefOperation(child));
        }
        return result;
    }

    /** Returns the trimmed historical log type. */
    public String logtype() {
        return attr("logtype");
    }

    /** Returns whether business logging is enabled; unknown values default to false. */
    public boolean needlog() {
        return Boolean.parseBoolean(attr("needlog"));
    }
}
