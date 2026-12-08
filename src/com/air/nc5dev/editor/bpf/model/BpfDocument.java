package com.air.nc5dev.editor.bpf.model;

import com.air.nc5dev.editor.bpf.BpfContracts;
import com.air.nc5dev.editor.bpf.util.BpfAttrs;
import com.air.nc5dev.editor.bpf.util.BpfGeometry;
import com.air.nc5dev.editor.bpf.util.BpfIds;
import org.dom4j.Document;
import org.dom4j.Element;

import java.awt.Point;
import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Mutable dom4j draft with stable view keys, CRUD, snapshots and candidate-only versioning. */
public final class BpfDocument {
    private final Document xml;
    private final Element root;
    private final BpfContracts.SourceImage image;
    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private final IdentityHashMap<Element, Long> rowTokens = new IdentityHashMap<>();
    private final Set<BpfRef> dirty = new LinkedHashSet<>();
    private boolean modified;

    /** Creates a draft from the parsed document and its original source profile. */
    public BpfDocument(Document xml, BpfContracts.SourceImage image) {
        if (xml == null || xml.getRootElement() == null) {
            throw new IllegalArgumentException("BPF 文档缺少 component 根节点");
        }
        this.xml = xml;
        this.root = xml.getRootElement();
        this.image = image;
        indexTokens(root);
    }

    public Document xml() {
        return xml;
    }

    public Element root() {
        return root;
    }

    public BpfContracts.SourceImage image() {
        return image;
    }

    public Set<BpfRef> dirty() {
        return Collections.unmodifiableSet(dirty);
    }

    public boolean isModified() {
        return modified;
    }

    /** Returns all business operations in celllist document order. */
    public List<BpfBusiOperation> busiOperations() {
        List<BpfBusiOperation> result = new ArrayList<>();
        for (Element element : root.elements()) {
            if (element.getName().equalsIgnoreCase("celllist")) {
                for (Element child : element.elements()) {
                    if (child.getName().equalsIgnoreCase("busioperation")) {
                        result.add(new BpfBusiOperation(child));
                    }
                }
            }
        }
        return result;
    }

    /** Returns all interfaces in celllist document order. */
    public List<BpfOpInterface> opInterfaces() {
        List<BpfOpInterface> result = new ArrayList<>();
        for (Element element : root.elements()) {
            if (element.getName().equalsIgnoreCase("celllist")) {
                for (Element child : element.elements()) {
                    if (child.getName().equalsIgnoreCase("opinterface")) {
                        result.add(new BpfOpInterface(child));
                    }
                }
            }
        }
        return result;
    }

    public List<BpfOperation> operations(BpfOpInterface opInterface) {
        return opInterface == null ? Collections.emptyList() : opInterface.operations();
    }

    public List<BpfParameter> parameters(BpfOperation operation) {
        return operation == null ? Collections.emptyList() : operation.parameters();
    }

    public List<BpfRefOperation> refOperations(BpfBusiOperation operation) {
        return operation == null ? Collections.emptyList() : operation.refs();
    }

    public List<BpfDependConnection> connections() {
        List<BpfDependConnection> result = new ArrayList<>();
        Element connect = root.element("connectlist");
        if (connect != null) {
            for (Element child : connect.elements()) {
                if (BpfRelationKind.of(child.getName()) != null) {
                    result.add(new BpfDependConnection(child));
                }
            }
        }
        return result;
    }

    public BpfComponent component() {
        return new BpfComponent(root);
    }

    public List<BpfNode> diagramNodes() {
        List<BpfNode> nodes = new ArrayList<>();
        for (Element section : root.elements()) {
            if (!"celllist".equalsIgnoreCase(section.getName())) {
                continue;
            }
            for (Element item : section.elements()) {
                BpfNode node = BpfNodeFactory.wrap(item);
                if (isDiagramNode(node) || "Reference".equalsIgnoreCase(item.getName())) {
                    nodes.add(node);
                }
            }
        }
        return nodes;
    }

    private static boolean isDiagramNode(BpfNode node) {
        return Set.of(BpfNodeKind.ACTIVITY, BpfNodeKind.BUSIOPERATION, BpfNodeKind.OPINTERFACE, BpfNodeKind.NOTE)
                .contains(node.kind());
    }

