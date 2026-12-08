package com.air.nc5dev.editor.bpf.model;

import org.dom4j.Element;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/** Creates role wrappers while preserving every unknown element. */
public final class BpfNodeFactory {
    private static final String TOKEN_KEY = BpfNodeFactory.class.getName() + ".rowToken";
    private static final AtomicLong TOKENS = new AtomicLong(1L);

    private BpfNodeFactory() {
    }

    /** Wraps by case-insensitive tag name. */
    public static BpfNode wrap(Element element) {
        if (element == null) {
            return null;
        }
        String tag = element.getName().toLowerCase(Locale.ROOT);
        switch (tag) {
            case "component":
                return new BpfComponent(element);
            case "busioperation":
                return new BpfBusiOperation(element);
            case "opinterface":
                return new BpfOpInterface(element);
            case "operation":
                return new BpfOperation(element);
            case "parameter":
                return new BpfParameter(element);
            case "refoperation":
                return new BpfRefOperation(element);
            default:
                return BpfRelationKind.of(tag) == null ? new BpfGenericNode(element) : new BpfDependConnection(element);
        }
    }

    /** Allocates a token on the Element itself so wrappers always share the same row key. */
    public static long rowToken(Element element) {
        Object existing = element.getData();
        if (existing instanceof Long) {
            return (Long) existing;
        }
        element.setData(TOKEN_KEY);
        long token = TOKENS.getAndIncrement();
        element.setData(token);
        return token;
    }

    /** Builds the stable key used by tables and selection. */
    public static BpfRef refOf(Element element) {
        String id = idOf(element);
        if (!id.isEmpty()) {
            return new BpfRef(BpfNodeFactory.wrap(element).kind(), id, ownerOf(element));
        }
        return new BpfRef(BpfNodeFactory.wrap(element).kind(), "row@" + rowToken(element), ownerOf(element));
    }

    /** Clears a token when an element leaves the draft. */
    public static void release(Element element) {
        element.setData(TOKEN_KEY);
    }

    private static String idOf(Element element) {
        return com.air.nc5dev.editor.bpf.util.BpfAttrs.get(element, "id");
    }

    private static String ownerOf(Element element) {
        Element parent = element.getParent();
        String owner = com.air.nc5dev.editor.bpf.util.BpfAttrs.get(element, "operationID");
        if (!owner.isEmpty()) {
            return owner;
        }
        owner = com.air.nc5dev.editor.bpf.util.BpfAttrs.get(element, "ownerElementID");
        if (!owner.isEmpty()) {
            return owner;
        }
        owner = com.air.nc5dev.editor.bpf.util.BpfAttrs.get(element, "opItfID");
        if (!owner.isEmpty()) {
            return owner;
        }
        while (parent != null) {
            String parentId = com.air.nc5dev.editor.bpf.util.BpfAttrs.get(parent, "id");
            if (!parentId.isEmpty()) {
                return parentId;
            }
            parent = parent.getParent();
        }
        return "";
    }
}
