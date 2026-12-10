<?xml version="1.0" encoding="gbk"?>
<beans xmlns="http://www.springframework.org/schema/beans" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://www.springframework.org/schema/beans http://www.springframework.org/schema/beans/spring-beans.xsd">

	<bean id="general" class="nc.pubapp.pade.code.service.Service">
		[# th:if="${billtype}"]
	    <property name="billType" value="[(${billtype})]"/>
		[/]
	    <property name="servBsPackName" value="[(${servBsPackName})]"/>
	    <property name="servImplPackName" value="[(${servImplPackName})]"/>
	    <property name="metaData" value="[(${metaDataFFileName})]"/>
		<property name="metaDataType" value="[(${metaDataType})]" />
		<property name="compName" value="[(${compName})]" />
		<property name="itfFullClassName" value="[(${itfFullClassName})]"/>
	    <property name="implFullClassName" value="[(${implFullClassName})]"/>
	    <property name="itfPackageName" value="[(${itfPackageName})]"/>
	    <property name="itfClassName" value="[(${itfClassName})]"/>
	</bean>

	<bean id="FilePackNameBean" class="nc.pubapp.pade.code.engine.FilePackNamePara">
	    <property name="filePackNameList">
	        <list>
			    <value>[(${servBsPackName})].bp.[(${entityName})]BP.java</value>
			    <value>[(${servBsPackName})].ace.rule.DataUniqueCheckRule.java</value>
			    <value>nc.impl.pub.ace.Ace[(${entityName})]PubServiceImpl.java</value>
	        </list>
    	</property>
	</bean>

	<bean id="Service" class="nc.pubapp.pade.designer.service.model.ServiceDiagram">
	</bean>

	<bean id="implClassPara" class="nc.pubapp.pade.code.service.ImplClassPara">
	</bean>

</beans>