    public BpfNode addDiagramNode(BpfNodeKind kind, String text, Point position) {
        if (kind == BpfNodeKind.BUSIOPERATION) {
            return addBusiOperation(text, text, position);
        }
        if (kind == BpfNodeKind.OPINTERFACE) {
            return addOpInterface(text, text, position);
        }
        if (kind != BpfNodeKind.ACTIVITY && kind != BpfNodeKind.NOTE) {
            throw new IllegalArgumentException("此对象不能直接放到画板上");
        }
        boolean note = kind == BpfNodeKind.NOTE;
        Element element = ensureSection("celllist").addElement(note ? "notecell" : "busiActivity");
        BpfGeometry.write(element, new java.awt.Rectangle(position.x, position.y, note ? 156 : 100, note ? 70 : 100));
        addIdentity(element, note ? "note" : text, text);
        if (note) {
            element.addElement("remark").setText(text);
        } else {
            element.addAttribute("visibility", "public");
            element.addElement("refBusiOperationlist");
        }
        markChanged(element, true);
        return BpfNodeFactory.wrap(element);
    }

    public BpfNode addImplementation(BpfOpInterface owner, String className) {
        Element element = ensureChild(owner.element(), "opImpllist").addElement("opItfImpl");
        String name = className.substring(className.lastIndexOf('.') + 1);
        element.addAttribute("id", BpfIds.fresh(this));
        element.addAttribute("name", name);
        element.addAttribute("displayName", name);
        element.addAttribute("fullClassName", className);
        element.addAttribute("ownerElementID", owner.id());
        element.addAttribute("versionType", "0");
        markChanged(element, true);
        return BpfNodeFactory.wrap(element);
    }

    public BpfDependConnection connect(BpfRelationKind kind, BpfNode source, BpfNode target) {
        if (source.element() == target.element() || source.id().isBlank() || target.id().isBlank()) {
            throw new IllegalArgumentException("请选择不同的起点和终点");
        }
        boolean sourceNote = source.kind() == BpfNodeKind.NOTE;
        boolean targetNote = target.kind() == BpfNodeKind.NOTE;
        if (kind == BpfRelationKind.NOTE ? sourceNote == targetNote : sourceNote || targetNote) {
            throw new IllegalArgumentException("注释连接需要在注释与其他节点之间创建");
        }
        if (kind == BpfRelationKind.COMPOSITION
                && (source.kind() != BpfNodeKind.ACTIVITY || target.kind() != BpfNodeKind.BUSIOPERATION)) {
            throw new IllegalArgumentException("组合关系从业务活动指向业务操作");
        }
        if (connections().stream().anyMatch(link -> kind == BpfRelationKind.of(link.element().getName())
                && source.id().equals(link.source()) && target.id().equals(link.target()))) {
            throw new IllegalArgumentException("这两个节点已有此类型的连线");
        }
        Element element = ensureSection("connectlist").addElement(kind.tag);
        addIdentity(element, kind.xmlName, "");
        element.addAttribute("source", source.id());
        element.addAttribute("target", target.id());
        element.addAttribute("realsource", BpfAttrs.get(source.element(), "refId", source.id()));
        element.addAttribute("realtarget", BpfAttrs.get(target.element(), "refId", target.id()));
        if (kind == BpfRelationKind.IMPLEMENTATION) {
            element.addAttribute("bizItfImpClassName", "");
        }
        if (kind == BpfRelationKind.COMPOSITION) {
            Element list = ensureChild(source.element(), "refBusiOperationlist");
            boolean alreadyLinked = list.elements().stream()
                    .anyMatch(ref -> target.id().equals(BpfAttrs.get(ref, "realBusiOpid")));
            if (!alreadyLinked) {
                Element ref = list.addElement("refbusioperation");
                ref.addAttribute("id", BpfIds.fresh(this));
                ref.addAttribute("ownerElementID", source.id());
                ref.addAttribute("realBusiOpid", target.id());
                ref.addAttribute("versiontype", "0");
                markChanged(ref, true);
            }
        }
        markChanged(element, true);
        return new BpfDependConnection(element);
    }

    private void addIdentity(Element element, String name, String label) {
        element.addAttribute("id", BpfIds.fresh(this));
        element.addAttribute("componentID", componentId());
        element.addAttribute("name", name);
        element.addAttribute("displayName", label);
        element.addAttribute("versionType", "0");
    }

