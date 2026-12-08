package com.air.nc5dev.editor.bpf.model;

import com.air.nc5dev.editor.bpf.util.BpfAttrs;
import org.dom4j.Element;

/** Lightweight role view over a dom4j element; the DOM remains the single source of truth. */
public interface BpfNode {
    /** Returns the semantic role. */
    BpfNodeKind kind();

    /** Returns the backing DOM element. */
    Element element();

    /** Returns a stable UI key for the current DOM lifecycle. */
    BpfRef ref();

    default String attr(String key) {
        return BpfAttrs.get(element(), key);
    }

    default String raw(String key) {
        return BpfAttrs.raw(element(), key);
    }

    default boolean setAttr(String key, String value) {
        return BpfAttrs.set(element(), key, value);
    }

    default String id() {
        return attr("id");
    }

    default String label() {
        String displayName = attr("displayName");
        return displayName.isEmpty() ? attr("name") : displayName;
    }
}
