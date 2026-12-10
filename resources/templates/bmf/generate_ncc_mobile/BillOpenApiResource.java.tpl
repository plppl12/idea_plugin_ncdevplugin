import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.parser.Feature;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.ws.rs.Consumes;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import nc.bs.framework.common.InvocationInfoProxy;
import nc.pub.billcode.itf.IBillcodeManage;
import nc.itf.uap.pf.IPFBusiAction;
import nc.md.persist.framework.MDPersistenceService;
import nc.vo.pub.AggregatedValueObject;
import nc.vo.pub.BusinessException;
import nc.vo.pub.CircularlyAccessibleValueObject;
import nc.vo.pub.SuperVO;
import nc.vo.pub.VOStatus;
import nccloud.api.rest.utils.ResultMessageUtil;
import nccloud.framework.service.ServiceLocator;
import nccloud.web.action.DataPermissionAction;
import nccloud.ws.rest.resource.AbstractNCCRestResource;
import org.json.JSONString;

@Path("[(${module})]/[(${appCode})]")
@Consumes("application/json")
@Produces("application/json")
public final class [(${type})] extends AbstractNCCRestResource {
    private static final String BILL_TYPE = "[(${billType})]";
    private static final String[] HEAD_FIELDS = new String[]{[# th:each="field : ${headFields}"][(${field})], [/]};

    @Override
    public String getModule() {
        return "[(${module})]";
    }

    @POST
    @Path("query")
    public JSONString query(JSONString request) {
        try {
            Input input = read(request);
            [(${billClass})] bill = readBill(input.pk);
            permission("query", bill.getParentVO());
            return ResultMessageUtil.toJSONUnTranslate(bill, BILL_TYPE);
        } catch (BusinessException error) {
            return ResultMessageUtil.exceptionToJSON(error);
        }
    }

    @POST
    @Path("save")
    public JSONString save(JSONString request) {
        try {
            Input input = read(request);
            boolean insert = input.pk == null || input.pk.trim().isEmpty();
            [(${billClass})] bill = insert ? new [(${billClass})]() : readBill(input.pk);
            [(${headClass})] head;
            if (insert) {
                head = new [(${headClass})]();
                bill.setParentVO(head);
            } else {
                head = ([(${headClass})]) bill.getParentVO();
                checkTimestamp(head, input.ts);
                permission("edit", head);
            }
            applyFields(head, [(${headClass})].class, input.head, HEAD_FIELDS);
[# th:if="${group}"]
            head.setAttributeValue("pk_group", currentGroup());
[/]
            head.setStatus(insert ? VOStatus.NEW : VOStatus.UPDATED);
            permission(insert ? "add" : "edit", head);
            mergeChildren(bill, input.rows);
[# th:if="${codeRule}"]
            Object result = saveWithNumbering(bill, value -> process("SAVEBASE", value));
[/]
[# th:unless="${codeRule}"]
            Object result = process("SAVEBASE", bill);
[/]
            return ResultMessageUtil.toJSONUnTranslate(result, BILL_TYPE);
        } catch (BusinessException error) {
            return ResultMessageUtil.exceptionToJSON(error);
        }
    }

    @POST
    @Path("delete")
    public JSONString delete(JSONString request) {
        try {
            Input input = read(request);
            [(${billClass})] bill = readBill(input.pk);
            checkTimestamp(bill.getParentVO(), input.ts);
            permission("delete", bill.getParentVO());
            process("DELETE", bill);
            return ResultMessageUtil.toJSON(Boolean.TRUE);
        } catch (BusinessException error) {
            return ResultMessageUtil.exceptionToJSON(error);
        }
    }

    private static Input read(JSONString request) throws BusinessException {
        InvocationInfoProxy context = InvocationInfoProxy.getInstance();
        if (context.getUserId() == null || context.getUserId().trim().isEmpty()) {
            throw new BusinessException("无法确认 OpenAPI 调用人");
        }
        Input input;
        try {
            input = request == null ? null : JSON.parseObject(request.toJSONString(), Input.class,
                    Feature.DisableSpecialKeyDetect);
        } catch (com.alibaba.fastjson.JSONException error) {
            throw new BusinessException("无效的单据请求", error);
        }
        if (input == null) {
            throw new BusinessException("请提供单据请求参数");
        }
        return input;
    }

    private static [(${billClass})] readBill(String pk) throws BusinessException {
        if (pk == null || pk.trim().isEmpty()) {
            throw new BusinessException("请提供单据主键");
        }
        [(${billClass})] bill = MDPersistenceService.lookupPersistenceQueryService().queryBillOfVOByPK([(${billClass})].class, pk, true);
        if (bill == null || bill.getParentVO() == null) {
            throw new BusinessException("单据不存在");
        }
[# th:if="${group}"]
        if (!currentGroup().equals(bill.getParentVO().getAttributeValue("pk_group"))) {
            throw new BusinessException("单据不属于当前集团");
        }
[/]
        return bill;
    }

[# th:if="${group}"]
    private static String currentGroup() throws BusinessException {
        String group = InvocationInfoProxy.getInstance().getGroupId();
        if (group == null || group.trim().isEmpty()) {
            throw new BusinessException("无法确认 OpenAPI 调用集团");
        }
        return group;
    }
[/]

    private static void checkTimestamp(CircularlyAccessibleValueObject head, String timestamp) throws BusinessException {
        if (timestamp == null || !timestamp.equals(String.valueOf(head.getAttributeValue("ts")))) {
            throw new BusinessException("单据已变化，请查询最新时间戳");
        }
    }

    private static void permission(String operation, CircularlyAccessibleValueObject head) throws BusinessException {
        DataPermissionAction action = new DataPermissionAction();
        action.dealValidationException(action.checkDataPermission("[(${appCode})]", operation, operation, new Object[]{head}));
    }

    @FunctionalInterface
    private interface SaveOperation {
        Object save(AggregatedValueObject bill) throws BusinessException;
    }

    private static Object saveWithNumbering(AggregatedValueObject bill, SaveOperation operation)
            throws BusinessException {
        CircularlyAccessibleValueObject head = bill.getParentVO();
        String field = [(${codeField})];
        String pk = head.getPrimaryKey();
        Object currentCode = head.getAttributeValue(field);
        if ((pk != null && !pk.trim().isEmpty()) || (currentCode != null && !currentCode.toString().trim().isEmpty())) {
            return operation.save(bill);
        }
        String group = InvocationInfoProxy.getInstance().getGroupId();
        if (group == null || group.trim().isEmpty()) {
            throw new BusinessException("取号前需要确定当前集团");
        }
        String org = group;
[# th:if="${codeOrg}"]
        Object billOrg = head.getAttributeValue("pk_org");
        if (billOrg != null && !billOrg.toString().trim().isEmpty()) {
            org = billOrg.toString();
        }
[/]
        IBillcodeManage manager = ServiceLocator.find(IBillcodeManage.class);
        Object result;
        try {
            String code = manager.getBillCode_RequiresNew([(${codeRuleName})], group, org, bill);
            if (code == null || code.trim().isEmpty()) {
                throw new BusinessException("编码规则未返回编号");
            }
            head.setAttributeValue(field, code);
            result = operation.save(bill);
        } catch (BusinessException | RuntimeException error) {
            head.setAttributeValue(field, currentCode);
            try {
                manager.commitWhileFailed();
            } catch (BusinessException cleanup) {
                error.addSuppressed(cleanup);
            }
            throw error;
        }
        manager.commitWhileSuccess();
        return result;
    }

    private static Object process(String action, AggregatedValueObject bill) throws BusinessException {
        return ServiceLocator.find(IPFBusiAction.class).processAction(action, BILL_TYPE, null, bill, null, new HashMap<>());
    }

    private static <T extends SuperVO> void applyFields(T target, Class<T> type, Map<String, Object> values, String[] fields)
            throws BusinessException {
        if (values == null || values.isEmpty()) {
            return;
        }
        Map<String, Object> known = new LinkedHashMap<>();
        for (String field : fields) {
            if (values.containsKey(field)) {
                known.put(field, values.get(field));
            }
        }
        if (known.size() != values.size()) {
            throw new BusinessException("请求含有不可写入的单据字段");
        }
        T parsed;
        try {
            parsed = JSON.parseObject(JSON.toJSONString(known), type, Feature.DisableSpecialKeyDetect);
        } catch (com.alibaba.fastjson.JSONException error) {
            throw new BusinessException("单据字段类型错误", error);
        }
        for (String field : known.keySet()) {
            target.setAttributeValue(field, parsed.getAttributeValue(field));
        }
    }

    private static void mergeChildren(AggregatedValueObject bill, Map<String, List<Row>> areas) throws BusinessException {
        if (areas == null || areas.isEmpty()) {
            return;
        }
        Map<String, List<Row>> pending = new LinkedHashMap<>(areas);
        List<CircularlyAccessibleValueObject> all = new ArrayList<>();
        if (bill.getChildrenVO() != null) {
            Collections.addAll(all, bill.getChildrenVO());
        }
[# th:each="child : ${children}"]
        mergeArea(all, pending.remove([(${child.area})]), [(${child.className})].class, [(${child.className})]::new,
                new String[]{[# th:each="field : ${child.fields}"][(${field})], [/]});
[/]
        if (!pending.isEmpty()) {
            throw new BusinessException("请求包含未定义的子表区域");
        }
        bill.setChildrenVO(all.toArray(new CircularlyAccessibleValueObject[0]));
    }

    private static <T extends SuperVO> void mergeArea(List<CircularlyAccessibleValueObject> all, List<Row> changed, Class<T> type,
                                                     java.util.function.Supplier<T> empty, String[] fields) throws BusinessException {
        if (changed == null) {
            return;
        }
        Map<String, T> existing = new HashMap<>();
        for (CircularlyAccessibleValueObject row : all) {
            if (type.isInstance(row) && row.getPrimaryKey() != null) {
                existing.put(row.getPrimaryKey(), type.cast(row));
            }
        }
        for (Row entry : changed) {
            if (entry == null) {
                throw new BusinessException("子表行不能为空");
            }
            boolean insert = entry.pk == null || entry.pk.trim().isEmpty();
            T row = insert ? empty.get() : existing.remove(entry.pk);
            if (row == null) {
                throw new BusinessException("子表行重复或不属于当前单据");
            }
            applyFields(row, type, entry.values, fields);
            row.setStatus(insert ? VOStatus.NEW : VOStatus.UPDATED);
            if (insert) {
                all.add(row);
            }
        }
    }

    public static final class Input {
        public String pk;
        public String ts;
        public Map<String, Object> head;
        public Map<String, List<Row>> rows;
    }

    public static final class Row {
        public String pk;
        public Map<String, Object> values;
    }
}
