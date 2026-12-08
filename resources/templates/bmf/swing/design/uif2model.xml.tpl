/*[- UIF2 设计模型为单据、查询和可选打印模板声明固定节点键。
-]*/<?xml version="1.0" encoding="UTF-8"?>
<uif2designmodel>
    <uif2elementHModel>
        <uif2element className="" elementType="TEMPLATE_ELEMENT" id="1" isLeaf="true" nodeKey="bt"
                     pid="BILL_TYPE_ID" pk_resourceinfo="" showName="[(${name})]" templateId="[(${billId})]" type="BILL_TYPE_ID"/>
        <uif2element className="" elementType="TEMPLATE_ELEMENT" id="2" isLeaf="true" nodeKey="qt"
                     pid="QUERY_TYPE_ID" pk_resourceinfo="" showName="[(${name})]" templateId="[(${queryId})]" type="QUERY_TYPE_ID"/>
[# th:if="${print}"]        <uif2element className="" elementType="TEMPLATE_ELEMENT" id="3" isLeaf="true" nodeKey="ot"
                     pid="PRINT_TYPE_ID" pk_resourceinfo="" showName="[(${name})]" templateId="[(${printId})]" type="PRINT_TYPE_ID"/>
[/]    </uif2elementHModel>
</uif2designmodel>
