package com.air.nc5dev.editor.common;

import java.util.Arrays;
import java.util.List;

import static com.air.nc5dev.editor.bmf.BmfTestSupport.assertEquals;
import static com.air.nc5dev.editor.bmf.BmfTestSupport.assertTrue;
import static com.air.nc5dev.editor.bmf.BmfTestSupport.run;

/** Pure-data regression for the generic searchable picker factories. */
final class SearchPickersTest {
    public static void main(String[] args) {
        run("Table 过滤按编码/名称/位置命中且回写 key", SearchPickersTest::tableFiltering);
        run("Tree 按 parentKey 构建层级且过滤保留祖先", SearchPickersTest::treeHierarchyAndFiltering);
        run("枚举工厂生成稳定 key", SearchPickersTest::enumFactory);
    }

    private static void tableFiltering() {
        List<PickerItem> items = Arrays.asList(
                new PickerItem("FUNC001", "功能编码一", "应用注册/销售管理"),
                new PickerItem("FUNC002", "功能编码二", "应用注册/库存管理"),
                new PickerItem("MENU001", "菜单编码一", "菜单注册/销售管理"));
        assertEquals("编码命中", 1, SearchPickers.filterTable(items, "func001").size());
        assertEquals("编码命中回写 key", "FUNC001",
                SearchPickers.filterTable(items, "func001").get(0).key());
        assertEquals("名称命中", 1, SearchPickers.filterTable(items, "功能编码二").size());
        assertEquals("位置命中", 2, SearchPickers.filterTable(items, "销售管理").size());
        assertEquals("空查询显示全部", 3, SearchPickers.filterTable(items, "  ").size());
    }

    private static void treeHierarchyAndFiltering() {
        List<PickerItem> items = Arrays.asList(
                new PickerItem("MENU001", "一级菜单", ""),
                new PickerItem("MENU002", "二级菜单", "", "MENU001"),
                new PickerItem("MENU003", "三级菜单", "", "MENU002"),
                new PickerItem("MENU004", "无关菜单", ""));
        List<PickerItem> normalized = SearchPickers.fromTreeItems(items);
        assertEquals("根节点 parentKey 为 null", null, normalized.get(0).parentKey());
        assertEquals("子节点 parentKey 保留", "MENU001", normalized.get(1).parentKey());
        List<PickerItem> visible = SearchPickers.filterTree(items, "三级");
        assertEquals("过滤后保留命中节点及其祖先", 3, visible.size());
        assertEquals("祖先节点仍指向其父级", "MENU001", visible.get(1).parentKey());
        assertEquals("命中节点用 key 回写", "MENU003", visible.get(2).key());
        assertEquals("无关分支被过滤", 0, SearchPickers.filterTree(items, "不存在").size());

        List<PickerItem> orphans = SearchPickers.fromTreeItems(Arrays.asList(
                new PickerItem("A", "A", "", "MISSING"),
                new PickerItem("B", "B", "", "A")));
        assertEquals("孤儿节点挂根", null, orphans.get(0).parentKey());
        assertEquals("有效父子关系保留", "A", orphans.get(1).parentKey());
    }

    private static void enumFactory() {
        List<PickerItem> items = SearchPickers.fromEnums(new String[]{"SINGLE", "ARRAY", "  "});
        assertEquals("过滤空值", 2, items.size());
        assertTrue("key 与 label 一致", items.get(0).key().equals(items.get(0).label()));
        assertEquals("顺序保持", "ARRAY", items.get(1).key());
    }
}
