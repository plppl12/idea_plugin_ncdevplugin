/*[- 节点专用流程脚本。维护动作经过生成的服务，流程状态使用 NC 的标准枚举。
-]*/package nc.bs.pub.action;

public class [(${type})] extends nc.bs.pub.compiler.AbstractCompiler2 {
    @Override
    public String getCodeRemark() {
        return "[(${action})]";
    }

    @Override
    public Object runComClass(nc.vo.pub.compiler.PfParameterVO parameters) throws nc.vo.pub.BusinessException {
        if (parameters == null) {
            throw new nc.vo.pub.BusinessException("缺少流程参数");
        }
        nc.vo.pub.AggregatedValueObject[] values = parameters.m_preValueVos;
        if (values == null && parameters.m_preValueVo != null) {
            values = new nc.vo.pub.AggregatedValueObject[]{parameters.m_preValueVo};
        }
        if (values == null || values.length == 0) {
            throw new nc.vo.pub.BusinessException("缺少流程单据");
        }
        try {
[# th:if="${serviceAction}"]            [(${service})] service = nc.bs.framework.common.NCLocator.getInstance().lookup([(${service})].class);
[/]            for (int index = 0; index < values.length; index++) {
                nc.vo.pub.AggregatedValueObject value = values[index];
[# th:if="${delete}"]                service.[(${deleteMethod})](value.getParentVO().getPrimaryKey());
[/][# th:if="${save}"][# th:if="${aggregate}"]                values[index] = service.[(${saveMethod})](([(${resultType})]) value);
[/][# th:unless="${aggregate}"]                value.setParentVO(service.[(${saveMethod})](([(${resultType})]) value.getParentVO()));
[/][/][# th:if="${statusAction}"]                nc.vo.pub.SuperVO head = (nc.vo.pub.SuperVO) value.getParentVO();
                Object nextStatus = nc.vo.pub.pf.BillStatusEnum.[(${status})].value();
[# th:if="${approve}"]                if (parameters.m_workFlow != null && parameters.m_workFlow.getApprovestatus() != null) {
                    nextStatus = parameters.m_workFlow.getApprovestatus();
                }
[/]                if (head.getAttributeValue([(${statusField})]) instanceof String) {
                    nextStatus = String.valueOf(nextStatus);
                }
                head.setAttributeValue([(${statusField})], nextStatus);
                new nc.bs.dao.BaseDAO().updateVO(head, new String[]{[(${statusField})]});
[/]            }
            parameters.m_preValueVos = values;
            parameters.m_preValueVo = values[0];
            return values;
        } catch (nc.vo.pub.BusinessException error) {
            throw error;
        } catch (Exception error) {
            throw new nc.vo.pub.BusinessException("流程脚本执行失败：" + error.getMessage(), error);
        }
    }
}
