package com.air.nc5dev.editor.bpf.util;

import org.dom4j.Element;

import java.awt.Rectangle;

/** Geometry attribute access with legal, non-negative defaults and clamping. */
public final class BpfGeometry {
    private BpfGeometry() {
    }

    /** Reads x/y/width/height; missing dimensions use the defaults. */
    public static Rectangle of(Element element) {
        return new Rectangle(integer(element, "x", 0, 0, 1_000_000),
                integer(element, "y", 0, 0, 1_000_000),
                integer(element, "width", 80, 1, 1_000_000),
                integer(element, "height", 100, 1, 1_000_000));
    }

    /** Writes a clamped rectangle, retaining existing attribute spellings. */
    public static boolean write(Element element, Rectangle rectangle) {
        if (element == null || rectangle == null) {
            return false;
        }
        Rectangle safe = new Rectangle(rectangle);
        safe.x = clamp(safe.x, 0, 1_000_000);
        safe.y = clamp(safe.y, 0, 1_000_000);
        safe.width = clamp(safe.width, 1, 1_000_000);
        safe.height = clamp(safe.height, 1, 1_000_000);
        boolean changed = BpfAttrs.set(element, "x", Integer.toString(safe.x));
        changed |= BpfAttrs.set(element, "y", Integer.toString(safe.y));
        changed |= BpfAttrs.set(element, "width", Integer.toString(safe.width));
        changed |= BpfAttrs.set(element, "height", Integer.toString(safe.height));
        return changed;
    }

    private static int integer(Element element, String key, int fallback, int min, int max) {
        String value = BpfAttrs.get(element, key, Integer.toString(fallback));
        try {
            return clamp(Long.parseLong(value.trim()), min, max);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static int clamp(long value, int min, int max) {
        return (int) Math.max(min, Math.min(max, value));
    }
}