    /** Adds a business operation to celllist, retaining all unrelated children. */
    public BpfBusiOperation addBusiOperation(String name, String displayName, Point position) {
        Element section = ensureSection("celllist");
        Element element = section.addElement("busioperation");
        BpfGeometry.write(element, new java.awt.Rectangle(position == null ? 0 : position.x,
                position == null ? 0 : position.y, 80, 100));
        BpfAttrs.set(element, "id", BpfIds.fresh(this));
        BpfAttrs.set(element, "componentID", componentId());
        BpfAttrs.set(element, "name", name == null ? "" : name);
        BpfAttrs.set(element, "displayName", displayName == null ? "" : displayName);
        BpfAttrs.set(element, "visibility", "public");
        BpfAttrs.set(element, "logtype", "ADD");
        BpfAttrs.set(element, "needlog", "true");
        // 官方 busioperation 默认属性：新建即写全，保证 XML 往返不丢失结构。
        BpfAttrs.set(element, "dataType", "");
        BpfAttrs.set(element, "dbtype", "");
        BpfAttrs.set(element, "fullClassName", "");
        BpfAttrs.set(element, "resid", "");
        BpfAttrs.set(element, "typeName", "");
        BpfAttrs.set(element, "typeDisplayName", "");
        BpfAttrs.set(element, "isAuthorization", "true");
        BpfAttrs.set(element, "isBusiActivity", "false");
        BpfAttrs.set(element, "description", "");
        BpfAttrs.set(element, "help", "");
        element.addElement("refoperationlist");
        markChanged(element, true);
        return new BpfBusiOperation(element);
    }

    /** Adds an interface with its required method and implementation sections. */
    public BpfOpInterface addOpInterface(String name, String displayName, Point position) {
        Element section = ensureSection("celllist");
        Element element = section.addElement("opinterface");
        BpfGeometry.write(element, new java.awt.Rectangle(position == null ? 0 : position.x,
                position == null ? 0 : position.y, 80, 100));
        BpfAttrs.set(element, "id", BpfIds.fresh(this));
        BpfAttrs.set(element, "componentID", componentId());
        BpfAttrs.set(element, "name", name == null ? "" : name);
        BpfAttrs.set(element, "displayName", displayName == null ? "" : displayName);
        BpfAttrs.set(element, "visibility", "public");
        element.addElement("operationlist");
        element.addElement("opImpllist");
        markChanged(element, true);
        return new BpfOpInterface(element);
    }

    /** Adds a method and its parameter section. */
    public BpfOperation addOperation(BpfOpInterface opInterface, String name) {
        if (opInterface == null) {
            throw new IllegalArgumentException("方法所属接口不能为空");
        }
        Element list = ensureChild(opInterface.element(), "operationlist");
        Element element = list.addElement("operation");
        BpfAttrs.set(element, "id", BpfIds.fresh(this));
        BpfAttrs.set(element, "opItfID", opInterface.id());
        BpfAttrs.set(element, "ownerElementID", opInterface.id());
        BpfAttrs.set(element, "componentID", componentId());
        BpfAttrs.set(element, "name", name == null ? "" : name);
        BpfAttrs.set(element, "displayName", name == null ? "" : name);
        BpfAttrs.set(element, "dataTypeStyle", "SINGLE");
        BpfAttrs.set(element, "visibility", "public");
        // 官方 operation 默认属性，与 poarrive.bpf 常见取值一致。
        BpfAttrs.set(element, "isAggVOReturn", "false");
        BpfAttrs.set(element, "methodException", "nc.vo.pub.BusinessException");
        BpfAttrs.set(element, "transKind", "NEVER");
        BpfAttrs.set(element, "defclassname", "");
        BpfAttrs.set(element, "forBusinessEntity", "N");
        BpfAttrs.set(element, "resid", "");
        BpfAttrs.set(element, "versionType", "0");
        element.addElement("paramlist");
        markChanged(element, true);
        return new BpfOperation(element);
    }

