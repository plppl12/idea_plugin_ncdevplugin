/*[- NC65 查询服务对应的业务流程模型，包含接口、操作与查询方案参数。
-]*/<?xml version="1.0" encoding="UTF-8"?>
<component id="[(${componentId})]" name="[(${code})]" displayName="[(${name})]" namespace="[(${namespace})]"
           ownModule="[(${module})]" fromSourceBmf="true" isbizmodel="true" version="1">
    <celllist>
        <opinterface id="[(${interfaceId})]" componentID="[(${componentId})]" name="[(${interfaceName})]"
                     displayName="[(${name})]查询服务" fullClassName="[(${service})]" implClsName="[(${implementation})]"
                     remote="true" singleton="true" visibility="public">
            <operationlist>
                <operation id="[(${operationId})]" opItfID="[(${interfaceId})]" ownerElementID="[(${interfaceId})]"
                           name="[(${queryMethod})]" displayName="[(${queryMethod})]" dataType="[(${entityId})]"
                           dataTypeStyle="ARRAY" isAggVOReturn="[(${aggregate})]" typeName="[(${entityName})]"
                           typeDisplayName="[(${entityLabel})]" methodException="nc.vo.pub.BusinessException"
                           transKind="REQUIRED" visibility="public">
                    <paramlist>
                        <parameter operationID="[(${operationId})]" name="scheme" displayName="scheme"
                                   dataType="BS000010000100001056" dataTypeStyle="SINGLE" typeName="CUSTOM"
                                   paramdefclassname="[(${scheme})]" sequence="0"/>
                    </paramlist>
                </operation>
[# th:each="op : ${operations}"]                <operation id="[(${op.id})]" opItfID="[(${interfaceId})]" ownerElementID="[(${interfaceId})]"
                           name="[(${op.name})]" displayName="[(${op.name})]" dataType="[(${op.dataType})]"
                           dataTypeStyle="SINGLE" isAggVOReturn="[(${op.aggregate})]" typeName="[(${op.typeName})]"
                           typeDisplayName="[(${op.typeLabel})]" methodException="nc.vo.pub.BusinessException"
                           transKind="REQUIRED" visibility="public">
                    <paramlist>
[# th:each="parameter : ${op.parameters}"]                        <parameter operationID="[(${op.id})]" name="[(${parameter.name})]"
                                   displayName="[(${parameter.name})]" dataType="[(${parameter.dataType})]"
                                   dataTypeStyle="SINGLE" typeName="[(${parameter.typeName})]"
                                   paramdefclassname="[(${parameter.className})]" sequence="[(${parameterStat.index})]"/>
[/]                    </paramlist>
                </operation>
[/]            </operationlist>
        </opinterface>
    </celllist>
    <connectlist/>
</component>
