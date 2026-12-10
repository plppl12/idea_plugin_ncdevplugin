<?xml version="1.0" encoding="gbk"?>
<beans xmlns="http://www.springframework.org/schema/beans" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://www.springframework.org/schema/beans http://www.springframework.org/schema/beans/spring-beans.xsd">

	<bean id="general" class="nc.pubapp.pade.code.funnode.FunNodePara">
        <property name="moduleName" value="[(${moduleNameRel})]" />
	    <property name="bpfPath" value="test.bpf"/>
	    <property name="funcode" value="[(${funCode})]"/>
	    <property name="clientPackName" value="[(${clientPackName})]"/>
		[# th:if="${billDateFieldUp}"]
	    	<property name="dbilldDate" value="[(${billDateFieldUp})]"/>
		[/]
	    <property name="metaData" value="[(${metaDataFFileName})]"/>
	    <property name="xmlPath" value="[(${xmlPath})]"/>
	    <property name="metaDataType" value="[(${metaDataType})]" />
		<property name="funcregispath" value="[(${funcregispath})]" />
		<property name="quetempath" value="[(${quetempath})]" />
		<property name="printtempath" value="[(${printtempath})]" />
		<property name="systembasepath" value="[(${systembase})]" />
		<property name="extendSuffix" value="[(${extendSuffix})]"/>
		<property name="uif2ModelFilePath" value="[(${uif2ModelFilePath})]"/>
		<property name="busiCompName" value="[(${compName})]"/>
		<property name="metaDataId" value="[(${metaEntityId})]"/>
	</bean>

	<bean id="templet" class="nc.pubapp.pade.code.funnode.Templet">
		<property name="tempStyle" value="[(${billtemStyle})]" />
		<property name="nodeKey" value="" />
		<property name="templetPath" value="[(${billtempath})]" />
	</bean>
	
	<bean id="FilePackNameBean" class="nc.pubapp.pade.code.engine.FilePackNamePara">
		<property name="filePackNameList">
			 <list>
				  <value>[(${clientPackName})].action.[(${entityName})]AddLineAction.java</value>
				  <value>[(${clientPackName})].handler.BodyAfterEditHandler.java</value>
				  <value>[(${clientPackName})].handler.BodyBeforeEditHandler.java</value>
			 </list>
		</property>
	</bean>

</beans>