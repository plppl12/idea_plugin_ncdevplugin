/*[- NC65 查询服务。主子表先查主表，再按主键加载聚合单据。
-]*/package [(${packageName})];

public class [(${implementationName})] implements [(${service})] {
    @Override
    public [(${resultType})][] [(${queryMethod})]([(${scheme})] scheme) throws nc.vo.pub.BusinessException {
        if (scheme == null) throw new nc.vo.pub.BusinessException("请选择查询方案");
[# th:if="${aggregate}"]        [(${vo})][] heads = new nc.impl.pubapp.pattern.data.vo.SchemeVOQuery<[(${vo})]>([(${vo})].class).query(scheme, null);
        java.util.List<[(${resultType})]> bills = new java.util.ArrayList<[(${resultType})]>();
        for ([(${vo})] head : heads) {
            [(${resultType})] bill = nc.md.persist.framework.MDPersistenceService.lookupPersistenceQueryService()
                    .queryBillOfVOByPK([(${resultType})].class, head.getPrimaryKey(), false);
            if (bill != null) bills.add(bill);
        }
        return bills.toArray(new [(${resultType})][0]);
[/][# th:unless="${aggregate}"]        return new nc.impl.pubapp.pattern.data.vo.SchemeVOQuery<[(${vo})]>([(${vo})].class).query(scheme, null);
[/]    }
[# th:if="${maintain}"]
    @Override
    public [(${resultType})] [(${saveMethod})]([(${resultType})] value) throws nc.vo.pub.BusinessException {
        if (value == null) {
            throw new nc.vo.pub.BusinessException("单据不能为空");
        }
        try {
            [(${vo})] head = [# th:if="${aggregate}"]value.getParentVO()[/][# th:unless="${aggregate}"]value[/];
            String pk = head.getPrimaryKey();
            if (pk != null && !pk.isEmpty()) {
                [(${resultType})] current = read(pk);
                requireFree([# th:if="${aggregate}"]current.getParentVO()[/][# th:unless="${aggregate}"]current[/]);
                [(${vo})] persisted = [# th:if="${aggregate}"]current.getParentVO()[/][# th:unless="${aggregate}"]current[/];
                Object headTs = head.getAttributeValue("ts");
                Object persistedTs = persisted.getAttributeValue("ts");
                if (!(headTs == null ? persistedTs == null : headTs.equals(persistedTs))) {
                    throw new nc.vo.pub.BusinessException("数据已变更，请重新查询");
                }
            }
            [# th:if="${hasNumberRule}"]nc.pub.billcode.itf.IBillcodeManage numbering = null;
            if (pk == null || pk.isEmpty()) {
                numbering = nc.bs.framework.common.NCLocator.getInstance().lookup(nc.pub.billcode.itf.IBillcodeManage.class);
                Object groupValue = head.getAttributeValue("pk_group");
                Object orgValue = head.getAttributeValue("pk_org");
                String groupCode = groupValue == null ? "GLOBLE00000000000000" : groupValue.toString();
                String orgCode = orgValue == null ? "~" : orgValue.toString();
                String code = numbering.getBillCode_RequiresNew([(${numberRule})], groupCode, orgCode, head);
                head.setAttributeValue([(${numberField})], code);
            }
            try {
    [/]        String saved = nc.md.persist.framework.MDPersistenceService.lookupPersistenceService().saveBill(value);
                [(${resultType})] result = read(saved == null || saved.isEmpty() ? head.getPrimaryKey() : saved);
[# th:if="${hasNumberRule}"]                if (numbering != null) {
                    numbering.commitWhileSuccess();
                }
[/]                return result;
[# th:if="${hasNumberRule}"]            } catch (Exception failure) {
                if (numbering != null) {
                    try {
                        numbering.commitWhileFailed();
                    } catch (Exception rollback) {
                        // JDK6 无 Throwable.addSuppressed，回滚失败只记录不覆盖主异常。
                    }
                }
                throw failure;
            }
[/]
        } catch (nc.vo.pub.BusinessException error) {
            throw error;
        } catch (Exception error) {
            throw new nc.vo.pub.BusinessException("保存失败：" + error.getMessage(), error);
        }
    }

    @Override
    public void [(${deleteMethod})](String pk) throws nc.vo.pub.BusinessException {
        try {
            [(${resultType})] current = read(pk);
            requireFree([# th:if="${aggregate}"]current.getParentVO()[/][# th:unless="${aggregate}"]current[/]);
            nc.md.persist.framework.MDPersistenceService.lookupPersistenceService().deleteBill(current);
        } catch (nc.vo.pub.BusinessException error) {
            throw error;
        } catch (Exception error) {
            throw new nc.vo.pub.BusinessException("删除失败：" + error.getMessage(), error);
        }
    }

    private void requireFree([(${vo})] head) throws nc.vo.pub.BusinessException {
        for (String field : head.getAttributeNames()) {
            if ("fstatusflag".equals(field) || "billstatus".equals(field) || "vbillstatus".equals(field)) {
                Object value = head.getAttributeValue(field);
                String freeValue = "billstatus".equals(field) ? "0" : "-1";
                if (value != null && !freeValue.equals(value.toString())) {
                    throw new nc.vo.pub.BusinessException("当前单据不是自由态");
                }
            }
        }
    }
[/][# th:if="${maintain or workflow or related}"]
    private [(${resultType})] read(String pk) throws Exception {
        if (pk == null || pk.trim().isEmpty()) {
            throw new nc.vo.pub.BusinessException("缺少主键");
        }
        [(${resultType})] value = nc.md.persist.framework.MDPersistenceService.lookupPersistenceQueryService()
                .queryBillOfVOByPK([(${resultType})].class, pk, false);
        if (value == null) {
            throw new nc.vo.pub.BusinessException("目标记录不存在");
        }
        return value;
    }
[/][# th:if="${related}"]
    @Override
    public [(${resultType})] findByPrimaryKey(String pk) throws nc.vo.pub.BusinessException {
        try {
            return read(pk);
        } catch (nc.vo.pub.BusinessException error) {
            throw error;
        } catch (Exception error) {
            throw new nc.vo.pub.BusinessException("联查失败：" + error.getMessage(), error);
        }
    }
[/][# th:if="${workflow}"]
    @Override
    public void [(${workflowMethod})](String action, String pk) throws nc.vo.pub.BusinessException {
        if (!java.util.Arrays.asList("START", "RECALL", "APPROVE", "UNAPPROVE").contains(action)) {
            throw new nc.vo.pub.BusinessException("未知流程动作");
        }
        try {
            [# th:if="${aggregate}"]nc.vo.pub.AggregatedValueObject value = read(pk);
[/][# th:unless="${aggregate}"][(${vo})] head = read(pk);
            nc.vo.trade.pub.HYBillVO value = new nc.vo.trade.pub.HYBillVO();
            value.setParentVO(head);
[/]            nc.itf.uap.pf.IplatFormEntry entry = nc.bs.framework.common.NCLocator.getInstance()
                    .lookup(nc.itf.uap.pf.IplatFormEntry.class);
            entry.processAction(action, [(${billType})], null, value, null,
                    new java.util.HashMap<String, Object>());
        } catch (nc.vo.pub.BusinessException error) {
            throw error;
        } catch (Exception error) {
            throw new nc.vo.pub.BusinessException("流程处理失败：" + error.getMessage(), error);
        }
    }
[/]
}