    /** Adds a parameter without ever generating an id attribute. */
    public BpfParameter addParameter(BpfOperation operation, String name) {
        if (operation == null) {
            throw new IllegalArgumentException("参数所属方法不能为空");
        }
        Element list = ensureChild(operation.element(), "paramlist");
        Element element = list.addElement("parameter");
        BpfAttrs.set(element, "operationID", operation.id());
        BpfAttrs.set(element, "name", name == null ? "" : name);
        BpfAttrs.set(element, "displayName", name == null ? "" : name);
        BpfAttrs.set(element, "dataType", "");
        BpfAttrs.set(element, "dataTypeStyle", "SINGLE");
        // 官方 parameter 默认属性，与 poarrive.bpf 常见取值一致。
        BpfAttrs.set(element, "dbtype", "");
        BpfAttrs.set(element, "paramTypeForLog", "0");
        BpfAttrs.set(element, "paramdefclassname", "");
        BpfAttrs.set(element, "typeName", "");
        BpfAttrs.set(element, "typeDisplayName", "");
        BpfAttrs.set(element, "isAggVO", "false");
        BpfAttrs.set(element, "versionType", "0");
        int previousSequence = operation.parameters().stream().filter(parameter -> parameter.element() != element)
                .mapToInt(BpfParameter::sequence).max().orElse(-1);
        BpfAttrs.set(element, "sequence", Integer.toString(previousSequence + 1));
        markChanged(element, true);
        return new BpfParameter(element);
    }

    /** Creates the canonical reference whose id equals the target method id. */
    public BpfRefOperation link(BpfBusiOperation businessOperation, BpfOperation operation) {
        if (businessOperation == null || operation == null) {
            throw new IllegalArgumentException("关联的业务操作和方法不能为空");
        }
        BpfOpInterface owner = interfaceOf(operation);
        Element list = ensureChild(businessOperation.element(), "refoperationlist");
        for (Element candidate : list.elements("refoperation")) {
            if (operation.id().equals(BpfAttrs.get(candidate, "id"))) {
                return new BpfRefOperation(candidate);
            }
        }
        Element element = list.addElement("refoperation");
        BpfAttrs.set(element, "id", operation.id());
        BpfAttrs.set(element, "opItfID", owner == null ? operation.opItfID() : owner.id());
        BpfAttrs.set(element, "ownerElementID", businessOperation.id());
        BpfAttrs.set(element, "componentID", componentId());
        BpfAttrs.set(element, "versiontype", "0");
        markChanged(element, true);
        return new BpfRefOperation(element);
    }

    /** Removes editable nodes and optionally cascades references. Unknown/read-only nodes are protected. */
    public boolean remove(BpfNode node, boolean cascadeRefs) {
        if (node == null || node.kind() == BpfNodeKind.COMPONENT || node.kind() == BpfNodeKind.UNKNOWN) {
            return false;
        }
        Element element = node.element();
        if (element.getParent() == null) {
            return false;
        }
        String id = node.id();
        if (cascadeRefs && !id.isEmpty()
                && (node.kind() == BpfNodeKind.OPINTERFACE || node.kind() == BpfNodeKind.OPERATION)) {
            for (BpfBusiOperation operation : busiOperations()) {
                for (BpfRefOperation ref : operation.refs()) {
                    if (node.kind() == BpfNodeKind.OPINTERFACE ? id.equals(ref.opItfID()) : id.equals(ref.id())) {
                        markChanged(ref.element(), true);
                        ref.element().getParent().remove(ref.element());
                    }
                }
            }
        }
        if (isDiagramNode(node) && !id.isEmpty()) {
            for (BpfDependConnection connection : connections()) {
                if (id.equals(connection.source()) || id.equals(connection.target())) {
                    remove(connection, false);
                }
            }
        }
        if (node instanceof BpfDependConnection && BpfRelationKind.of(element.getName()) == BpfRelationKind.COMPOSITION) {
            BpfDependConnection link = (BpfDependConnection) node;
            for (BpfNode item : diagramNodes()) {
                if (link.source().equals(item.id())) {
                    for (Element list : item.element().elements("refBusiOperationlist")) {
                        for (Element ref : list.elements("refbusioperation")) {
                            if (link.target().equals(BpfAttrs.get(ref, "realBusiOpid"))) {
                                markChanged(ref, true);
                                ref.detach();
                            }
                        }
                    }
                }
            }
        }
        BpfOperation parameterOwner = node.kind() == BpfNodeKind.PARAMETER ? operationOf(element) : null;
        markChanged(element, true);
        rowTokens.remove(element);
        BpfNodeFactory.release(element);
        element.getParent().remove(element);
        resequenceParameters(parameterOwner);
        return true;
    }

