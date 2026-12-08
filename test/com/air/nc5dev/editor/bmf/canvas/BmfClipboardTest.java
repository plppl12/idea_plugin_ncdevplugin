package com.air.nc5dev.editor.bmf.canvas;

import com.air.nc5dev.editor.bmf.BmfTestSupport;


import org.dom4j.Element;

import java.awt.Point;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 复制/粘贴与序列化的回归用例：粘贴后节点与字段 ID 全部重置，类名/表名不冲突。 <br>
 * 直接 main 运行，不依赖 JUnit。
 */
public final class BmfClipboardTest {
    public static void main(String[] args) throws Exception {
        BmfTestSupport.run("XML 快照可往返解析", BmfClipboardTest::roundTrip);
        BmfTestSupport.run("粘贴对象重置节点与字段 ID", BmfClipboardTest::pasteResetsIds);
        System.out.println("全部通过");
    }

    private static void roundTrip() throws Exception {
        BmfCanvasDocument model = BmfCanvasDocument.read(BmfTestSupport.BMF);
        BmfCanvasDocument copy = BmfCanvasDocument.read(model.snapshot());
        BmfTestSupport.assertEquals("节点数量一致", model.nodes().size(), copy.nodes().size());
        BmfTestSupport.assertEquals("表名一致", "t_test", BmfCanvasDocument.attr(copy.nodes().get(0), "tableName"));
    }

    private static void pasteResetsIds() throws Exception {
        BmfCanvasDocument model = BmfCanvasDocument.read(BmfTestSupport.BMF);
        Element source = model.nodes().get(0);
        String sourceId = BmfCanvasDocument.attr(source, "id");
        Element clipboard = model.copyNodeForClipboard(source);
        Element pasted = model.addNodeCopy(clipboard, new Point(10, 10));

        BmfTestSupport.assertEquals("粘贴后有两个节点", 2, model.nodes().size());
        BmfTestSupport.assertTrue("节点 ID 已重置", !sourceId.equals(BmfCanvasDocument.attr(pasted, "id")));
        BmfTestSupport.assertTrue("编码加了唯一后缀",
                !BmfCanvasDocument.attr(source, "name").equals(BmfCanvasDocument.attr(pasted, "name")));
        BmfTestSupport.assertTrue("表名不重复",
                !BmfCanvasDocument.attr(source, "tableName").equals(BmfCanvasDocument.attr(pasted, "tableName")));
        BmfTestSupport.assertEquals("归属到新组件", BmfCanvasDocument.attr(model.root, "id"),
                BmfCanvasDocument.attr(pasted, "componentID"));

        Set<String> ids = new HashSet<>();
        List<String> duplicates = new ArrayList<>();
        collectIds(pasted, ids, duplicates);
        BmfTestSupport.assertTrue("节点与字段 ID 全部唯一，重复：" + duplicates, duplicates.isEmpty());
        BmfTestSupport.assertEquals("字段全部归属新节点", model.items(pasted).size(),
                (int) model.items(pasted).stream()
                        .filter(field -> BmfCanvasDocument.attr(pasted, "id").equals(BmfCanvasDocument.attr(field,
                                "classID"))).count());
    }

    private static void collectIds(Element element, Set<String> ids, List<String> duplicates) {
        String id = BmfCanvasDocument.attr(element, "id");
        if (!id.isEmpty() && !ids.add(id)) duplicates.add(id);
        for (Element child : element.elements()) collectIds(child, ids, duplicates);
    }
}
