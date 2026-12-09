package com.air.nc5dev.editor.bpf.util;

import com.air.nc5dev.editor.bpf.model.BpfDocument;
import com.air.nc5dev.editor.bpf.model.BpfNode;
import com.air.nc5dev.editor.bpf.model.BpfNodeKind;
import org.dom4j.Element;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * BPF 画板重新自动布局：主结构节点按类型分列，注释等其它节点放到下方并按行排列。
 * 参考 BMF 的 BmfCanvasLayout，只改 x/y，width/height 一律沿用节点自身的值。
 */
public final class BpfCanvasLayout {
    /** 画板四周留白。 */
    private static final int MARGIN = 30;
    /** 同排节点水平间距。 */
    private static final int HORIZONTAL_GAP = 76;
    /** 同列及跨排节点垂直间距。 */
    private static final int VERTICAL_GAP = 46;
    /** 其它节点每行最多放几个，超过后换行。 */
    private static final int ROW_LIMIT = 5;

    private BpfCanvasLayout() {
    }

    /**
     * 按当前模型重新排列画板节点，并把变化写回 DOM。
     *
     * @param model 当前 BPF 草稿模型
     * @return 是否有节点坐标发生变化；无变化时不会触碰任何属性
     */
    public static boolean arrange(BpfDocument model) {
        if (model == null) {
            return false;
        }
        Map<Element, Point> positions = positions(model.diagramNodes());
        boolean changed = false;
        for (Map.Entry<Element, Point> entry : positions.entrySet()) {
            Element element = entry.getKey();
            Point point = entry.getValue();
            Rectangle current = BpfGeometry.of(element);
            if (point.x == current.x && point.y == current.y) {
                continue;
            }
            // 用原宽高构造目标矩形，确保自动布局只改坐标、不覆盖用户设定的尺寸。
            Rectangle target = new Rectangle(point.x, point.y, current.width, current.height);
            if (BpfGeometry.write(element, target)) {
                model.markChanged(element, false);
                changed = true;
            }
        }
        return changed;
    }

    /** 计算每个画板节点的新坐标；同类型节点归入同一列，其它节点单独按行排布。 */
    static Map<Element, Point> positions(List<BpfNode> nodes) {
        List<BpfNode> activities = new ArrayList<>();
        List<BpfNode> operations = new ArrayList<>();
        List<BpfNode> interfaces = new ArrayList<>();
        List<BpfNode> other = new ArrayList<>();
        for (BpfNode node : nodes) {
            if (node == null || node.element() == null) {
                continue;
            }
            switch (node.kind()) {
                case ACTIVITY:
                    activities.add(node);
                    break;
                case BUSIOPERATION:
                    operations.add(node);
                    break;
                case OPINTERFACE:
                    interfaces.add(node);
                    break;
                default:
                    other.add(node);
                    break;
            }
        }
        Map<Element, Point> result = new LinkedHashMap<>();
        // 主结构节点按类型从左到右分列：业务活动 → 业务操作 → 操作接口。
        int x = MARGIN;
        int bottom = MARGIN;
        for (List<BpfNode> column : List.of(activities, operations, interfaces)) {
            if (column.isEmpty()) {
                continue;
            }
            int y = MARGIN;
            int widest = 0;
            for (BpfNode node : column) {
                Rectangle box = BpfGeometry.of(node.element());
                result.put(node.element(), new Point(x, y));
                widest = Math.max(widest, box.width);
                y += box.height + VERTICAL_GAP;
            }
            x += widest + HORIZONTAL_GAP;
            bottom = Math.max(bottom, y);
        }
        // 注释、外部引用等节点另起一片区域，每行最多 ROW_LIMIT 个。
        placeRows(other, result, bottom);
        return result;
    }

    private static void placeRows(List<BpfNode> nodes, Map<Element, Point> result, int top) {
        int x = MARGIN;
        int y = top;
        int tallest = 0;
        int count = 0;
        for (BpfNode node : nodes) {
            if (count == ROW_LIMIT) {
                count = 0;
                x = MARGIN;
                y += tallest + VERTICAL_GAP;
                tallest = 0;
            }
            Rectangle box = BpfGeometry.of(node.element());
            result.put(node.element(), new Point(x, y));
            x += box.width + HORIZONTAL_GAP;
            tallest = Math.max(tallest, box.height);
            count++;
        }
    }
}