    /** Moves a parameter up and rewrites contiguous sequence values. */
    public boolean moveUp(BpfNode node) {
        return move(node, -1);
    }

    /** Moves a parameter down and rewrites contiguous sequence values. */
    public boolean moveDown(BpfNode node) {
        return move(node, 1);
    }

    /** Returns current display text through the registered T03 renderer. */
    public String currentXml() {
        BpfContracts.TextRenderer renderer = BpfContracts.RENDERER;
        if (renderer == null) {
            throw new IllegalStateException("BPF XML 序列化器尚未注册");
        }
        return renderer.render(this);
    }

    /** Returns canonical asXML text for comparison only, never for display or disk output. */
    public String canonical() {
        return xml.asXML();
    }

    /** Computes the next version without mutating the live draft. */
    public long nextVersion() {
        return Math.addExact(component().version(), 1L);
    }

    /** Renders a cloned candidate with version+1; the live DOM remains unchanged. */
    public String renderCandidate(long version) {
        if (version < 0L) {
            throw new IllegalArgumentException("候选版本不能为负数");
        }
        BpfContracts.TextRenderer renderer = BpfContracts.RENDERER;
        if (renderer == null) {
            throw new IllegalStateException("BPF XML 序列化器尚未注册");
        }
        Document candidate = (Document) xml.clone();
        BpfAttrs.set(candidate.getRootElement(), "version", Long.toString(version));
        return renderer.render(candidate, version);
    }

    /** Restores parsed text while retaining the root object's identity. */
    public void restore(String text) {
        BpfContracts.Parser parser = BpfContracts.PARSER;
        if (parser == null) {
            throw new IllegalStateException("BPF XML 解析器尚未注册");
        }
        Document parsed = parser.parse(text);
        Element newRoot = parsed.getRootElement();
        if (newRoot == null) {
            throw new IllegalArgumentException("BPF XML 缺少根节点");
        }
        Map<String, Long> oldTokens = signatures(root);
        List<org.dom4j.Attribute> attributes = new ArrayList<>();
        for (org.dom4j.Attribute attribute : newRoot.attributes()) {
            attributes.add((org.dom4j.Attribute) attribute.clone());
        }
        root.setAttributes(attributes);
        root.clearContent();
        for (org.dom4j.Node content : newRoot.content()) {
            root.add((org.dom4j.Node) content.clone());
        }
        // 保留 XML 视图修改的根节点前后注释和处理指令。
        // Retain comments and processing instructions outside the root after XML edits.
        xml.clearContent();
        for (org.dom4j.Node content : parsed.content()) {
            if (content == newRoot) xml.setRootElement(root);
            else xml.add((org.dom4j.Node) content.clone());
        }
        rowTokens.clear();
        remapTokens(root, oldTokens);
        markChanged(root, true);
    }

    /** Clears dirty state after a successful save. */
    public void markSaved(String canonical, byte[] bytes) {
        dirty.clear();
        modified = false;
        changes.firePropertyChange("saved", null, canonical);
    }

    /** Marks an element and its ancestors dirty, exposing a stable pre-mutation key. */
    public void markChanged(Element element, boolean structural) {
        Element current = element;
        while (current != null) {
            rowTokens.put(current, BpfNodeFactory.rowToken(current));
            dirty.add(BpfNodeFactory.refOf(current));
            current = current.getParent();
        }
        boolean wasModified = modified;
        modified = true;
        changes.firePropertyChange("modified", wasModified, true);
    }

    public BpfRef refOf(Element element) {
        return BpfNodeFactory.refOf(element);
    }

    /** Finds an editable node by stable key, returning null after deletion. */
    public BpfNode find(BpfRef key) {
        if (key == null) {
            return null;
        }
        for (Element element : allElements()) {
            if (key.equals(BpfNodeFactory.refOf(element))) {
                return BpfNodeFactory.wrap(element);
            }
        }
        return null;
    }

    private List<Element> allElements() {
        List<Element> result = new ArrayList<>();
        result.add(root);
        collectElements(root, result);
        return result;
    }

