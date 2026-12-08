package com.air.nc5dev.editor.bpf.util;

import java.util.Arrays;
import java.util.List;

/** Case-insensitive enum recognition. Unknown values are never rewritten. */
public final class BpfEnums {
    private static final List<String> DATA_TYPE_STYLES = Arrays.asList("SINGLE", "ARRAY", "VO", "AGGVO");
    private static final List<String> VISIBILITIES = Arrays.asList("PUBLIC", "PRIVATE", "PROTECTED");
    private static final List<String> TRANS_PROPS = Arrays.asList("CMT", "NOT_SUPPORT", "NOT_REMOTE");
    private static final List<String> TRANS_KINDS = Arrays.asList("NEVER", "SUPPORTS", "REQUIRED", "REQUIRES_NEW", "MANDATORY");
    private static final List<String> LOG_TYPES = Arrays.asList("ADD", "MODIFY", "DELETE", "IGNORE", "APPROVE", "UNAPPROVE");

    private BpfEnums() {
    }

    /** Returns the canonical spelling, or null for an unknown historical value. */
    public static String normalize(String group, String value) {
        if (value == null || group == null) {
            return null;
        }
        String trimmed = value.trim();
        List<String> values;
        switch (group.toLowerCase()) {
            case "datatypestyle":
                values = DATA_TYPE_STYLES;
                break;
            case "visibility":
                values = VISIBILITIES;
                break;
            case "transprop":
                values = TRANS_PROPS;
                break;
            case "transkind":
                values = TRANS_KINDS;
                break;
            case "logtype":
                values = LOG_TYPES;
                break;
            default:
                return null;
        }
        for (String candidate : values) {
            if (candidate.equalsIgnoreCase(trimmed)) {
                return candidate;
            }
        }
        return null;
    }

    /** Tests whether a value belongs to a known enum group. */
    public static boolean isKnown(String group, String value) {
        return normalize(group, value) != null;
    }
}
