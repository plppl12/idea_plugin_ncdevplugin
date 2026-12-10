/*[- NC65 卡片编辑事件。只读字段来自元数据，金额联动只对满足预置条件的子表生效。
    注意：NC6 运行在 JDK6，本类不得使用 lambda / java.util.function / 集合 diamond 等 JDK7+ 语法。
-]*/package [(${packageName})];

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import nc.ui.pub.beans.UIRefPane;
import nc.ui.pub.beans.constenum.IConstEnum;
import nc.ui.pub.bill.BillCardPanel;
import nc.ui.pub.bill.BillEditEvent;
import nc.ui.pub.bill.BillEditListener;
import nc.ui.pub.bill.BillItem;
import nc.vo.pub.lang.UFDouble;

public class NodeEditHandlers {
    /** JDK6 兼容的回调接口，替代 java.util.function.Consumer。 */
    private interface EditCallback {
        void call(BillEditEvent event);
    }

    private static final Set<String> HEAD_READ_ONLY = [(${headReadOnly})];
    private static final Set<String> AMOUNT_TABLES = [(${amountTables})];

    /** 在装载单据模板和数据后，为当前卡片绑定一次事件。 */
    public void bind(final BillCardPanel card) {
        // JDK6：匿名内部类，禁止 lambda。
        card.setBillBeforeEditListenerHeadTail(new BillEditListener() {
            @Override public void afterEdit(BillEditEvent event) {
                beforeHeadTailEdit(card, event == null ? null : event.getItem());
            }
            @Override public void bodyRowChange(BillEditEvent event) { }
        });
        card.addBillEditListenerHeadTail(listener(new EditCallback() {
            @Override public void call(BillEditEvent event) { afterHeadTailEdit(card, event); }
        }, new EditCallback() {
            @Override public void call(BillEditEvent event) { }
        }));
        String[] tableCodes = card.getBillData().getBodyTableCodes();
        if (tableCodes == null) return;
        for (final String tableCode : tableCodes) {
            card.addBodyEditListener2(tableCode, new BillEditListener() {
                @Override public void afterEdit(BillEditEvent event) {
                    beforeBodyEdit(card, tableCode, event);
                }
                @Override public void bodyRowChange(BillEditEvent event) { }
            });
            card.addEditListener(tableCode, listener(new EditCallback() {
                @Override public void call(BillEditEvent event) { afterBodyEdit(card, tableCode, event); }
            }, new EditCallback() {
                @Override public void call(BillEditEvent event) { afterBodyRowChange(card, tableCode, event); }
            }));
        }
    }

    protected boolean beforeHeadTailEdit(BillCardPanel card, BillItem item) {
        if (item == null || HEAD_READ_ONLY.contains(item.getKey())) return false;
        applyReferenceScope(card, item);
        return true;
    }

    protected void afterHeadTailEdit(BillCardPanel card, BillEditEvent event) {
        String key = event.getKey();
        if (!"pk_org".equals(key) && !"pk_group".equals(key)) return;
        refreshReferences(card, card.getHeadItems());
        refreshReferences(card, card.getTailItems());
        String[] tableCodes = card.getBillData().getBodyTableCodes();
        if (tableCodes == null) return;
        for (String tableCode : tableCodes) {
            refreshReferences(card, card.getBillData().getBodyItemsForTable(tableCode));
        }
    }

    protected boolean beforeBodyEdit(BillCardPanel card, String tableCode, BillEditEvent event) {
        String key = event.getKey();
        if (event.getRow() < 0 || key == null || isBodyReadOnly(tableCode, key)) return false;
        applyReferenceScope(card, card.getBodyItem(tableCode, key));
        return true;
    }

    protected void afterBodyEdit(BillCardPanel card, String tableCode, BillEditEvent event) {
        String key = event.getKey();
        int row = event.getRow();
        if (row < 0 || !AMOUNT_TABLES.contains(tableCode)
                || (!"nquantity".equals(key) && !"nprice".equals(key))) return;
        Object quantity = "nquantity".equals(key) ? event.getValue()
                : card.getBillModel(tableCode).getValueAt(row, "nquantity");
        Object price = "nprice".equals(key) ? event.getValue()
                : card.getBillModel(tableCode).getValueAt(row, "nprice");
        UFDouble amount = blank(quantity) || blank(price) ? null
                : new UFDouble(quantity.toString()).multiply(new UFDouble(price.toString()));
        card.setBodyValueAt(amount, row, "namount", tableCode);
    }

    protected void afterBodyRowChange(BillCardPanel card, String tableCode, BillEditEvent event) {
        if (event.getRow() >= 0) refreshReferences(card, card.getBillData().getBodyItemsForTable(tableCode));
    }

    private static boolean isBodyReadOnly(String tableCode, String key) {
[# th:each="rule : ${bodyRules}"]        if ([(${rule.tableName})].equals(tableCode)) return [(${rule.readOnly})].contains(key);
[/]        return false;
    }

    private static void refreshReferences(BillCardPanel card, BillItem[] items) {
        if (items == null) return;
        for (BillItem item : items) applyReferenceScope(card, item);
    }

    private static void applyReferenceScope(BillCardPanel card, BillItem item) {
        if (item == null || "pk_org".equals(item.getKey()) || "pk_group".equals(item.getKey())
                || !(item.getComponent() instanceof UIRefPane)) return;
        UIRefPane pane = (UIRefPane) item.getComponent();
        if (pane.getRefModel() == null) return;
        BillItem group = card.getHeadTailItem("pk_group");
        BillItem organization = card.getHeadTailItem("pk_org");
        if (group != null) pane.getRefModel().setPk_group(referenceValue(group));
        if (organization != null) pane.getRefModel().setPk_org(referenceValue(organization));
    }

    private static String referenceValue(BillItem item) {
        Object value = item.getValueObject();
        if (value instanceof IConstEnum) value = ((IConstEnum) value).getValue();
        return blank(value) ? null : value.toString();
    }

    private static boolean blank(Object value) {
        return value == null || value.toString().trim().length() == 0;
    }

    private static BillEditListener listener(EditCallback afterEdit, EditCallback rowChange) {
        return new BillEditListener() {
            @Override public void afterEdit(BillEditEvent event) { afterEdit.call(event); }
            @Override public void bodyRowChange(BillEditEvent event) { rowChange.call(event); }
        };
    }
}
