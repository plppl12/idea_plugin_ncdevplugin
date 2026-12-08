package com.air.nc5dev.editor.bpf;

import com.air.nc5dev.editor.bpf.model.BpfDocument;
import com.air.nc5dev.editor.bpf.model.BpfNodeKind;
import com.air.nc5dev.editor.bpf.model.BpfRelationKind;
import org.dom4j.Element;

import java.awt.Point;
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
            "operationID", "source", "target", "realsource", "realtarget", "refId", "realBusiOpid");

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
        verifyDiagramTools();
        System.out.println("PASS BPF diagram tools store activities, notes, relationships, methods and implementations");
    }

    private static void verifyDiagramTools() {
        var document = new BpfDocument(BpfXmlSupport.parse("<component id=\"sample\"/>"), null);
        var point = new Point(20, 30);
        var activity = document.addDiagramNode(BpfNodeKind.ACTIVITY, "Review", point);
        var note = document.addDiagramNode(BpfNodeKind.NOTE, "Optional step", point);
        var business = document.addBusiOperation("check", "Check", point);
        var owner = document.addOpInterface("review", "Review", point);
        var method = document.addOperation(owner, "submit");
        document.addParameter(method, "bill");
        var implementation = document.addImplementation(owner, "example.ReviewService");
        var composition = document.connect(BpfRelationKind.COMPOSITION, activity, business);
        document.connect(BpfRelationKind.NOTE, note, activity);
        document.connect(BpfRelationKind.DEPENDENCY, business, owner);
        document.connect(BpfRelationKind.ASSOCIATION, owner, business);
        document.connect(BpfRelationKind.IMPLEMENTATION, business, owner);
        check(document.connections().size() == 5);
        var xml = BpfXmlSupport.parse(document.currentXml());
        var reopened = new BpfDocument(xml, null);
        check(reopened.diagramNodes().size() == 4);
        check(reopened.opInterfaces().get(0).operations().get(0).parameters().size() == 1);
        check(reopened.opInterfaces().get(0).implementations().get(0).attr("fullClassName").equals("example.ReviewService"));
        verifyCopy(document.currentXml());
        check(document.remove(composition, false));
        check(activity.element().element("refBusiOperationlist").elements().isEmpty());
        check(document.remove(implementation, false));
        check(owner.implementations().isEmpty());
        check(document.remove(note, true));
        check(document.connections().size() == 3);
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
