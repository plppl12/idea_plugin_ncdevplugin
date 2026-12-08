package com.air.nc5dev.editor.bpf.util;

import com.air.nc5dev.editor.bpf.model.BpfDocument;
import org.dom4j.Element;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Generates lowercase hyphenated UUIDs unique across ids and reference attributes. */
public final class BpfIds {
    private static final Set<String> REFERENCE_ATTRIBUTES = Set.of("componentid", "opitfid", "ownerelementid",
            "operationid", "source", "target", "realsource", "realtarget", "refid", "realbusiopid");

    private BpfIds() {
    }

    /** Returns a UUID not currently used by any id or reference attribute. */
    public static String fresh(BpfDocument document) {
        Set<String> used = collect(document.root());
        String candidate;
        do {
            candidate = UUID.randomUUID().toString();
        } while (used.contains(candidate.toLowerCase(Locale.ROOT)));
        return candidate;
    }

    /** Returns true when the document already contains the supplied id anywhere. */
    public static boolean contains(BpfDocument document, String id) {
        return id != null && collect(document.root()).contains(id.toLowerCase(Locale.ROOT));
    }

    /** Renews local identities in a copied component and retargets only references to those identities. */
    public static void renewForCopy(Element root) {
        Set<String> used = collect(root);
        Map<String, String> replacements = new HashMap<>();
        assignCopyIds(root, used, replacements);
        rewriteCopyRefs(root, replacements);
    }

    private static void assignCopyIds(Element element, Set<String> used, Map<String, String> replacements) {
        String tag = element.getName();
        if (!"refoperation".equalsIgnoreCase(tag) && !"parameter".equalsIgnoreCase(tag)) {
            String id = BpfAttrs.get(element, "id").trim().toLowerCase(Locale.ROOT);
            if (!id.isEmpty()) {
                replacements.computeIfAbsent(id, ignored -> nextUnused(used));
            } else if (element.getParent() == null) {
                BpfAttrs.set(element, "id", nextUnused(used));
            }
        }
        for (Element child : element.elements()) {
            assignCopyIds(child, used, replacements);
        }
    }

    private static String nextUnused(Set<String> used) {
        String id;
        do {
            id = UUID.randomUUID().toString();
        } while (!used.add(id));
        return id;
    }

    private static void rewriteCopyRefs(Element element, Map<String, String> replacements) {
        for (org.dom4j.Attribute attribute : element.attributes()) {
            String name = attribute.getName().toLowerCase(Locale.ROOT);
            if (REFERENCE_ATTRIBUTES.contains(name)
                    || ("id".equals(name) && !"parameter".equalsIgnoreCase(element.getName()))) {
                String replacement = replacements.get(attribute.getValue().trim().toLowerCase(Locale.ROOT));
                if (replacement != null) {
                    attribute.setValue(replacement);
                }
            }
        }
        for (Element child : element.elements()) {
            rewriteCopyRefs(child, replacements);
        }
    }

    private static Set<String> collect(Element root) {
        Set<String> used = new HashSet<>();
        collectInto(root, used);
        return used;
    }

    private static void collectInto(Element element, Set<String> used) {
        for (org.dom4j.Attribute attribute : element.attributes()) {
            String name = attribute.getName().toLowerCase(Locale.ROOT);
            if (name.equals("id") || REFERENCE_ATTRIBUTES.contains(name)) {
                String value = attribute.getValue().trim().toLowerCase(Locale.ROOT);
                if (!value.isEmpty()) {
                    used.add(value);
                }
            }
        }
        for (Element child : element.elements()) {
            collectInto(child, used);
        }
    }
}
