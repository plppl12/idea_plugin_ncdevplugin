<?xml version="1.0" encoding="UTF-8"?>
<component conRouterType="手动" createIndustry="0" createTime="2011-11-11 15:44:21" creator="" description="" displayName="[(${metaMainEntityName})]" fromSourceBmf="true" gencodestyle="NC传统样式" help="" id="[(${bpfId})]" industry="0" industryChanged="false" industryIncrease="false" industryName="基础行业" isSource="false" isbizmodel="true" mainEntity="" modifier="" modifyIndustry="0" modifyTime="2012-06-26 20:43:55" name="[(${metaMainEntityName})]" namespace="[(${nameSpace})]" ownModule="[(${moduleName})]" preLoad="false" resModuleName="[(${metaMainEntityName})]" resid="" version="54" versionType="0">
    <celllist>
        <opinterface componentID="[(${bpfId})]" createIndustry="0" createTime="2011-11-11 15:44:24" creator="" description="" displayName="操作接口" fullClassName="[(${itfFullClassName})]" height="155" help="" id="[(${opinterfaceId})]" implClsName="[(${implFullClassName})]" industryChanged="false" isAuthorization="true" isBusiActivity="false" isBusiOperation="false" isSource="false" modifier="" modifyIndustry="0" modifyTime="2012-06-26 20:43:55" name="Op[(${metaMainEntityName})]Interface" remote="true" resid="" singleton="true" transprop="NONE" version="" versionType="0" visibility="public" width="136" x="68" y="52">
            <operationlist>
[# th:if="${iduChecked}"]
  [# th:if="${scriptChecked}"]
                <operation dataTypeStyle="SINGLE" defclassname="" displayName="删除" forBusinessEntity="N" help="" id="[(${deleteOpId})]" isAggVOReturn="false" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="delete" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="clientFullVOs" isAggVO="true" name="clientFullVOs" operationID="[(${deleteOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="originBills" isAggVO="true" name="originBills" operationID="[(${deleteOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="1" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="增加" forBusinessEntity="N" help="" id="[(${insertOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="insert" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="clientFullVOs" isAggVO="true" name="clientFullVOs" operationID="[(${insertOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="originBills" isAggVO="true" name="originBills" operationID="[(${insertOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="1" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="修改" forBusinessEntity="N" help="" id="[(${updateOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="update" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="clientFullVOs" isAggVO="true" name="clientFullVOs" operationID="[(${updateOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="originBills" isAggVO="true" name="originBills" operationID="[(${updateOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="1" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
   [/]
   [# th:unless="${scriptChecked}"]
                 <operation dataTypeStyle="SINGLE" defclassname="" displayName="删除" forBusinessEntity="N" help="" id="[(${deleteOpId})]" isAggVOReturn="false" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="delete" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="vo" isAggVO="true" name="vo" operationID="[(${deleteOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="增加" forBusinessEntity="N" help="" id="[(${insertOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="insert" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="vo" isAggVO="true" name="vo" operationID="[(${insertOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="修改" forBusinessEntity="N" help="" id="[(${updateOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="update" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="vo" isAggVO="true" name="vo" operationID="[(${updateOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
   [/]
[/]
[# th:if="${pageChecked}"]
                <operation dataType="BS000010000100001001" dataTypeStyle="ARRAY" dbtype="varchar" defclassname="" displayName="查询所有PK" forBusinessEntity="N" help="" id="[(${queryPKOpId})]" isAggVOReturn="false" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="queryPK" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="String" typeName="String" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="BS000010000100001056" dataTypeStyle="SINGLE" dbtype="varchar" description="" displayName="queryScheme" isAggVO="false" name="queryScheme" operationID="[(${queryPKOpId})]" paramTypeForLog="7" paramdefclassname="nc.ui.querytemplate.querytree.IQueryScheme" sequence="0" typeDisplayName="自定义项" typeName="CUSTOM" versionType="0"/>
            [(${metaMainEntityID})][(${metaMainEntityID})]        </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="根据PK查单据" forBusinessEntity="N" help="" id="[(${queryBillByPKOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="querybill" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="BS000010000100001056" dataTypeStyle="SINGLE" dbtype="varchar" description="" displayName="pks" isAggVO="false" name="pks" operationID="[(${queryBillByPKOpId})]" paramTypeForLog="7" paramdefclassname="String[]" sequence="0" typeDisplayName="自定义项" typeName="CUSTOM" versionType="0"/>
                    </paramlist>
                </operation>
[/]
[# th:unless="${pageChecked}"]
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="查询" forBusinessEntity="N" help="" id="[(${queryOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="queryByQueryScheme" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="BS000010000100001056" dataTypeStyle="SINGLE" dbtype="varchar" description="" displayName="queryScheme" isAggVO="false" name="queryScheme" operationID="[(${queryOpId})]" paramTypeForLog="7" paramdefclassname="nc.ui.querytemplate.querytree.IQueryScheme" sequence="0" typeDisplayName="自定义项" typeName="CUSTOM" versionType="0"/>
                    </paramlist>
                </operation>
[/]
[# th:if="${approveChecked}"]
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="提交" forBusinessEntity="N" help="" id="[(${saveOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="save" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="NEVER" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="clientFullVOs" isAggVO="true" name="clientFullVOs" operationID="[(${saveOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="originBills" isAggVO="true" name="originBills" operationID="[(${saveOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="1" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="收回" forBusinessEntity="N" help="" id="[(${unsaveOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="unsave" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="NEVER" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="clientFullVOs" isAggVO="true" name="clientFullVOs" operationID="[(${unsaveOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="originBills" isAggVO="true" name="originBills" operationID="[(${unsaveOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="1" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="审批" forBusinessEntity="N" help="" id="[(${approveOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="approve" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="NEVER" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="clientFullVOs" isAggVO="true" name="clientFullVOs" operationID="[(${approveOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="originBills" isAggVO="true" name="originBills" operationID="[(${approveOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="1" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="弃审" forBusinessEntity="N" help="" id="[(${unapproveOpId})]" isAggVOReturn="true" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="unapprove" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="NEVER" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="clientFullVOs" isAggVO="true" name="clientFullVOs" operationID="[(${unapproveOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="originBills" isAggVO="true" name="originBills" operationID="[(${unapproveOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="1" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
[/]
            </operationlist>
            <opImpllist>
                <opItfImpl createTime="2011-11-19 11:27:58" creator="" description="" displayName="实现类" fullClassName="[(${implFullClassName})]" id="[(${opItfImplId})]" name="Maintain" ownerElementID="[(${opinterfaceId})]" tag="" type="" versionType="0"/>
            </opImpllist>
        </opinterface>
    </celllist>
    <connectlist/>
    <refdepends/>
    <refdependLoseIDs/>
    <cellRemoveLog/>
    <rulers>
        <ruler isHorizontal="true" unit="0">
            <guideList/>
        </ruler>
        <ruler isHorizontal="false" unit="0">
            <guideList/>
        </ruler>
    </rulers>
</component>
