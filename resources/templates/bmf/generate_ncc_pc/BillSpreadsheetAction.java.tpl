import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.parser.Feature;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import nc.md.persist.framework.MDPersistenceService;
import nc.vo.pub.BusinessException;
import nc.vo.pub.CircularlyAccessibleValueObject;
import nc.vo.pub.SuperVO;
import nc.vo.pub.VOStatus;
import nc.vo.pub.lang.UFBoolean;
import nc.vo.pub.lang.UFDate;
import nc.vo.pub.lang.UFDateTime;
import nc.vo.pub.lang.UFDouble;
import nccloud.framework.core.exception.ExceptionUtils;
import nccloud.framework.web.action.itf.ICommonAction;
import nccloud.framework.web.container.IRequest;
[# th:if="${group}"]
import nccloud.framework.web.container.SessionContext;
[/]
import nccloud.web.action.DataPermissionAction;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public final class BillSpreadsheetAction implements ICommonAction {
    private static final int MAX_ROWS = 2000;
    private static final int MAX_FILE = 8 * 1024 * 1024;
    private static final String LINK = "单据序号";
    private static final SheetSpec[] SPECS = {
[# th:each="sheet : ${sheets}"]
        new SheetSpec([(${sheet.name})], [(${sheet.type})].class, [(${sheet.type})]::new, new String[][]{
[# th:each="field : ${sheet.fields}"]
            {[(${field.name})], [(${field.type})]},
[/]
        }),
[/]
    };

    @Override
    public Object doAction(IRequest request) {
        try {
            Input input = JSON.parseObject(request.read(), Input.class, Feature.DisableSpecialKeyDetect);
            if (input == null || input.operation == null) {
                throw new BusinessException("请选择 Excel 操作");
            }
            switch (input.operation) {
                case "template":
                    return writeWorkbook(Collections.emptyList());
                case "export":
                    return writeWorkbook(exportRows(input.pks));
                case "import":
                    return importRows(input.content);
                default:
                    throw new BusinessException("未知的 Excel 操作");
            }
        } catch (Exception error) {
            ExceptionUtils.wrapException(error);
            return null;
        }
    }

    private List<[(${recordType})]> exportRows(List<String> keys) throws BusinessException {
        if (keys == null || keys.isEmpty() || keys.size() > MAX_ROWS) {
            throw new BusinessException("请选择 1 至 " + MAX_ROWS + " 条已保存记录");
        }
        List<[(${recordType})]> records = new ArrayList<>();
        for (String key : new LinkedHashSet<>(keys)) {
            if (key == null || key.trim().isEmpty()) {
                throw new BusinessException("导出包含未保存记录");
            }
            [(${recordType})] record = MDPersistenceService.lookupPersistenceQueryService()
                    .queryBillOfVOByPK([(${recordType})].class, key, true);
            if (record == null) {
                throw new BusinessException("记录已删除，请刷新后重试");
            }
            SuperVO head = head(record);
[# th:if="${group}"]
            if (!group().equals(head.getAttributeValue("pk_group"))) {
                throw new BusinessException("记录不属于当前集团");
            }
[/]
            permission("query", "Export", head);
            records.add(record);
        }
        return records;
    }

    private String writeWorkbook(List<[(${recordType})]> records) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            for (SheetSpec spec : SPECS) {
                Row header = workbook.createSheet(spec.name).createRow(0);
                header.createCell(0).setCellValue(LINK);
                for (int field = 0; field < spec.columns.length; field++) {
                    header.createCell(field + 1).setCellValue(spec.columns[field][0]);
                }
            }
            for (int index = 0; index < records.size(); index++) {
                [(${recordType})] record = records.get(index);
                String link = Integer.toString(index + 1);
                append(workbook, SPECS[0], link, head(record));
[# th:if="${aggregate}"]
                if (record.getChildrenVO() != null) {
                    for (CircularlyAccessibleValueObject child : record.getChildrenVO()) {
                        for (int sheet = 1; sheet < SPECS.length; sheet++) {
                            if (SPECS[sheet].type.isInstance(child)) {
                                append(workbook, SPECS[sheet], link, (SuperVO) child);
                            }
                        }
                    }
                }
[/]
            }
            workbook.write(output);
            if (output.size() > MAX_FILE) {
                throw new BusinessException("导出文件超过 8 MiB，请减少记录数");
            }
            return Base64.getEncoder().encodeToString(output.toByteArray());
        }
    }

    private void append(XSSFWorkbook workbook, SheetSpec spec, String link, SuperVO vo) throws BusinessException {
        Sheet sheet = workbook.getSheet(spec.name);
        if (sheet.getLastRowNum() >= MAX_ROWS) {
            throw new BusinessException("工作表超过 " + MAX_ROWS + " 行：" + spec.name);
        }
        Row row = sheet.createRow(sheet.getLastRowNum() + 1);
        row.createCell(0).setCellValue(link);
        for (int field = 0; field < spec.columns.length; field++) {
            Object value = vo.getAttributeValue(spec.columns[field][0]);
            if (value != null) {
                row.createCell(field + 1).setCellValue(value.toString());
            }
        }
    }

    private ImportResult importRows(String content) throws Exception {
        if (content == null || content.length() > 4 * ((MAX_FILE + 2) / 3)) {
            throw new BusinessException("Excel 文件为空或超过 8 MiB");
        }
        byte[] bytes = Base64.getDecoder().decode(content);
        if (bytes.length > MAX_FILE) {
            throw new BusinessException("Excel 文件超过 8 MiB");
        }
        Map<String, SuperVO> heads = new LinkedHashMap<>();
        Map<String, List<SuperVO>> children = new LinkedHashMap<>();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            for (int index = 0; index < SPECS.length; index++) {
                SheetSpec spec = SPECS[index];
                Sheet sheet = workbook.getSheet(spec.name);
                if (sheet == null || sheet.getLastRowNum() > MAX_ROWS) {
                    throw new BusinessException("缺少工作表或行数超过限制：" + spec.name);
                }
                checkHeader(sheet.getRow(0), spec);
                for (int line = 1; line <= sheet.getLastRowNum(); line++) {
                    Row row = sheet.getRow(line);
                    if (row == null || row.getPhysicalNumberOfCells() == 0) {
                        continue;
                    }
                    readRow(spec, row, index == 0, heads, children);
                }
            }
        }
        if (heads.isEmpty()) {
            throw new BusinessException("Excel 中没有可导入的单据");
        }
        for (SuperVO head : heads.values()) {
            permission("add", "Import", head);
        }
        ImportResult result = new ImportResult();
        for (Map.Entry<String, SuperVO> entry : heads.entrySet()) {
            try {
[# th:if="${aggregate}"]
                [(${recordType})] record = new [(${recordType})]();
                record.setParentVO(entry.getValue());
                record.setChildrenVO(children.getOrDefault(entry.getKey(), Collections.emptyList()).toArray(new CircularlyAccessibleValueObject[0]));
[/]
[# th:unless="${aggregate}"]
                SuperVO record = entry.getValue();
[/]
[# th:if="${bill}"]
                BillActionSupport4Client.save(record);
[/]
[# th:unless="${bill}"]
                MDPersistenceService.lookupPersistenceService().saveBill(record);
[/]
                result.success++;
            } catch (BusinessException error) {
                result.errors.put(entry.getKey(), error.getMessage());
            }
        }
        return result;
    }

    private void readRow(SheetSpec spec, Row row, boolean main, Map<String, SuperVO> heads,
                         Map<String, List<SuperVO>> children) throws BusinessException {
        String link = text(row, 0).trim();
        SuperVO record = spec.factory.get();
        boolean populated = !link.isEmpty();
        for (int field = 0; field < spec.columns.length; field++) {
            String value = text(row, field + 1);
            if (!value.trim().isEmpty()) {
                try {
                    record.setAttributeValue(spec.columns[field][0], convert(spec.columns[field][1], value));
                } catch (RuntimeException error) {
                    throw new BusinessException(spec.name + " 第 " + (row.getRowNum() + 1) + " 行字段 "
                            + spec.columns[field][0] + " 格式错误", error);
                }
                populated = true;
            }
        }
        if (!populated) {
            return;
        }
        if (link.isEmpty() || (main ? heads.containsKey(link) : !heads.containsKey(link))) {
            throw new BusinessException(spec.name + " 第 " + (row.getRowNum() + 1) + " 行的单据序号缺失、重复或找不到对应主表");
        }
        record.setStatus(VOStatus.NEW);
        if (main) {
[# th:if="${group}"]
            record.setAttributeValue("pk_group", group());
[/]
            heads.put(link, record);
        } else {
            children.computeIfAbsent(link, key -> new ArrayList<>()).add(record);
        }
    }

    private void checkHeader(Row row, SheetSpec spec) throws BusinessException {
        if (row == null || !LINK.equals(text(row, 0)) || row.getLastCellNum() != spec.columns.length + 1) {
            throw new BusinessException("请使用当前应用的 Excel 模板：" + spec.name);
        }
        for (int field = 0; field < spec.columns.length; field++) {
            if (!spec.columns[field][0].equals(text(row, field + 1))) {
                throw new BusinessException("Excel 列与当前应用模板不一致：" + spec.name);
            }
        }
    }

    private String text(Row row, int index) throws BusinessException {
        Cell cell = row.getCell(index);
        String cellType = cell == null ? "" : String.valueOf(cell.getCellType());
        if ("FORMULA".equals(cellType) || "2".equals(cellType)) {
            throw new BusinessException("导入单元格请填写值，公式请先转为值");
        }
        return cell == null ? "" : new DataFormatter().formatCellValue(cell);
    }

    private Object convert(String type, String value) {
        String text = value.trim();
        switch (type) {
            case "Integer": return Integer.valueOf(text);
            case "BigDecimal": return new BigDecimal(text);
            case "UFDouble":
            case "UFMoney": return new UFDouble(text);
            case "UFDate":
            case "UFDate_begin":
            case "UFDate_end": return new UFDate(text);
            case "UFDateTime": return new UFDateTime(text);
            case "UFBoolean": return new UFBoolean(text);
            default: return value;
        }
    }

    private SuperVO head([(${recordType})] record) {
[# th:if="${aggregate}"]
        return (SuperVO) record.getParentVO();
[/]
[# th:unless="${aggregate}"]
        return record;
[/]
    }

[# th:if="${group}"]
    private String group() throws BusinessException {
        String group = SessionContext.getInstance().getClientInfo().getPk_group();
        if (group == null || group.trim().isEmpty()) {
            throw new BusinessException("无法确认当前集团");
        }
        return group;
    }
[/]

    private void permission(String operation, String button, SuperVO row) throws BusinessException {
        DataPermissionAction action = new DataPermissionAction();
        action.dealValidationException(action.checkDataPermission("[(${appCode})]", operation, button, new Object[]{row}));
    }

    private static final class SheetSpec {
        final String name;
        final Class<? extends SuperVO> type;
        final Supplier<? extends SuperVO> factory;
        final String[][] columns;

        SheetSpec(String name, Class<? extends SuperVO> type, Supplier<? extends SuperVO> factory, String[][] columns) {
            this.name = name;
            this.type = type;
            this.factory = factory;
            this.columns = columns;
        }
    }

    public static final class Input {
        public String operation;
        public List<String> pks;
        public String content;
    }

    public static final class ImportResult {
        public int success;
        public final Map<String, String> errors = new LinkedHashMap<>();
    }
}
