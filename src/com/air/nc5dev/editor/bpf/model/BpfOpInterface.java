package com.air.nc5dev.editor.bpf.model;

import org.dom4j.Element;

import java.util.ArrayList;
import java.util.List;

/** Operation interface with methods and implementation definitions. */
public final class BpfOpInterface implements BpfNode {
    private final Element element;

    /** Wraps an opinterface element. */
    public BpfOpInterface(Element element) {
        this.element = element;
    }

    @Override
    public BpfNodeKind kind() {
        return BpfNodeKind.OPINTERFACE;
    }

    @Override
    public Element element() {
        return element;
    }

    @Override
    public BpfRef ref() {
        return BpfNodeFactory.refOf(element);
    }

    /** Returns methods in document order. */
    public List<BpfOperation> operations() {
        List<BpfOperation> result = new ArrayList<>();
        Element list = element.element("operationlist");
        if (list != null) {
            for (Element child : list.elements("operation")) {
                result.add(new BpfOperation(child));
            }
        }
        return result;
    }

    /** Returns the implementation class name. */
    public String implClsName() {
        return attr("implClsName");
    }

    public List<BpfNode> implementations() {
        return element.elements().stream()
                .filter(child -> "opImpllist".equalsIgnoreCase(child.getName()))
                .flatMap(list -> list.elements().stream())
                .filter(child -> "opItfImpl".equalsIgnoreCase(child.getName()))
                .map(BpfNodeFactory::wrap)
                .collect(java.util.stream.Collectors.toList());
    }

    /** Returns the transaction propagation value. */
    public String transprop() {
        return attr("transprop");
    }
}