    private void collectElements(Element parent, List<Element> result) {
        for (Element child : parent.elements()) {
            result.add(child);
            collectElements(child, result);
        }
    }

    private Element ensureSection(String tag) {
        Element section = null;
        for (Element child : root.elements()) {
            if (child.getName().equalsIgnoreCase(tag)) {
                section = child;
                break;
            }
        }
        if (section == null) {
            section = root.addElement(tag);
        }
        return section;
    }

    private Element ensureChild(Element parent, String tag) {
        for (Element child : parent.elements()) {
            if (child.getName().equalsIgnoreCase(tag)) {
                return child;
            }
        }
        return parent.addElement(tag);
    }

    private String componentId() {
        String id = BpfAttrs.get(root, "id");
        if (id.isEmpty()) {
            id = BpfIds.fresh(this);
            BpfAttrs.set(root, "id", id);
            markChanged(root, false);
        }
        return id;
    }

    private BpfOpInterface interfaceOf(BpfOperation operation) {
        Element parent = operation.element().getParent();
        while (parent != null) {
            if (parent.getName().equalsIgnoreCase("opinterface")) {
                return new BpfOpInterface(parent);
            }
            parent = parent.getParent();
        }
        return null;
    }

    private BpfOperation operationOf(Element element) {
        Element parent = element.getParent();
        while (parent != null) {
            if (parent.getName().equalsIgnoreCase("operation")) {
                return new BpfOperation(parent);
            }
            parent = parent.getParent();
        }
        return null;
    }

    private boolean move(BpfNode node, int direction) {
        if (node == null || node.kind() != BpfNodeKind.PARAMETER) {
            return false;
        }
        Element element = node.element();
        Element list = element.getParent();
        if (list == null || !list.getName().equalsIgnoreCase("paramlist")) {
            return false;
        }
        List<Element> parameters = new ArrayList<>();
        for (BpfParameter parameter : operationOf(element).parameters()) parameters.add(parameter.element());
        int index = parameters.indexOf(element);
        int target = index + direction;
        if (index < 0 || target < 0 || target >= parameters.size()) {
            return false;
        }
        markChanged(element, false);
        Collections.swap(parameters, index, target);
        for (int i = 0; i < parameters.size(); i++) BpfAttrs.set(parameters.get(i), "sequence", Integer.toString(i));
        return true;
    }

    private void resequenceParameters(BpfOperation operation) {
        if (operation == null) {
            return;
        }
        int sequence = 0;
        for (BpfParameter parameter : operation.parameters()) {
            BpfAttrs.set(parameter.element(), "sequence", Integer.toString(sequence++));
        }
    }

    private void indexTokens(Element parent) {
        rowTokens.put(parent, BpfNodeFactory.rowToken(parent));
        for (Element child : parent.elements()) {
            indexTokens(child);
        }
    }

    private Map<String, Long> signatures(Element parent) {
        Map<String, Long> result = new HashMap<>();
        collectSignatures(parent, result);
        return result;
    }

    private void collectSignatures(Element parent, Map<String, Long> result) {
        Long token = rowTokens.get(parent);
        if (token != null) {
            result.put(signature(parent), token);
        }
        for (Element child : parent.elements()) {
            collectSignatures(child, result);
        }
    }

    private String signature(Element element) {
        String tag = element.getName().toLowerCase(java.util.Locale.ROOT);
        String id = BpfAttrs.get(element, "id");
        if (!id.isEmpty()) {
            return tag + "#id=" + id;
        }
        if (tag.equals("parameter")) {
            return tag + "#op=" + BpfAttrs.get(element, "operationID") + "#name="
                    + BpfAttrs.get(element, "name") + "#seq=" + BpfAttrs.get(element, "sequence");
        }
        Element parent = element.getParent();
        String parentId = parent == null ? "" : BpfAttrs.get(parent, "id");
        return tag + "#parent=" + parentId + "#name=" + BpfAttrs.get(element, "name");
    }

    private void remapTokens(Element parent, Map<String, Long> oldTokens) {
        Long token = oldTokens.get(signature(parent));
        if (token == null) {
            token = BpfNodeFactory.rowToken(parent);
        } else {
            parent.setData(token);
        }
        rowTokens.put(parent, token);
        for (Element child : parent.elements()) {
            remapTokens(child, oldTokens);
        }
    }
}
