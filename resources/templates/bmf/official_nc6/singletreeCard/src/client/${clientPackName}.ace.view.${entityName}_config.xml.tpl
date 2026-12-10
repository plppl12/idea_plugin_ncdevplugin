<?xml version="1.0" encoding="UTF-8"?>
<beans xmlns="http://www.springframework.org/schema/beans"
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xsi:schemaLocation="http://www.springframework.org/schema/beans http://www.springframework.org/schema/beans/spring-beans.xsd">

	<!-- 环境变量 -->
	<bean id="context" class="nc.vo.uif2.LoginContext" />

	<!-- 应用服务类，负责进行模型操作的处理 -->
	<bean id="modelService"
		class="[(${clientPackName})].ace.maintain.Ace[(${entityName})]Service" />
		
	<!-- 数据模型管理器，主要负责各种方式的模型初始化     -->
	<bean id="modelDataManager" class="[(${clientPackName})].ace.maintain.Ace[(${entityName})]DataManager">
		<property name="model" ref="appModel" />
		<property name="service" ref="modelService" />
	</bean>

	<!-- 对象转换器工厂，由此获取操作对象的特征信息 -->
	<!-- 对于有元数据的VO，可以使用下面的配置 -->
	<bean id="boadatorfactory" class="nc.vo.bd.meta.BDObjectAdpaterFactory" />

	<!-- 模板容器，负责对模板的统一装载 -->
	<bean id="templateContainer" class="nc.ui.uif2.editor.TemplateContainer"
		init-method="load">
		<property name="context" ref="context" />
		<property name="nodeKeies">
        	<list>
        		<value>bt</value>
        	</list>
        </property>
	</bean>

		[# th:if="${treeType}=='CodeTree'"]
<bean id="defaultHierachicalData" class="nc.vo.bd.meta.DefaultHierachicalData">
		<property name="codeTree" value="true" />
		<property name="codeRule" value="[(${codeRule})]" />
	</bean>
			[/]

	<!-- 层次结构构造策略 -->
	<bean id="treeCreateStrategy" class="nc.vo.bd.meta.BDObjectTreeCreateStrategy">
		<property name="factory" ref="boadatorfactory" />
				[# th:if="${treeType}=='CodeTree'"]
		<property name="hierarchicalData" ref="defaultHierachicalData"/>
				[/]
		<property name="rootName" value="产品分类" />
	</bean>

	<!-- 层次应用模型 -->
	<bean id="appModel" class="nc.ui.pubapp.uif2app.model.HierachicalDataAppModel">
		<property name="service" ref="modelService" />
		<property name="treeCreateStrategy" ref="treeCreateStrategy" />
		<property name="businessObjectAdapterFactory" ref="boadatorfactory" />
		<property name="context" ref="context" />
	</bean>

	<!--树控件 -->
	<bean id="treePanel" class="nc.ui.uif2.components.TreePanel"
		init-method="initUI">
		<property name="model" ref="appModel" />
	</bean>

	<!-- 列表控件的取值策略 -->
	<bean id="componentValueManager" class="nc.ui.uif2.editor.value.BillCardPanelHeadVOValueAdapter">
		<property name="headVOName"
			value="[(${headVoClassFullName})]" />
	</bean>

	<!--卡控件 -->
	<bean id="billFormEditor" class="nc.ui.pubapp.uif2app.view.BillForm"
		init-method="initUI">
		<property name="model" ref="appModel" />
		<property name="templateContainer" ref="templateContainer" />
		<property name="componentValueManager" ref="componentValueManager" />
	</bean>
	
	<!-- 事件监听-->
	<bean id="appEventHandlerMediator" class="nc.ui.pubapp.uif2app.model.AppEventHandlerMediator">
		<property name="model" ref="appModel" />
		<property name="handlerGroup">
			<list>
				<!-- 新增事件 -->
				<bean class="nc.ui.pubapp.uif2app.event.EventHandlerGroup">
					<property name="event" value="nc.ui.pubapp.uif2app.event.billform.AddEvent"/>
					<property name="handler">
						<bean class="[(${clientPackName})].ace.handler.AceAddHandler"/>
					</property>
				</bean>
			</list>
		</property>
	</bean>
	
	<bean id="orgPanel" class="nc.ui.pubapp.uif2app.view.OrgPanel"
		init-method="initUI">
		<property name="model" ref="appModel" />
		<property name="dataManager" ref="modelDataManager" />
	</bean>

	<!-- 界面布局总装-->
	<bean id="container" class="nc.ui.uif2.TangramContainer"
		init-method="initUI">
		<property name="tangramLayoutRoot">
			<bean class="nc.ui.uif2.tangramlayout.node.VSNode">
				<property name="down">
					<bean class="nc.ui.uif2.tangramlayout.node.HSNode">
						<property name="left">
							<bean class="nc.ui.uif2.tangramlayout.node.CNode">
								<property name="component" ref="treePanel" />
							</bean>
						</property>
						<property name="right">
							<bean class="nc.ui.uif2.tangramlayout.node.CNode">
								<property name="component" ref="billFormEditor" />
							</bean>
						</property>
						<property name="dividerLocation" value="300" />
					</bean>
				</property>
				<property name="up">
					<bean class="nc.ui.uif2.tangramlayout.node.CNode">
						<property name="component" ref="orgPanel" />
					</bean>
				</property>
				<property name="dividerLocation" value="31" />
			</bean>
		</property>
		<property name="actions">
			<list>
				<ref bean="addAction" />
				<ref bean="editAction" />
				<ref bean="deleteAction" />
				<ref bean="separatorAction" />

				<ref bean="refreshAction" />
				<ref bean="separatorAction" />
			</list>
		</property>
		<property name="editActions">
			<list>
				<ref bean="saveAction" />
				<ref bean="cancelAction" />
			</list>
		</property>
		<property name="model" ref="appModel" />
	</bean>

	<!-- 节点关闭校验 -->
	<bean id="ClosingListener" class="nc.ui.pubapp.common.validateservice.ClosingCheck">
		<property name="model" ref="appModel" />
		<property name="saveAction" ref="saveAction" />
	</bean>
	
	<!-- 分隔按钮 -->
	<bean id="separatorAction" class="nc.funcnode.ui.action.SeparatorAction" />

	<bean id="addAction" class="nc.ui.pubapp.uif2app.actions.AddAction">
		<property name="model" ref="appModel" />
	</bean>

	<bean id="editAction" class="nc.ui.pubapp.uif2app.actions.EditAction">
		<property name="model" ref="appModel" />
	</bean>

	<bean id="deleteAction" class="nc.ui.pubapp.uif2app.actions.DeleteAction">
		<property name="model" ref="appModel" />
	</bean>

	<bean id="refreshAction" class="nc.ui.pubapp.uif2app.actions.RefreshAction">
		<property name="model" ref="appModel" />
		<property name="dataManager" ref="modelDataManager" />
	</bean>

	<bean id="saveAction" class="nc.ui.pubapp.uif2app.actions.SaveAction">
		<property name="model" ref="appModel" />
		<property name="editor" ref="billFormEditor" />
	</bean>

	<bean id="cancelAction" class="nc.ui.uif2.actions.CancelAction">
		<property name="model" ref="appModel" />
	</bean>
</beans>