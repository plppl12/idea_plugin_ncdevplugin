package com.air.nc5dev.editor.bpf.model;

import org.dom4j.Element;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Method definition and its parameters. */
public final class BpfOperation implements BpfNode {
    private final Element element;

    /** Wraps an operation element. */
    public BpfOperation(Element element) {
        this.element = element;
    }

    @Override
    public BpfNodeKind kind() {
        return BpfNodeKind.OPERATION;
    }

    @Override
    public Element element() {
        return element;
    }

    @Override
    public BpfRef ref() {
        return BpfNodeFactory.refOf(element);
    }

    /** Returns parameters sorted by their numeric sequence. */
    public List<BpfParameter> parameters() {
        List<BpfParameter> result = new ArrayList<>();
        Element list = element.element("paramlist");
        if (list != null) {
            for (Element child : list.elements("parameter")) {
                result.add(new BpfParameter(child));
            }
        }
        result.sort(Comparator.comparingInt(BpfParameter::sequence)
                .thenComparing(parameter -> parameter.attr("name")));
        return result;
    }

    /** Returns SINGLE/ARRAY/etc. without normalizing unknown source values. */
    public String dataTypeStyle() {
        return attr("dataTypeStyle");
    }

    /** Returns the owning interface id. */
    public String opItfID() {
        return attr("opItfID");
    }
}
