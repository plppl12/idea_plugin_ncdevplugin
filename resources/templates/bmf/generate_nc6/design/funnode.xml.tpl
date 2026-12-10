/*[- 节点设计器的节点、模板、Spring 和 UIF2 模型链接。其余动作由客户端 Spring 装配。
-]*/<?xml version="1.0" encoding="UTF-8"?>
<beans xmlns="http://www.springframework.org/schema/beans">
    <bean id="general" class="nc.pubapp.pade.code.funnode.FunNodePara">
        <property name="moduleName" value="[(${module})]"/>
        <property name="funcode" value="[(${code})]"/>
        <property name="funNodeName" value="[(${name})]"/>
        <property name="clientPackName" value="[(${clientPackage})]"/>
        <property name="metaData" value="[(${metadata})]"/>
        <property name="xmlPath" value="[(${config})]"/>
        <property name="metaDataType" value="[(${kind})]"/>
        <property name="uif2ModelFilePath" value="[(${uiModel})]"/>
        <property name="busiCompName" value="[(${businessComponent})]"/>
        <property name="metaDataId" value="[(${entityId})]"/>
        <property name="funcregispath" value="[(${register})]"/>
[# th:if="${bpf}"]        <property name="bpfPath" value="[(${bpfPath})]"/>
[/][# th:if="${hasBillDate}"]        <property name="dbilldDate" value="[(${billDate})]"/>
[/]    </bean>
    <bean id="templet" class="nc.pubapp.pade.code.funnode.Templet">
        <property name="nodeKey" value="bt"/>
        <property name="templetPath" value="[(${register})]"/>
    </bean>
</beans>
