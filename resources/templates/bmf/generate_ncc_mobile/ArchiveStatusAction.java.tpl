import com.alibaba.fastjson.JSON;
import nc.md.persist.framework.MDPersistenceService;
import nc.vo.pub.BusinessException;
import nccloud.framework.core.exception.ExceptionUtils;
import nccloud.framework.web.action.itf.ICommonAction;
import nccloud.framework.web.container.IRequest;
[# th:if="${group}"]
import nccloud.framework.web.container.SessionContext;
[/]
import nccloud.web.action.DataPermissionAction;

public final class [(${actionClass})] implements ICommonAction {
    private static final Class<[(${headClass})]> HEAD_CLASS = [(${headClass})].class;
    private static final int ENABLED = 2;
    private static final int DISABLED = 3;
    private static final String STATUS_FIELD = "enablestate";

    @Override
    public Object doAction(IRequest request) {
        try {
            Input input = JSON.parseObject(request.read(), Input.class);
            if (input == null || input.pk == null || input.ts == null) {
                throw new BusinessException("请选择一条已保存的档案");
            }
            updateStatus(input);
            return Boolean.TRUE;
        } catch (Exception error) {
            ExceptionUtils.wrapException(error);
            return null;
        }
    }

    private void updateStatus(Input input) throws BusinessException {
        [(${headClass})] row = MDPersistenceService.lookupPersistenceQueryService().queryBillOfVOByPK(HEAD_CLASS, input.pk, true);
        if (row == null || !input.ts.equals(String.valueOf(row.getAttributeValue("ts")))) {
            throw new BusinessException("该档案已被修改或删除，请刷新后重试");
        }
[# th:if="${group}"]
        String group = SessionContext.getInstance().getClientInfo().getPk_group();
        if (group == null || !group.equals(row.getAttributeValue("pk_group"))) {
            throw new BusinessException("该档案不属于当前集团");
        }
[/]
        String operation = "[(${enable ? 'enable' : 'disable'})]";
        DataPermissionAction permissions = new DataPermissionAction();
        permissions.dealValidationException(permissions.checkDataPermission("[(${appCode})]", operation, operation,
                new Object[]{row}));
[# th:if="${tree and enable}"]
        Object parentKey = row.getAttributeValue("[(${parentField})]");
        if (parentKey != null && !"~".equals(parentKey) && !"root".equals(parentKey) && !"".equals(parentKey)) {
            [(${headClass})] parent = MDPersistenceService.lookupPersistenceQueryService()
                    .queryBillOfVOByPK(HEAD_CLASS, parentKey.toString(), true);
            if (parent == null || !Integer.valueOf(ENABLED).equals(parent.getAttributeValue(STATUS_FIELD))) {
                throw new BusinessException("启用档案前请先启用上级档案");
            }
        }
[/]
[# th:if="${tree and !enable}"]
        String where = "COALESCE(dr, 0) = 0 AND [(${parentColumn})] = " + literal(input.pk)
                + " AND [(${statusColumn})] = " + ENABLED;
[# th:if="${group}"]
        where += " AND [(${groupColumn})] = " + literal(group);
[/]
        if (!MDPersistenceService.lookupPersistenceQueryService()
                .queryBusiVOByCond(HEAD_CLASS, null, where, true, false, null).isEmpty()) {
            throw new BusinessException("存在已启用的下级档案，请先停用下级档案");
        }
[/]
        row.setAttributeValue(STATUS_FIELD, [(${enable ? 'ENABLED' : 'DISABLED'})]);
        MDPersistenceService.lookupPersistenceService().updateBillWithAttrs(new Object[]{row}, new String[]{STATUS_FIELD});
    }

[# th:if="${tree and !enable}"]
    private static String literal(String key) {
        return "'" + key.replace("'", "''") + "'";
    }
[/]
    public static final class Input {
        public String pk;
        public String ts;
    }
}
