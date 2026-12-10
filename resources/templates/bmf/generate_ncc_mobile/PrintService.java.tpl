package [(${packageName})];

import java.util.ArrayList;
import java.util.List;
import nc.md.persist.framework.MDPersistenceService;
import nc.ui.pub.print.IDataSource;
import nc.ui.pub.print.IMetaDataDataSource;
import nc.vo.pub.BusinessException;
import nc.vo.pub.AggregatedValueObject;
import nc.vo.pub.SuperVO;
import nccloud.framework.web.container.SessionContext;
import nccloud.pubitf.platform.print.AbstractPrintService;
import nccloud.pubitf.platform.print.IPrintInfo;
import nccloud.pubitf.platform.print.vo.PrintInfo;

public final class PrintService extends AbstractPrintService {
    @Override
    public IDataSource[] getDataSources(IPrintInfo info) {
        return new IDataSource[]{new BillDataSource(((PrintInfo) info).getIds())};
    }

    private static final class BillDataSource implements IMetaDataDataSource {
        private static final long serialVersionUID = 1L;
        private final String[] ids;

        BillDataSource(String[] ids) {
            this.ids = ids == null ? new String[0] : ids.clone();
        }

        @Override
        public Object[] getMDObjects() {
            List<Object> bills = new ArrayList<>();
            try {
                for (String id : ids) {
                    Object bill = MDPersistenceService.lookupPersistenceQueryService()
                            .queryBillOfVOByPK([(${cardClass})].class, id, true);
                    if (bill == null) {
                        continue;
                    }
[# th:if="${group}"]
                    SuperVO head = bill instanceof AggregatedValueObject
                            ? (SuperVO) ((AggregatedValueObject) bill).getParentVO() : (SuperVO) bill;
                    String group = SessionContext.getInstance().getClientInfo().getPk_group();
                    if (head == null || group == null || !group.equals(head.getAttributeValue("pk_group"))) {
                        throw new BusinessException("无法打印其他集团的单据");
                    }
[/]
                    bills.add(bill);
                }
            } catch (Exception error) {
                throw new IllegalStateException(error.getMessage(), error);
            }
            return bills.toArray();
        }

        @Override
        public String[] getItemValuesByExpress(String expression) {
            return null;
        }

        @Override
        public boolean isNumber(String expression) {
            return false;
        }

        @Override
        public String[] getDependentItemExpressByExpress(String expression) {
            return null;
        }

        @Override
        public String[] getAllDataItemExpress() {
            return null;
        }

        @Override
        public String[] getAllDataItemNames() {
            return null;
        }

        @Override
        public String getModuleName() {
            return "[(${module})]";
        }
    }
}
