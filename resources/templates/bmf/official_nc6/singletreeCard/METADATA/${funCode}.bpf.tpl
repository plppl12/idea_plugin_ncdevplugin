<?xml version="1.0" encoding="UTF-8"?>
<component conRouterType="手动" createIndustry="0" createTime="2011-11-11 15:44:21" creator="" description="" displayName="[(${metaMainEntityName})]" fromSourceBmf="true" gencodestyle="NC传统样式" help="" id="[(${bpfId})]" industry="0" industryChanged="false" industryIncrease="false" industryName="基础行业" isSource="false" isbizmodel="true" mainEntity="" modifier="" modifyIndustry="0" modifyTime="2012-06-26 20:43:55" name="[(${metaMainEntityName})]" namespace="[(${nameSpace})]" ownModule="[(${moduleName})]" preLoad="false" resModuleName="[(${metaMainEntityName})]" resid="" version="54" versionType="0">
    <celllist>
        <opinterface componentID="[(${bpfId})]" createIndustry="0" createTime="2011-11-11 15:44:24" creator="" description="" displayName="操作接口" fullClassName="[(${itfFullClassName})]" height="155" help="" id="[(${opinterfaceId})]" implClsName="[(${implFullClassName})]" industryChanged="false" isAuthorization="true" isBusiActivity="false" isBusiOperation="false" isSource="false" modifier="" modifyIndustry="0" modifyTime="2012-06-26 20:43:55" name="Op[(${metaMainEntityName})]Interface" remote="true" resid="" singleton="true" transprop="NONE" version="" versionType="0" visibility="public" width="136" x="68" y="52">
            <operationlist>
                 <operation dataTypeStyle="SINGLE" defclassname="" displayName="删除" forBusinessEntity="N" help="" id="[(${deleteOpId})]" isAggVOReturn="false" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="delete" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" description="" displayName="vo" isAggVO="false" name="vo" operationID="[(${deleteOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="SINGLE" dbtype="" defclassname="" displayName="增加" forBusinessEntity="N" help="" id="[(${insertOpId})]" isAggVOReturn="false" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="insert" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="SINGLE" dbtype="" description="" displayName="vo" isAggVO="false" name="vo" operationID="[(${insertOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="SINGLE" dbtype="" defclassname="" displayName="修改" forBusinessEntity="N" help="" id="[(${updateOpId})]" isAggVOReturn="false" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="update" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="[(${metaMainEntityID})]" dataTypeStyle="SINGLE" dbtype="" description="" displayName="vo" isAggVO="false" name="vo" operationID="[(${updateOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0"/>
                    </paramlist>
                </operation>
                <operation dataType="[(${metaMainEntityID})]" dataTypeStyle="ARRAY" dbtype="" defclassname="" displayName="queryByQueryScheme" forBusinessEntity="N" help="" id="[(${queryOpId})]" isAggVOReturn="false" isBusiActivity="false" methodException="nc.vo.pub.BusinessException" name="queryByQueryScheme" opItfID="[(${opinterfaceId})]" ownerElementID="[(${opinterfaceId})]" transKind="REQUIRED" typeDisplayName="[(${metaMainEntityDisplayName})]" typeName="[(${metaMainEntityName})]" versionType="0" visibility="public">
                    <paramlist>
                        <parameter dataType="BS000010000100001056" dataTypeStyle="SINGLE" dbtype="varchar" description="" displayName="whereSql" isAggVO="false" name="whereSql" operationID="[(${queryOpId})]" paramTypeForLog="7" paramdefclassname="" sequence="0" typeDisplayName="String" typeName="String" versionType="0"/>
                    </paramlist>
                </operation>
                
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
