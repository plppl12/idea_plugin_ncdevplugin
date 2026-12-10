<?xml version="1.0" encoding="UTF-8"?>
<beans xmlns="http://www.springframework.org/schema/beans" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://www.springframework.org/schema/beans http://www.springframework.org/schema/beans/spring-beans.xsd">

	<bean id="general" class="nc.pubapp.pade.code.service.Service">
	    <property name="billType" value="[(${billtype})]"/>
	    <property name="servBsPackName" value="[(${servBsPackName})]"/>
	    <property name="servImplPackName" value="[(${servImplPackName})]"/>
	    <property name="metaData" value="[(${metaDataFFileName})]"/>
	    <property name="approveChecked" value="[(${approveChecked})]"/>
	    <property name="metaDataType" value="[(${metaDataType})]" />
	    <property name="compName" value="[(${compName})]" />
	    <property name="billtypepath" value="[(${billtypepath})]" />
	    <property name="billactpath" value="[(${billactpath})]" />
	    <property name="billbusipath" value="[(${billbusipath})]" />
	    <property name="billcoderulepath" value="[(${billcoderulepath})]" />
	    <property name="ncbrpath" value="[(${ncbrpath})]" />
	    <property name="scriptChecked" value="[(${scriptChecked})]"/>
	    <property name="pageChecked" value="[(${pageChecked})]"/>
	    <property name="iduChecked" value="[(${iduChecked})]"/>
	    <property name="itfFullClassName" value="[(${itfFullClassName})]"/>
	    <property name="implFullClassName" value="[(${implFullClassName})]"/>
	    <property name="itfPackageName" value="[(${itfPackageName})]"/>
	    <property name="itfClassName" value="[(${itfClassName})]"/>
	    <property name="isbodyAddLine" value="[(${isbodyAddLineAction})]"/>
	    <property name="isbodyInsertLine" value="[(${isbodyInsertLineAction})]"/>
	    <property name="isbodyDelLine" value="[(${isbodyDelLineAction})]"/>
	    <property name="isbodyCopyLine" value="[(${isbodyCopyLineAction})]"/>
	    <property name="isbodyPasteLie" value="[(${isbodyPasteLineAction})]"/>
	</bean>

	<bean id="implClassPara" class="nc.pubapp.pade.code.service.ImplClassPara">
	</bean>

	<bean id="SerPropara" class="nc.pubapp.pade.code.funnode.ServiceProxyPara">
		[# th:if="${delItfPackName}"]
		<property name="delete">
			<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
			<property name="fullClassName" value="[(${delItfPackName})]" />
			<property name="itmClassName" value="[(${delItmClassName})]" />
			<property name="methodName" value="[(${delMethodName})]" />
			<property name="implFullClassName" value="[(${delImplClass})]" />
			</bean>
		</property>
		[/]
		[# th:if="${addItfPackName}"]
		<property name="insert">
			<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
				<property name="fullClassName" value="[(${addItfPackName})]" />
				<property name="itmClassName" value="[(${addItmClassName})]" />
				<property name="methodName" value="[(${addMethodName})]" />
				<property name="implFullClassName" value="[(${addImplClass})]" />
			</bean>
		</property>
		[/]
		[# th:if="${updateItfPackName}"]
		<property name="update">
			<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
				<property name="fullClassName" value="[(${updateItfPackName})]" />
				<property name="itmClassName" value="[(${updateItmClassName})]" />
				<property name="methodName" value="[(${updateMethodName})]" />
				<property name="implFullClassName" value="[(${updateImplClass})]" />
			</bean>
		</property>
		[/]
		[# th:if="${saveItefPackName}"]
		<property name="save">
			<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
				<property name="fullClassName" value="[(${saveItefPackName})]" />
				<property name="itmClassName" value="[(${saveItefClassName})]" />
				<property name="methodName" value="[(${saveMethodName})]" />
				<property name="implFullClassName" value="[(${saveImplClass})]" />
			</bean>
		</property>
		[/]
		[# th:if="${unsaveItefPackName}"]
		<property name="unsave">
			<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
				<property name="fullClassName" value="[(${unsaveItefPackName})]" />
				<property name="itmClassName" value="[(${unsaveItefClassName})]" />
				<property name="methodName" value="[(${unsaveMethodName})]" />
				<property name="implFullClassName" value="[(${unsaveImplClass})]" />
			</bean>
		</property>
		[/]
		[# th:if="${approveItefPackName}"]
		<property name="approve">
			<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
				<property name="fullClassName" value="[(${approveItefPackName})]" />
				<property name="itmClassName" value="[(${approveItefClassName})]" />
				<property name="methodName" value="[(${approveMethodName})]" />
				<property name="implFullClassName" value="[(${approveImplClass})]" />
			</bean>
		</property>
		[/]
		[# th:if="${unapproveItefPackName}"]
		<property name="unapprove">
			<bean class="nc.pubapp.pade.code.funnode.ServiceProxyItemPara">
				<property name="fullClassName" value="[(${unapproveItefPackName})]" />
				<property name="itmClassName" value="[(${unapproveItefClassName})]" />
				<property name="methodName" value="[(${unapproveMethodName})]" />
				<property name="implFullClassName" value="[(${unapproveImplClass})]" />
			</bean>
		</property>
		[/]
	</bean>

<bean id="Service" class="nc.pubapp.pade.designer.service.model.ServiceDiagram">
	    <property name="serviceFlowList">
	        <list>
	[# th:if="${approveChecked}"]
	            <bean class="nc.pubapp.pade.designer.service.model.ServiceFlow">
	                <property name="entry">
	                    <bean class="nc.pubapp.pade.designer.service.model.EntryElement">
	                        <property name="className" value="nc.bs.pub.action.N_[(${billtype})]_APPROVE"/>
	                        <property name="billType" value="[(${billtype})]"/>
	                        <property name="beforeRules">
	                        		    <list>
	                        		    	    <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                        		    	        <property name="className" value="nc.bs.pubapp.pub.rule.ApproveStatusCheckRule"/>
	                        		    	        <property name="description" value="单据状态审批校验规则"/>
	                        		    	        <property name="properties">
	                        		    	            <list>
	                        		    	                <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                </bean>
	                        		    	            </list>
	                        		    	        </property>
	                        		    	    </bean>
	                        		    </list>
	                        </property>
	                        <property name="bpList">
	                            <list>
	                                <bean class="nc.pubapp.pade.designer.service.model.BPElement">
	                                    <property name="className" value="[(${servBsPackName})].ace.bp.Ace[(${entityName})]ApproveBP"/>
	                                	    <property name="servBsPackName" value="[(${servBsPackName})]"/>
	                                	    <property name="entityName" value="[(${entityName})]"/>
	                                </bean>
	                            </list>
	                        </property>
	                    </bean>
	                </property>
	            </bean>
	[/]
	
	
	            <bean class="nc.pubapp.pade.designer.service.model.ServiceFlow">
	                <property name="entry">
	                    <bean class="nc.pubapp.pade.designer.service.model.EntryElement">
[# th:if="${scriptChecked}"]
	                        <property name="className" value="nc.bs.pub.action.N_[(${billtype})]_DELETE"/>
			[/]
			                        <property name="billType" value="[(${billtype})]"/>
	                        <property name="bpList">
	                            <list>
	                                <bean class="nc.pubapp.pade.designer.service.model.BPElement">
	                                    <property name="className" value="[(${servBsPackName})].ace.bp.Ace[(${entityName})]DeleteBP"/>
	                                    <property name="servBsPackName" value="[(${servBsPackName})]"/>
	                                	    <property name="entityName" value="[(${entityName})]"/>
		[# th:if="${approveChecked}"]
	                                	    <property name="afterRules">
	                                	        <list>
	                                	            <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.ReturnBillCodeRule"/>
	                        		    	                    <property name="description" value="单据号返回校验规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="cbilltype"/>
	                        		    	                                <property name="pValue" value="[(${billtype})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="codeItem"/>
	                        		    	                                <property name="pValue" value="[(${vbillcode})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="groupItem"/>
	                        		    	                                <property name="pValue" value="pk_group"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="orgItem"/>
	                        		    	                                <property name="pValue" value="pk_org"/>
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	                                	        </list>
	                                	    </property>
	                                	    <property name="beforeRules">
	                                	        <list>
	                                	            <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.BillDeleteStatusCheckRule"/>
	                        		    	                    <property name="description" value="单据删除前状态校验规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	                                	        </list>
	                                	    </property>
					[/]
	                                </bean>
	                            </list>
	                        </property>
	                    </bean>
	                </property>
	            </bean>
	            
	            
	[# th:if="${approveChecked}"]
	            <bean class="nc.pubapp.pade.designer.service.model.ServiceFlow">
	                <property name="entry">
	                    <bean class="nc.pubapp.pade.designer.service.model.EntryElement">
	                        <property name="className" value="nc.bs.pub.action.N_[(${billtype})]_SAVE"/>
	                        <property name="billType" value="[(${billtype})]"/>
	                        <property name="beforeRules">
	                        		    <list>
	                        		        <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                        		    	        <property name="className" value="nc.bs.pubapp.pub.rule.CommitStatusCheckRule"/>
	                        		    	        <property name="description" value="单据提交时状态校验规则"/>
	                        		    	        <property name="properties">
	                        		    	            <list>
	                        		    	                <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                </bean>
	                        		    	            </list>
	                        		    	        </property>
	                        		    	    </bean>
	                        		    </list>
	                        </property>
	                        <property name="bpList">
	                            <list>
	                                <bean class="nc.pubapp.pade.designer.service.model.BPElement">
	                                    <property name="className" value="[(${servBsPackName})].ace.bp.Ace[(${entityName})]SendApproveBP"/>
	                                    <property name="servBsPackName" value="[(${servBsPackName})]"/>
	                                	    <property name="entityName" value="[(${entityName})]"/>
	                                </bean>
	                            </list>
	                        </property>
	                    </bean>
	                </property>
	            </bean>
	            
	            
	            <bean class="nc.pubapp.pade.designer.service.model.ServiceFlow">
	                <property name="entry">
	                    <bean class="nc.pubapp.pade.designer.service.model.EntryElement">
	                        <property name="className" value="nc.bs.pub.action.N_[(${billtype})]_UNAPPROVE"/>
	                        <property name="billType" value="[(${billtype})]"/>
	                        <property name="beforeRules">
	                        		    <list>
	                        		        <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                        		    	        <property name="className" value="nc.bs.pubapp.pub.rule.UnapproveStatusCheckRule"/>
	                        		    	        <property name="description" value="单据弃审状态校验规则"/>
	                        		    	        <property name="properties">
	                        		    	            <list>
	                        		    	                <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                </bean>
	                        		    	            </list>
	                        		    	        </property>
	                        		    	    </bean>
	                        		    </list>
	                        </property>
	                        <property name="bpList">
	                            <list>
	                                <bean class="nc.pubapp.pade.designer.service.model.BPElement">
	                                    <property name="className" value="[(${servBsPackName})].ace.bp.Ace[(${entityName})]UnApproveBP"/>
	                                    <property name="servBsPackName" value="[(${servBsPackName})]"/>
	                                	    <property name="entityName" value="[(${entityName})]"/>
	                                </bean>
	                            </list>
	                        </property>
	                    </bean>
	                </property>
	            </bean>
	            
	            <bean class="nc.pubapp.pade.designer.service.model.ServiceFlow">
	                <property name="entry">
	                    <bean class="nc.pubapp.pade.designer.service.model.EntryElement">
	                        <property name="className" value="nc.bs.pub.action.N_[(${billtype})]_UNSAVEBILL"/>
	                        <property name="billType" value="[(${billtype})]"/>
	                        <property name="beforeRules">
	                        		    <list>
	                        		        <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                        		    	        <property name="className" value="nc.bs.pubapp.pub.rule.UncommitStatusCheckRule"/>
	                        		    	        <property name="description" value="单据收回状态校验规则"/>
	                        		    	        <property name="properties">
	                        		    	            <list>
	                        		    	                <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                </bean>
	                        		    	            </list>
	                        		    	        </property>
	                        		    	    </bean>
	                        		    </list>
	                        </property>
	                        <property name="bpList">
	                            <list>
	                                <bean class="nc.pubapp.pade.designer.service.model.BPElement">
	                                    <property name="className" value="[(${servBsPackName})].ace.bp.Ace[(${entityName})]UnSendApproveBP"/>
	                                    <property name="servBsPackName" value="[(${servBsPackName})]"/>
	                                	    <property name="entityName" value="[(${entityName})]"/>
	                                </bean>
	                            </list>
	                        </property>
	                    </bean>
	                </property>
	            </bean>
			[/]
			
			            <bean class="nc.pubapp.pade.designer.service.model.ServiceFlow">
	                <property name="entry">
	                    <bean class="nc.pubapp.pade.designer.service.model.EntryElement">
[# th:if="${scriptChecked}"]
	                        <property name="className" value="nc.bs.pub.action.N_[(${billtype})]_SAVEBASE"/>
	[/]
	                        <property name="billType" value="[(${billtype})]"/>
	                        <property name="bpList">
	                            <list>
	                                <bean class="nc.pubapp.pade.designer.service.model.BPElement">
	                                    <property name="className" value="[(${servBsPackName})].ace.bp.Ace[(${entityName})]InsertBP"/>
	                                    <property name="servBsPackName" value="[(${servBsPackName})]"/>
	                                	    <property name="entityName" value="[(${entityName})]"/>
	                                	    <property name="afterRules">
	                                	        <list>
	                                	            <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	[# th:if="${approveChecked}"]
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.BillCodeCheckRule"/>
				[/]
	                        		    	                    <property name="description" value="单据号唯一性校验规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="cbilltype"/>
	                        		    	                                <property name="pValue" value="[(${billtype})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="codeItem"/>
	                        		    	                                <property name="pValue" value="[(${vbillcode})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="groupItem"/>
	                        		    	                                <property name="pValue" value="pk_group"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="orgItem"/>
	                        		    	                                <property name="pValue" value="pk_org"/>
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	                                	        </list>
	                                	    </property>
	                                	    <property name="beforeRules">
	                                	        <list>
	                                	            <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.FillInsertDataRule"/>
	                        		    	                    <property name="description" value="单据新增前设置默认值规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	                        		    	                <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.CreateBillCodeRule"/>
	                        		    	                    <property name="description" value="单据号唯一性校验规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="cbilltype"/>
	                        		    	                                <property name="pValue" value="[(${billtype})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="codeItem"/>
	                        		    	                                <property name="pValue" value="[(${vbillcode})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="groupItem"/>
	                        		    	                                <property name="pValue" value="pk_group"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="orgItem"/>
	                        		    	                                <property name="pValue" value="pk_org"/>
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	                        		    	                <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.FieldLengthCheckRule"/>
	                        		    	                    <property name="description" value="主子表VO各个字段的长度规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	                        		    	                <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.CheckNotNullRule"/>
	                        		    	                    <property name="description" value="单据是否存在标题规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	[# th:if="${cmaterialvid}"]
	                                	            <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.impl.pubapp.bd.material.assistant.MarAssistantSaveRule"/>
	                        		    	                    <property name="description" value="物料字段是否为空规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="notNullValidate"/>
	                        		    	                                <property name="pValue" value="[(${cmaterialvid})]"/>
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
				[/]
	                                	        </list>
	                                	    </property>
	                                </bean>
	                                
	                                <bean class="nc.pubapp.pade.designer.service.model.BPElement">
	                                    <property name="className" value="[(${servBsPackName})].ace.bp.Ace[(${entityName})]UpdateBP"/>
	                                    <property name="servBsPackName" value="[(${servBsPackName})]"/>
	                                	    <property name="entityName" value="[(${entityName})]"/>
	                                	    <property name="afterRules">
	                                	        <list>
	                                	            <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	[# th:if="${approveChecked}"]
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.BillCodeCheckRule"/>
				[/]
	                        		    	                    <property name="description" value="单据号唯一性校验规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="cbilltype"/>
	                        		    	                                <property name="pValue" value="[(${billtype})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="codeItem"/>
	                        		    	                                <property name="pValue" value="[(${vbillcode})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="groupItem"/>
	                        		    	                                <property name="pValue" value="pk_group"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="orgItem"/>
	                        		    	                                <property name="pValue" value="pk_org"/>
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	                                	        </list>
	                                	    </property>
	                                	    <property name="beforeRules">
	                                	        <list>
	                        		    	                <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.FillUpdateDataRule"/>
	                        		    	                    <property name="description" value="设置修改时的审计信息规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	                        		    	                <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.UpdateBillCodeRule"/>
	                        		    	                    <property name="description" value="单据号更新规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="cbilltype"/>
	                        		    	                                <property name="pValue" value="[(${billtype})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="codeItem"/>
	                        		    	                                <property name="pValue" value="[(${vbillcode})]"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="groupItem"/>
	                        		    	                                <property name="pValue" value="pk_group"/>
	                        		    	                            </bean>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="orgItem"/>
	                        		    	                                <property name="pValue" value="pk_org"/>
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	                        		    	                <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.bs.pubapp.pub.rule.FieldLengthCheckRule"/>
	                        		    	                    <property name="description" value="主子表VO各个字段的长度规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
			[# th:if="${cmaterialvid}"]
	                                	            <bean class = "nc.pubapp.pade.designer.service.model.RuleElement">
	                                	                <property name="className" value="nc.impl.pubapp.bd.material.assistant.MarAssistantSaveRule"/>
	                        		    	                    <property name="description" value="物料字段是否为空规则"/>
	                        		    	                    <property name="properties">
	                        		    	                        <list>
	                        		    	                            <bean class="nc.pubapp.pade.designer.service.model.RuleProperty">
	                        		    	                                <property name="pName" value="notNullValidate"/>
	                        		    	                                <property name="pValue" value="[(${cmaterialvid})]"/>
	                        		    	                            </bean>
	                        		    	                        </list>
	                        		    	                    </property>
	                        		    	                </bean>
	[/]
	                                	        </list>
	                                	    </property>
	                                </bean>
	                            </list>
	                        </property>
	                    </bean>
	                </property>
	            </bean>
	        </list>
	    </property>
</bean>


<bean id="FilePackNameBean" class="nc.pubapp.pade.code.engine.FilePackNamePara">
    <property name="filePackNameList">
        <list>
		    <value>[(${servBsPackName})].plugin.bpplugin.[(${entityName})]PluginPoint.java</value>
    	    <value>nc.impl.pub.ace.Ace[(${entityName})]PubServiceImpl.java</value>
        </list>
  </property>
</bean>

</beans>