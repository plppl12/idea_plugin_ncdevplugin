import com.alibaba.fastjson.JSON;
import java.util.Collections;
import java.util.Map;
import nc.vo.pub.BusinessException;
import nccloud.framework.core.exception.ExceptionUtils;
import nccloud.framework.web.action.itf.ICommonAction;
import nccloud.framework.web.container.IRequest;
import nccloud.framework.web.json.JsonFactory;
import nccloud.framework.web.ui.model.PageInfo;
import nccloud.framework.web.ui.pattern.extbillcard.ExtBillCard;
import nccloud.framework.web.ui.pattern.extbillcard.ExtBillCardOperator;
import nccloud.framework.web.ui.pattern.grid.GridOperator;
import nccloud.web.action.DataPermissionAction;

abstract class LegacyPageAction implements ICommonAction {
    @Override
    public final Object doAction(IRequest request) {
        try {
            Request input = JSON.parseObject(request.read(), Request.class);
            if (input == null) {
                throw new BusinessException("缺少页面请求参数");
            }
            return execute(input);
        } catch (Exception error) {
            ExceptionUtils.wrapException(error);
            return null;
        }
    }

    protected abstract Object execute(Request input) throws Exception;

    protected void checkDataPermission(String appCode, String operation, String button, Object[] rows)
            throws BusinessException {
        DataPermissionAction permissions = new DataPermissionAction();
        permissions.dealValidationException(permissions.checkDataPermission(appCode, operation, button, rows));
    }

    protected Object buildResult(Request input, boolean card, Map<String, Object> extras, Object... rows) {
        if (card) {
            return Collections.singletonMap("data", new ExtBillCardOperator(input.pageCode).toCard(rows[0]));
        }
        String area = input.tableId[0];
        return Collections.singletonMap("data",
                Collections.singletonMap(area, new GridOperator(input.pageCode, area).toGrid(rows)));
    }

    public static final class Request {
        public String pageCode;
        public String pk;
        public String treeNodePk;
        public String[] tableId;
        public PageInfo pageInfo;
        public Map<String, String> tsMap;
        public Map<String, Object> userJson;
        private ExtBillCard billCard;

        public void setBillCard(Map<String, Object> card) {
            billCard = JsonFactory.create().fromJson(JSON.toJSONString(card), ExtBillCard.class);
        }

        public ExtBillCard getBillCard() {
            return billCard;
        }

        public String getPageCode() {
            return pageCode;
        }

        public String getPk() {
            return pk;
        }

        public Map<String, String> getTsMap() {
            return tsMap;
        }

        public Map<String, Object> getUserJson() {
            return userJson;
        }

        public String getTreeNodePk() {
            return treeNodePk;
        }
    }
}
