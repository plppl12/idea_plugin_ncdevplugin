package com.air.nc5dev.editor.bmf.publish.ncc;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import org.dom4j.Element;

import static com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument.attr;

public final class BmfLcdpBusinessFlow {
    private static final String FLOW_INTERFACE = "2fd714f0-b6b0-4aeb-906e-ead92767ce32";
    private static final String BUSINESS_TYPE_ATTRIBUTE = "aa80f66e-f1e3-47cd-818c-e3218b7e207e";
    private static final String TRANSACTION_TYPE_ATTRIBUTE = "9d7601f0-4ed7-4dca-868d-1c2a976fe458";
    private static final String BUSINESS_TYPE_ENTITY = "7717f1a3-b777-454e-abb5-ef8705a0f0c2";

    public final String businessTypeField;
    public final String transactionTypeField;

    private BmfLcdpBusinessFlow(String businessTypeField, String transactionTypeField) {
        this.businessTypeField = businessTypeField;
        this.transactionTypeField = transactionTypeField;
    }

    public static BmfLcdpBusinessFlow read(BmfCanvasDocument model, Element head, BmfLcdpPlan.Settings settings) {
        if (settings.kind() != BmfLcdpPlan.Kind.DESKTOP || !settings.pc.approvalFlow || settings.billType().isBlank()) {
            throw new IllegalArgumentException("业务流需要启用审批流并设置单据类型编码");
        }
        Element businessType = mappedAttribute(model, head, BUSINESS_TYPE_ATTRIBUTE);
        if (businessType == null) {
            throw new IllegalArgumentException("业务流要求 BMF 主实体实现 IFlowBizItf 并映射业务类型（busitype）");
        }
        if (!BUSINESS_TYPE_ENTITY.equalsIgnoreCase(attr(businessType, "dataType"))
                || !"REF".equalsIgnoreCase(attr(businessType, "dataTypeStyle"))) {
            throw new IllegalArgumentException("业务类型属性 " + attr(businessType, "name")
                    + " 需要配置为参照类型，并指向业务流程元数据实体");
        }
        Element transactionType = mappedAttribute(model, head, TRANSACTION_TYPE_ATTRIBUTE);
        return new BmfLcdpBusinessFlow(attr(businessType, "name"),
                transactionType == null ? "" : attr(transactionType, "name"));
    }

    private static Element mappedAttribute(BmfCanvasDocument model, Element head, String interfaceAttribute) {
        Element maps = head.element("busimaps");
        if (maps == null) {
            return null;
        }
        for (Element mapping : maps.elements("busimap")) {
            if (FLOW_INTERFACE.equalsIgnoreCase(attr(mapping, "busiitfid"))
                    && interfaceAttribute.equalsIgnoreCase(attr(mapping, "busiitfattrid"))) {
                String id = attr(mapping, "attrid");
                return model.items(head).stream().filter(field -> !id.isEmpty() && id.equals(attr(field, "id")))
                        .findFirst().orElse(null);
            }
        }
        return null;
    }
}
