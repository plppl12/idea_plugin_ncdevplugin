package com.air.nc5dev.editor.bpf;

import org.dom4j.Element;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Exercises document duplication without writing any source metadata. */
public final class BpfCopyTest {
    private static final Set<String> LINKS = Set.of("componentID", "opItfID", "ownerElementID",
            "operationID", "source", "target", "realsource", "realtarget", "refId");

    public static void main(String[] args) throws Exception {
        verifyCopy("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\r\n"
                + "<component id=\"component\" name=\"order\" version=\"17\" displayName=\"采购订单\">\r\n"
                + "<!-- custom metadata --><celllist><Reference id=\"local-ref\" refId=\"external-meta\"/>"
                + "<busioperation id=\"business\" componentID=\"component\"><refoperationlist>"
                + "<refoperation id=\"method\" opItfID=\"interface\" ownerElementID=\"business\"/>"
                + "</refoperationlist></busioperation>"
                + "<opinterface id=\"interface\" componentID=\"component\"><operationlist>"
                + "<operation id=\"method\" opItfID=\"interface\"><paramlist>"
                + "<parameter operationID=\"method\" dataType=\"external-meta\"/>"
                + "</paramlist></operation></operationlist></opinterface></celllist>"
                + "<connectlist><dependConnection id=\"connection\" source=\"business\" target=\"local-ref\"/>"
                + "</connectlist></component>\r\n");
        for (String path : args) {
            verifyCopy(new BpfXmlSupport.Image(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8).text);
        }
        System.out.println("PASS BPF copy renews local IDs and preserves topology, external links and source");
    }

    private static void verifyCopy(String original) {
        String copied = BpfFileActions.copyXml(original, "arrival_copy");
        Element source = BpfXmlSupport.parse(original).getRootElement();
        Element target = BpfXmlSupport.parse(copied).getRootElement();
        check("arrival_copy".equals(target.attributeValue("name")));
        check("0".equals(target.attributeValue("version")));
        check(java.util.Objects.equals(source.attributeValue("displayName"), target.attributeValue("displayName")));
        Map<String, String> ids = new HashMap<>();
        compare(source, target, ids, false);
        check(ids.values().stream().noneMatch(ids::containsKey));
        compare(source, target, ids, true);
        if (original.contains("<!-- custom metadata -->")) {
            check(copied.contains("<!-- custom metadata -->"));
        }
    }

    private static void compare(Element source, Element target, Map<String, String> ids, boolean links) {
        check(source.getName().equals(target.getName()));
        String id = source.attributeValue("id");
        String targetId = target.attributeValue("id");
        boolean reference = "refoperation".equals(source.getName());
        if (links) {
            if (reference && id != null) {
                check(ids.getOrDefault(id, id).equals(targetId));
            }
            for (var attribute : source.attributes()) {
                if (LINKS.contains(attribute.getName()) || "dataType".equals(attribute.getName())) {
                    String value = attribute.getValue();
                    String expected = LINKS.contains(attribute.getName()) ? ids.getOrDefault(value, value) : value;
                    check(expected.equals(target.attributeValue(attribute.getName())));
                }
            }
        } else if (id != null && !reference && !"parameter".equals(source.getName())) {
            check(targetId != null && !id.equals(targetId));
            ids.put(id, targetId);
        }
        List<Element> children = source.elements();
        List<Element> copies = target.elements();
        check(children.size() == copies.size());
        for (int index = 0; index < children.size(); index++) {
            compare(children.get(index), copies.get(index), ids, links);
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("BPF copy changed its component structure or references");
        }
    }
}
