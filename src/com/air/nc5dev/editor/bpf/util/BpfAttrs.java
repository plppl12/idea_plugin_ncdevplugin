package com.air.nc5dev.editor.bpf.util;

import org.dom4j.Attribute;
import org.dom4j.Element;

/** Case-insensitive attribute reads and original-name-preserving writes. */
public final class BpfAttrs {
    private BpfAttrs() {
    }

    /** Reads a trimmed attribute value, or the supplied default. */
    public static String get(Element element, String key) {
        return get(element, key, "");
    }

    /** Reads a trimmed attribute value. */
    public static String get(Element element, String key, String defaultValue) {
        String value = raw(element, key);
        return value == null ? defaultValue : value.trim();
    }

    /** Reads an attribute without trimming, preserving historical padding. */
    public static String raw(Element element, String key) {
        if (element == null || key == null) {
            return null;
        }
        for (Attribute attribute : element.attributes()) {
            if (attribute.getName().equalsIgnoreCase(key)) {
                return attribute.getValue();
            }
        }
        return null;
    }

    /** Finds the actual attribute spelling used in the source document. */
    public static String actualName(Element element, String key) {
        if (element == null || key == null) {
            return null;
        }
        for (Attribute attribute : element.attributes()) {
            if (attribute.getName().equalsIgnoreCase(key)) {
                return attribute.getName();
            }
        }
        return null;
    }

    /**
     * Writes a value using its existing spelling. A no-op returns false and never
     * normalizes an untouched historical value such as "ADD       ".
     */
    public static boolean set(Element element, String key, String value) {
        if (element == null || key == null || key.trim().isEmpty()) {
            return false;
        }
        String safeValue = value == null ? "" : value;
        String actualName = actualName(element, key);
        if (actualName != null) {
            String oldValue = element.attributeValue(actualName);
            if (oldValue == null || !oldValue.equals(safeValue)) {
                element.addAttribute(actualName, safeValue);
                return true;
            }
            return false;
        }
        element.addAttribute(key, safeValue);
        return true;
    }
}
