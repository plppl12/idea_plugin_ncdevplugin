/*[- 服务设计器的服务接口、实现、元数据及所启用的发布能力。
-]*/<?xml version="1.0" encoding="UTF-8"?>
<beans xmlns="http://www.springframework.org/schema/beans">
    <bean id="general" class="nc.pubapp.pade.code.service.Service">
        <property name="billType" value="[(${billType})]"/>
        <property name="metaData" value="[(${metadata})]"/>
        <property name="approveChecked" value="[(${workflow})]"/>
        <property name="metaDataType" value="[(${kind})]"/>
        <property name="compName" value="[(${businessComponent})]"/>
        <property name="iduChecked" value="[(${maintain})]"/>
        <property name="pageChecked" value="[(${paging})]"/>
        <property name="itfFullClassName" value="[(${service})]"/>
        <property name="implFullClassName" value="[(${implementation})]"/>
    </bean>
</beans>
