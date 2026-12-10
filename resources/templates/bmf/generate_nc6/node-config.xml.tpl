/*[- NC65 UIF2 Spring 配置，用发布计划生成的单据和查询模板 ID 装配客户端。
-]*/<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE beans PUBLIC "-//SPRING//DTD BEAN//EN" "http://www.springframework.org/dtd/spring-beans.dtd">
<beans>
    <bean id="billTemplateId" class="java.lang.String">
        <constructor-arg value="[(${billId})]"/>
    </bean>
    <bean id="queryTemplate" class="nc.vo.querytemplate.TemplateInfo">
        <property name="templateId" value="[(${queryId})]"/>
        <property name="nodekey" value="qt"/>
        <property name="dataPowerCtrl" value="true"/>
    </bean>
    <bean id="editHandlers" class="[(${handlers})]"/>
</beans>
