<?xml version="1.0" encoding="gbk"?>
<beans xmlns="http://www.springframework.org/schema/beans" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://www.springframework.org/schema/beans http://www.springframework.org/schema/beans/spring-beans.xsd">

	<bean id="general" class="nc.pubapp.pade.code.funnode.FunNodePara">
    	<property name="moduleName" value="[(${moduleNameRel})]" />
	    <property name="bpfPath" value="test.bpf"/>
	    <property name="funcode" value="[(${funCode})]"/>
	    <property name="clientPackName" value="[(${clientPackName})]"/>
	    <property name="metaData" value="[(${metaDataFFileName})]"/>
	    <property name="xmlPath" value="[(${xmlPath})]"/>
		<property name="metaDataType" value="[(${metaDataType})]" />
		<property name="treeType" value="[(${treeType})]" />
	    <property name="funcregispath" value="[(${funcregispath})]" />
	    <property name="quetempath" value="[(${quetempath})]" />
	    <property name="printtempath" value="[(${printtempath})]" />
	    <property name="systembasepath" value="[(${systembase})]" />
	    <property name="codeRule" value="[(${codeRule})]"/>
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

	<bean id="SerPropara" class="nc.pubapp.pade.code.funnode.ServiceProxyPara">
		[# th:if="${delItfPackName}"]
			<property name="delete">
				<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
					<property name="fullClassName" value="[(${delItfPackName})]" />
					<property name="itmClassName" value="[(${delItmClassName})]" />
					<property name="methodName" value="[(${delMethodName})]" />
				</bean>
			</property>
		[/]
		[# th:if="${addItfPackName}"]
			<property name="insert">
				<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
					<property name="fullClassName" value="[(${addItfPackName})]" />
					<property name="itmClassName" value="[(${addItmClassName})]" />
					<property name="methodName" value="[(${addMethodName})]" />
				</bean>
			</property>
		[/]
		[# th:if="${updateItfPackName}"]
			<property name="update">
				<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
					<property name="fullClassName" value="[(${updateItfPackName})]" />
					<property name="itmClassName" value="[(${updateItmClassName})]" />
					<property name="methodName" value="[(${updateMethodName})]" />
				</bean>
			</property>
		[/]
		[# th:if="${queryItfPackName}"]
			<property name="queryByQueryScheme">
				<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
					<property name="fullClassName" value="[(${queryItfPackName})]" />
					<property name="itmClassName" value="[(${queryItmClassName})]" />
					<property name="methodName" value="[(${queryMethodName})]" />
				</bean>
			</property>
		[/]
		[# th:if="${queryAllPkItfPackName}"]
			<property name="queryAllPk">
				<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
					<property name="fullClassName" value="[(${queryAllPkItfPackName})]" />
					<property name="itmClassName" value="[(${queryAllPkItmClassName})]" />
					<property name="methodName" value="[(${queryAllPkMethodName})]" />
				</bean>
			</property>
		[/]
		[# th:if="${queryBillByPkItfPackName}"]
			<property name="queryBillByPk">
				<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
					<property name="fullClassName" value="[(${queryBillByPkItfPackName})]" />
					<property name="itmClassName" value="[(${queryBillByPkItmClassName})]" />
					<property name="methodName" value="[(${queryBillByPKMethodName})]" />
				</bean>
			</property>
		[/]
	</bean>
	
	<bean id="FilePackNameBean" class="nc.pubapp.pade.code.engine.FilePackNamePara">
		<property name="filePackNameList">
	    	<list>
		       <value>[(${clientPackName})].ace.handler.AceAddHandler.java</value>
		       <value>[(${clientPackName})].ace.maintain.Ace[(${entityName})]DataManager.java</value>
		       <value>[(${clientPackName})].ace.maintain.Ace[(${entityName})]Service.java</value>
		    </list>
	    </property>
	</bean>

</beans>