package com.air.nc5dev.editor.bmf.publish.lcdp;

import com.air.nc5dev.util.template.CodeTemplates;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.parser.Feature;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.database.DatabaseTableBackup;
import com.air.nc5dev.editor.bmf.generation.BmfJavaOutput;
import com.air.nc5dev.editor.database.DatabaseConnections;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.openapi.progress.ProgressIndicator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Stream;
import java.util.stream.Collectors;

final class BmfLcdpPublish {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMddHHmmss");
    private static final DateTimeFormatter NC_TIMESTAMP = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss");
    private static final String RECORD = "lcdp.properties";

    private BmfLcdpPublish() {
    }

    static final class History {
        private final Path directory;
        private final BmfLcdpPlan.Settings settings;
        private final BmfDdlDialect dialect;
        private final String state;

        History(Path directory, BmfLcdpPlan.Settings settings, BmfDdlDialect dialect, String state) {
            this.directory = directory;
            this.settings = settings;
            this.dialect = dialect;
            this.state = state;
        }

        Path directory() {
            return directory;
        }

        BmfLcdpPlan.Settings settings() {
            return settings;
        }

        BmfDdlDialect dialect() {
            return dialect;
        }

        String state() {
            return state;
        }

        @Override
        public String toString() {
            return settings.code() + " · " + settings.name() + " · " + state + " · " + directory.getFileName();
        }
    }

    static List<History> history(Path module, BmfLcdpPlan.Kind kind, String component) throws IOException {
        Path script = module.resolve("script");
        if (!Files.isDirectory(script)) {
            return List.of();
        }
        try (Stream<Path> directories = Files.list(script)) {
            List<History> result = new ArrayList<>();
            for (Path path : directories.sorted(Comparator.reverseOrder()).collect(Collectors.toList())) {
                if (!path.getFileName().toString().matches("[0-9]{14}") || !Files.isRegularFile(path.resolve(RECORD))) {
                    continue;
                }
                Properties properties = new Properties();
                try (var in = Files.newBufferedReader(path.resolve(RECORD), StandardCharsets.UTF_8)) {
                    properties.load(in);
                }
                if (!kind.name().equals(properties.getProperty("kind"))
                        || !BmfLcdpPlan.HISTORY_FORMAT.equals(properties.getProperty("historyFormat", "1"))
                        || !component.equals(properties.getProperty("component"))) {
                    continue;
                }
                var settings = new BmfLcdpPlan.Settings(kind,
                        BmfLcdpPlan.Layout.valueOf(properties.getProperty("layout")),
                        properties.getProperty("module"), properties.getProperty("code"), properties.getProperty(
                                "name"),
                        properties.getProperty("javaPackage"), properties.getProperty("codeField"),
                        properties.getProperty("nameField"), properties.getProperty("parentField"),
                        flag(properties, "front"), flag(properties, "java"), flag(properties, "vo"),
                        flag(properties, "metadata"), flag(properties, "ddl"), properties.getProperty("moduleCode", ""),
                        properties.getProperty("appCategory", ""), properties.getProperty("orgType", ""),
                        properties.getProperty("menuParent", ""), properties.getProperty("billType", ""),
                        new BmfLcdpPlan.PcOptions(BmfLcdpPlan.FunctionType.valueOf(properties.getProperty("functionType",
                                "BUSINESS")), properties.getProperty("menuCode", ""), properties.getProperty("menuName", ""),
                                flag(properties, "attachments"), flag(properties, "printing"), flag(properties, "listDetails"),
                                flag(properties, "embeddedReports"), flag(properties, "approvalFlow"),
                                properties.containsKey("archiveReference")
                                        ? BmfLcdpPlan.Layout.valueOf(properties.getProperty("archiveReference")) : null,
                                flag(properties, "archiveStatus"), flag(properties, "codeRule"),
                                properties.getProperty("userDefCategory", ""), flag(properties, "openApi"),
                                flag(properties, "spreadsheet")));
                result.add(new History(path, settings, BmfDdlDialect.valueOf(properties.getProperty("dialect",
                        "ORACLE")),
                        properties.getProperty("state")));
            }
            return List.copyOf(result);
        }
    }

    private static boolean flag(Properties properties, String key) {
        return Boolean.parseBoolean(properties.getProperty(key));
    }

    static final class OfficialHistory {
        final String id;
        final String label;

        OfficialHistory(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    static List<OfficialHistory> officialHistory(Connection connection, BmfLcdpPlan.Kind kind, String component)
            throws SQLException {
        String template;
        switch (kind) {
            case DESKTOP:
                template = "desktop-history.sql";
                break;
            case MOBILE:
                template = "mobile-history.sql";
                break;
            case REFERENCE:
                template = "ref-history.sql";
                break;
            default:
                throw new IllegalArgumentException("未知代码定制类型：" + kind);
        }
        String query = BmfLcdpTemplates.render(template);
        try (var statement = connection.prepareStatement(query)) {
            statement.setQueryTimeout(20);
            statement.setMaxRows(200);
            statement.setString(1, component);
            if (kind == BmfLcdpPlan.Kind.REFERENCE) {
                statement.setString(2, component);
            }
            try (var rows = statement.executeQuery()) {
                List<OfficialHistory> result = new ArrayList<>();
                while (rows.next()) {
                    String label = rows.getString(1);
                    for (int column = 2; column <= 4; column++) {
                        String value = rows.getString(column);
                        if (value != null && !value.isBlank()) {
                            label += " · " + value.trim();
                        }
                    }
                    result.add(new OfficialHistory(rows.getString(1).trim(), label));
                }
                return result;
            }
        }
    }

    static String officialDesktopHistoryConfig(Connection connection, String component, String id) throws SQLException {
        try (var query = connection.prepareStatement(BmfLcdpTemplates.render("desktop-history-config.sql"))) {
            query.setQueryTimeout(20);
            query.setString(1, id);
            query.setString(2, component);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("发布记录已被移除，请刷新列表");
                }
                Object raw = rows.getObject(1);
                if (raw instanceof Blob) {
                    Blob blob = (Blob) raw;
                    try {
                        raw = blob.getBytes(1, historyLength(blob.length()));
                    } finally {
                        blob.free();
                    }
                } else if (raw instanceof Clob) {
                    Clob clob = (Clob) raw;
                    try {
                        raw = clob.getSubString(1, historyLength(clob.length()));
                    } finally {
                        clob.free();
                    }
                }
                return formatDesktopHistory(raw);
            }
        }
    }

    static final class PublishedApplication {
        final String name;
        final String moduleCode;
        final String category;
        final String orgType;
        final BmfLcdpPlan.FunctionType functionType;
        final String menuParent;

        PublishedApplication(java.sql.ResultSet row) throws SQLException {
            name = row.getString(1);
            moduleCode = row.getString(2);
            category = row.getString(3);
            orgType = row.getString(4);
            int type = row.getInt(5);
            var types = BmfLcdpPlan.FunctionType.values();
            if (type < 0 || type >= types.length) {
                throw new SQLException("该应用的功能点类型暂不能载入：" + type);
            }
            functionType = types[type];
            menuParent = row.getString(6);
        }
    }

    static PublishedApplication publishedApplication(Connection connection, String component, String code)
            throws SQLException {
        try (var query = connection.prepareStatement(BmfLcdpTemplates.render("published-app.sql"))) {
            query.setQueryTimeout(20);
            query.setString(1, code);
            query.setString(2, component);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("当前 BMF 下找不到已发布应用：" + code);
                }
                PublishedApplication result = new PublishedApplication(rows);
                if (rows.next()) {
                    throw new SQLException("找到多个同编码应用，请在目标库核对应用注册：" + code);
                }
                return result;
            }
        }
    }

    static String formatDesktopHistory(Object value) throws SQLException {
        String json;
        if (value instanceof byte[]) {
            byte[] bytes = (byte[]) value;
            historyLength(bytes.length);
            try {
                json = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
            } catch (java.nio.charset.CharacterCodingException error) {
                throw new SQLException("当前历史记录的 BLOB 不是 UTF-8 文本", error);
            }
        } else if (value instanceof String) {
            json = (String) value;
            historyLength(json.length());
        } else {
            throw new SQLException("当前历史记录没有可读取的配置内容");
        }
        if (json.startsWith("\uFEFF")) {
            json = json.substring(1);
        }
        try {
            Map<?, ?> settings = JSON.parseObject(json, Map.class, Feature.DisableSpecialKeyDetect);
            if (settings == null) {
                throw new SQLException("当前历史记录没有可读取的配置内容");
            }
            return JSON.toJSONString(settings, SerializerFeature.PrettyFormat);
        } catch (com.alibaba.fastjson.JSONException error) {
            throw new SQLException("当前历史记录不是可读取的 PC 代码定制 JSON", error);
        }
    }

    private static int historyLength(long size) throws SQLException {
        if (size > 8L * 1024 * 1024) {
            throw new SQLException("当前历史配置超过 8 MiB");
        }
        return (int) size;
    }

    static String registrationSql(BmfLcdpPlan plan) {
        List<String> statements = registrationStatements(plan);
        if (statements.isEmpty()) {
            return "";
        }
        String script = CodeTemplates.render("bmf/lcdp/sql/publish.sql", Map.of("statements", statements));
        switch (plan.dialect) {
            case SQLSERVER:
                return CodeTemplates.render("bmf/lcdp/sql/sqlserver/publish.sql", Map.of("script", script));
            case MYSQL:
            case POSTGRESQL:
            case KINGBASE:
                return CodeTemplates.render("bmf/lcdp/sql/start-transaction/publish.sql", Map.of("script", script));
            default:
                return script;
        }
    }

    static List<String> registrationStatements(BmfLcdpPlan plan) {
        return registrations(plan).stream().flatMap(row -> row.statements.stream())
                .collect(java.util.stream.Collectors.toList());
    }

    static String deletionSql(BmfLcdpPlan plan) {
        List<Map<String, String>> targets = deletionTargets(registrations(plan));
        return targets.isEmpty() ? "" : CodeTemplates.render("bmf/lcdp/sql/delete.sql", Map.of("targets", targets));
    }

    private static List<Map<String, String>> deletionTargets(List<Registration> rows) {
        List<Map<String, String>> targets = new ArrayList<>();
        for (int index = rows.size() - 1; index >= 0; index--) {
            Registration row = rows.get(index);
            targets.add(Map.of("table", row.table, "key", row.key));
        }
        return targets;
    }

    private static List<Registration> registrations(BmfLcdpPlan plan) {
        var settings = plan.settings;
        if (settings.kind() == BmfLcdpPlan.Kind.DESKTOP) {
            List<Registration> result = new ArrayList<>();
            if (settings.registerApp()) {
                result.addAll(appRegistration(plan));
            }
            if (plan.archiveReference != null) {
                result.addAll(registrations(plan.archiveReference));
            }
            if (settings.pc.codeRule) {
                result.addAll(codeRuleRegistration(plan));
            }
            if (!settings.pc.userDefCategory.isBlank()) {
                result.addAll(userDefRegistration(plan));
            }
            return result;
        }
        if (settings.kind() != BmfLcdpPlan.Kind.REFERENCE || !settings.front()) {
            return List.of();
        }
        int type;
        switch (settings.layout()) {
            case TREE_CARD:
                type = 1;
                break;
            case TREE_GRID:
                type = 2;
                break;
            default:
                type = 0;
        }
        String id = referenceId(plan);
        String path = BmfLcdpSources.frontRoot(plan).substring("hotwebs/src/".length()) + "index";
        return List.of(upsert(plan, "bd_refinfo", "pk_refinfo", id, Map.of(
                "code", literal(plan, settings.code()), "name", literal(plan, settings.name()),
                "modulename", literal(plan, settings.module()), "refpath", literal(plan, path),
                "reftype", Integer.toString(type), "istreelazyload", "'N'", "resid", literal(plan, settings.code()))));
    }

    private static List<Registration> appRegistration(BmfLcdpPlan plan) {
        var settings = plan.settings;
        String id = recordId(plan, "app");
        List<Registration> result = new ArrayList<>();
        result.add(upsert(plan, "sm_appregister", "pk_appregister", id, Map.of(
                "code", literal(plan, settings.code()), "name", literal(plan, settings.name()), "apptype", "1",
                "funtype", Integer.toString(settings.pc.functionType.ordinal()), "own_module", literal(plan, settings.moduleCode()),
                "parent_id", literal(plan, settings.appCategory()), "orgtypecode", literal(plan, settings.orgType()),
                "isenable", "'Y'", "mdid", literal(plan, plan.component))));
        String pagePath = "/nccloud/resources/" + BmfLcdpSources.frontRoot(plan).substring("hotwebs/src/".length())
                + "index.html";
        result.add(upsert(plan, "sm_apppage", "pk_apppage", recordId(plan, "page"), Map.of(
                "pagecode", literal(plan, BmfLcdpSources.pageCode(plan)), "pagename", literal(plan, settings.name()),
                "parent_id", literal(plan, id), "parentcode", literal(plan, settings.code()),
                "pageurl", literal(plan, pagePath), "isdefault", "'Y'")));
        addPageTemplate(plan, result);
        int order = 0;
        for (var button : BmfLcdpPcPages.buttons(settings).entrySet()) {
            result.add(upsert(plan, "sm_appbutnregister", "pk_btn", recordId(plan, "button/" + button.getKey()), Map.of(
                    "appid", literal(plan, id), "pagecode", literal(plan, BmfLcdpSources.pageCode(plan)),
                    "btnarea", "'common'", "btncode", literal(plan, button.getKey()), "btnname", literal(plan, button.getValue()),
                    "btnorder", Integer.toString(++order), "btncolor", "'button_secondary'", "btntype", "'general_btn'",
                    "isenable", "'Y'", "iskeyfunc", "'N'")));
        }
        if (!settings.menuParent().isBlank()) {
            String parent = literal(plan, settings.menuParent());
            String menuCode = settings.pc.menuCode.isBlank() ? settings.code() : settings.pc.menuCode;
            String menuName = settings.pc.menuName.isBlank() ? settings.name() : settings.pc.menuName;
            result.add(upsert(plan, "sm_appmenuitem", "pk_menuitem", recordId(plan, "menu"), Map.of(
                    "appcode", literal(plan, settings.code()), "appid", literal(plan, id),
                    "menuitemcode", literal(plan, menuCode), "menuitemname", literal(plan, menuName),
                    "parentcode", parent,
                    "pk_menu", "(" + BmfLcdpTemplates.render("parent-menu-location.sql", Map.of("code", parent)).strip() + ")")));
        }
        return result;
    }

    private static void addPageTemplate(BmfLcdpPlan plan, List<Registration> statements) {
        String template = recordId(plan, "page-template");
        String page = literal(plan, BmfLcdpSources.pageCode(plan));
        String form = plan.head.area();
        String list = BmfLcdpPcPages.listArea(plan);
        var layout = plan.settings.layout();
        boolean card = layout == BmfLcdpPlan.Layout.MASTER_DETAIL || layout == BmfLcdpPlan.Layout.TREE_CARD;
        statements.add(upsert(plan, "pub_page_templet", "pk_page_templet", template, Map.of(
                "appcode", literal(plan, plan.settings.code()), "clazz", literal(plan,
                        card && !plan.aggregateClass.isBlank() ? plan.aggregateClass : plan.head.voClass()),
                "code", page, "pagecode", page, "headcode", literal(plan, card ? form : list),
                "isdefault", "'Y'", "parentid", "'root'", "templatelevel", "1", "name", literal(plan, plan.settings.name()))));
        int position = 1;
        if (layout != BmfLcdpPlan.Layout.TREE_CARD) {
            addPageArea(plan, statements, template, plan.head, list, false, position++);
        }
        if (card) {
            addPageArea(plan, statements, template, plan.head, form, true, position++);
        }
        for (BmfLcdpPlan.Entity entity : plan.bodies) {
            addPageArea(plan, statements, template, entity, entity.area(), false, position++);
        }
    }

    private static List<Registration> codeRuleRegistration(BmfLcdpPlan plan) {
        var settings = plan.settings;
        String ruleCode = literal(plan, settings.code());
        String name = literal(plan, settings.name());
        String rule = recordId(plan, "code-rule-base");
        String orgType = settings.orgType().isBlank() ? "BUSINESSUNIT00000000" : settings.orgType();
        List<Registration> statements = new ArrayList<>();
        statements.add(upsert(plan, "pub_bcr_nbcr", "pk_nbcr", recordId(plan, "code-rule"), Map.of(
                "code", ruleCode, "name", name, "metaid", literal(plan, plan.head.id), "codelenth", "40",
                "codescope", "'global'", "codestyle", "'both'", "orgtype", literal(plan, orgType))));
        statements.add(upsert(plan, "pub_bcr_rulebase", "pk_billcodebase", rule, Map.ofEntries(
                Map.entry("nbcrcode", ruleCode), Map.entry("rulecode", ruleCode), Map.entry("rulename", name),
                Map.entry("pk_group", "'GLOBLE00000000000000'"), Map.entry("codemode", "'after'"),
                Map.entry("codescope", "'g'"), Map.entry("format", "'yyyyMMdd'"), Map.entry("isautofill", "'N'"),
                Map.entry("isdefault", "'Y'"), Map.entry("iseditable", "'N'"), Map.entry("isgetpk", "'N'"),
                Map.entry("islenvar", "'Y'"))));
        Map<String, String> element = Map.of("pk_billcodebase", literal(plan, rule), "pk_billcodeentity", "'~'",
                "fillstyle", "0", "isrefer", "'0'");
        Map<String, String> prefix = new LinkedHashMap<>(element);
        prefix.put("elemtype", "'0'");
        prefix.put("elemvalue", ruleCode);
        prefix.put("elemlenth", Integer.toString(settings.code().length()));
        prefix.put("eorder", "0");
        statements.add(upsert(plan, "pub_bcr_elem", "pk_billcodeelem", recordId(plan, "code-rule-prefix"), prefix));
        Map<String, String> sequence = new LinkedHashMap<>(element);
        sequence.put("elemtype", "'3'");
        sequence.put("elemvalue", "'nc.pub.billcode.BillCodePureDigitalSNGenerator'");
        sequence.put("elemlenth", Integer.toString(BmfLcdpPlan.CODE_SEQUENCE_DIGITS));
        sequence.put("eorder", "1");
        statements.add(upsert(plan, "pub_bcr_elem", "pk_billcodeelem", recordId(plan, "code-rule-sequence"), sequence));
        return statements;
    }

    private static List<Registration> userDefRegistration(BmfLcdpPlan plan) {
        List<Registration> statements = new ArrayList<>();
        for (BmfLcdpPlan.Entity entity : plan.userDefEntities()) {
            String rule = stableId("userdef-rule/" + entity.id);
            long count = entity.pageFields.stream().filter(field -> "CUSTOM".equals(field.dataType)).count();
            statements.add(upsert(plan, "bd_userdefrule", "pk_userdefrule", rule, Map.of(
                    "code", literal(plan, entity.area()), "name", literal(plan, entity.label), "ruletype", "0",
                    "itemcount", Long.toString(count), "parent_id", literal(plan, plan.settings.pc.userDefCategory))));
            statements.add(upsert(plan, "bd_userdefruleref", "pk_userdefruleref", stableId("userdef-reference/" + entity.id),
                    Map.of("pk_userdefrule", literal(plan, rule), "refclass", literal(plan, entity.id))));
        }
        return statements;
    }

    private static void addPageArea(BmfLcdpPlan plan, List<Registration> statements, String template,
                                    BmfLcdpPlan.Entity entity, String code, boolean form, int position) {
        String area = recordId(plan, "page-area/" + code);
        statements.add(upsert(plan, "pub_area", "pk_area", area, Map.of(
                "templetid", literal(plan, template), "code", literal(plan, code), "name", literal(plan, entity.label),
                "clazz", literal(plan, entity.voClass()), "metaid", literal(plan, entity.id), "metaname", literal(plan, entity.label),
                "metaspace", literal(plan, plan.settings.module() + "." + entity.area()), "areatype", form ? "1" : "2",
                "areastatus", "'browse'", "position", Integer.toString(position))));
        int index = 0;
        for (BmfLcdpPlan.PageField field : entity.pageFields) {
            String widget;
            String datatype;
            switch (field.dataType) {
                case "UFDate":
                case "UFDate_begin":
                case "UFDate_end":
                    datatype = "33";
                    widget = "datepicker";
                    break;
                case "UFDateTime":
                    datatype = "34";
                    widget = "datetimepicker";
                    break;
                case "UFBoolean":
                    datatype = "32";
                    widget = "switch";
                    break;
                case "CUSTOM":
                    datatype = "56";
                    widget = "input";
                    break;
                case "UFDouble":
                case "UFMoney":
                case "BigDecimal":
                case "Integer":
                    datatype = "31";
                    widget = "number";
                    break;
                default:
                    datatype = field.primary ? "51" : "1";
                    widget = "input";
            }
            boolean system = field.primary || Set.of("ts", "dr", "pk_group", "creator", "modifier", "creationtime", "modifiedtime")
                    .contains(field.code.toLowerCase(Locale.ROOT));
            Map<String, String> values = new LinkedHashMap<>();
            values.put("areaid", literal(plan, area));
            values.put("classid", literal(plan, entity.id));
            values.put("proid", literal(plan, field.id));
            values.put("code", literal(plan, field.code));
            values.put("metapath", literal(plan, field.code));
            values.put("label", literal(plan, field.label));
            values.put("itemtype", literal(plan, widget));
            values.put("datatype", datatype);
            values.put("visible", system ? "'N'" : "'Y'");
            values.put("disabled", system ? "'Y'" : "'N'");
            values.put("position", Integer.toString(++index));
            values.put("width", "120");
            statements.add(upsert(plan, "pub_form_property", "pk_form_property",
                    recordId(plan, "page-field/" + code + "/" + field.code), values));
        }
        if (!entity.hasField("ts")) {
            statements.add(upsert(plan, "pub_form_property", "pk_form_property", recordId(plan, "page-field/" + code + "/ts"),
                    Map.of("areaid", literal(plan, area), "classid", literal(plan, entity.id), "code", "'ts'", "metapath", "'ts'",
                            "label", literal(plan, "时间戳"), "itemtype", "'input'", "datatype", "1", "position", Integer.toString(++index),
                            "disabled", "'Y'", "visible", "'N'")));
        }
    }

    private static Registration upsert(BmfLcdpPlan plan, String table, String idColumn, String id,
                                       Map<String, String> fields) {
        Map<String, String> values = new java.util.TreeMap<>(fields);
        values.put("dr", "0");
        values.put("ts", literal(plan, NC_TIMESTAMP.format(plan.generatedAt)));
        String assignment = values.entrySet().stream().map(entry -> entry.getKey() + " = " + entry.getValue())
                .collect(java.util.stream.Collectors.joining(", "));
        String key = idColumn + " = " + literal(plan, id);
        String insert = plan.dialect == BmfDdlDialect.ORACLE || plan.dialect == BmfDdlDialect.DM
                ? "oracle/insert-if-missing.sql" : "insert-if-missing.sql";
        String prefix = "bmf/lcdp/sql/";
        return new Registration(table, key, List.of(CodeTemplates.render(prefix + "update.sql",
                        Map.of("table", table, "assignments", assignment, "key", key)).stripTrailing(),
                CodeTemplates.render(prefix + insert, Map.of("table", table, "key", key,
                        "columns", idColumn + ", " + String.join(", ", values.keySet()),
                        "values", literal(plan, id) + ", " + String.join(", ", values.values()))) .stripTrailing()));
    }

    private static final class Registration {
        final String table;
        final String key;
        final List<String> statements;

        Registration(String table, String key, List<String> statements) {
            this.table = table;
            this.key = key;
            this.statements = statements;
        }
    }

    private static String referenceId(BmfLcdpPlan plan) {
        return recordId(plan, "reference");
    }

    private static String recordId(BmfLcdpPlan plan, String kind) {
        return stableId(kind + "/" + plan.settings.module() + "/" + plan.settings.code());
    }

    private static String stableId(String value) {
        var id = java.util.UUID.nameUUIDFromBytes(value.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        return String.format(Locale.ROOT, "LCDP%016X", id.getLeastSignificantBits());
    }

    private static String literal(BmfLcdpPlan plan, String value) {
        String quoted = "'" + value.replace("'", "''") + "'";
        if (plan.dialect == BmfDdlDialect.SQLSERVER) {
            return "N" + quoted;
        }
        if (plan.dialect == BmfDdlDialect.MYSQL && value.indexOf('\\') >= 0) {
            return "CONCAT(" + quoted.replace("\\", "', CHAR(92), '") + ")";
        }
        return quoted;
    }

    static Path publish(Path module, Path frontend, BmfLcdpPlan plan, NCDataSourceVO source, boolean overwrite,
                        ProgressIndicator indicator) throws Exception {
        return publish(module, frontend, plan, source, overwrite, false, false, indicator);
    }

    static Path publish(Path module, Path frontend, BmfLcdpPlan plan, NCDataSourceVO source, boolean overwrite,
                        boolean backup, boolean clearRegistration, ProgressIndicator indicator) throws Exception {
        Path root = module.toRealPath();
        Path frontRoot = frontend.toRealPath();
        validateOutputs(root, frontRoot, plan.files);
        validateOutputs(root, frontRoot, plan.extensions);
        List<Registration> registrations = registrations(plan);
        List<String> statements = registrations.stream().flatMap(row -> row.statements.stream())
                .collect(java.util.stream.Collectors.toList());
        List<Map<String, String>> deleteTargets = deletionTargets(registrations);
        Path script = newDirectory(root);
        List<String> created = new ArrayList<>();
        List<String> backups = new ArrayList<>();
        String stage = "写入脚本";
        try {
            if (plan.ddl != null) {
                Files.writeString(script.resolve("01-schema.sql"), plan.ddl.script(), StandardCharsets.UTF_8);
            }
            if (!statements.isEmpty()) {
                Files.writeString(script.resolve("02-register.sql"),
                        registrationSql(plan), StandardCharsets.UTF_8);
                Files.writeString(script.resolve("03-delete.sql"),
                        CodeTemplates.render("bmf/lcdp/sql/delete.sql", Map.of("targets", deleteTargets)), StandardCharsets.UTF_8);
            }
            save(script, plan, "待执行");
            stage = "生成源码";
            indicator.checkCanceled();
            write(root, frontRoot, plan.files, overwrite);
            write(root, frontRoot, plan.extensions, false);
            if (source != null && (plan.ddl != null || !statements.isEmpty())) {
                stage = "连接并校验目标库";
                try (Connection connection = connect(source)) {
                    BmfDdlDialect actual =
                            BmfDdlDialect.detectProduct(connection.getMetaData().getDatabaseProductName());
                    if (actual != plan.dialect) {
                        throw new SQLException("已连接的数据库与生成方言不一致：" + plan.dialect.label());
                    }
                    if (plan.settings.registerApp()) {
                        checkApp(connection, plan);
                    }
                    if (plan.settings.kind() == BmfLcdpPlan.Kind.REFERENCE && !statements.isEmpty()) {
                        checkReference(connection, plan);
                    }
                    if (plan.archiveReference != null && plan.archiveReference.settings.front()) {
                        checkReference(connection, plan.archiveReference);
                    }
                    if (plan.settings.pc.codeRule) {
                        try (var query = connection.prepareStatement(BmfLcdpTemplates.render("check-code-rule.sql"))) {
                            query.setString(1, plan.settings.code());
                            try (var rows = query.executeQuery()) {
                                while (rows.next()) {
                                    if (!recordId(plan, "code-rule").equals(rows.getString(1).trim())) {
                                        throw new SQLException("目标库已有同编码规则：" + plan.settings.code());
                                    }
                                }
                            }
                        }
                    }
                    if (!plan.settings.pc.userDefCategory.isBlank()) {
                        checkUserDef(connection, plan);
                    }
                    if (backup && !statements.isEmpty()) {
                        stage = "备份受影响表";
                        DatabaseTableBackup.copy(connection, actual.databaseDialect(),
                                registrations.stream().map(row -> row.table).collect(java.util.stream.Collectors.toList()), backups, indicator);
                        Files.write(script.resolve("00-backups.txt"), backups, StandardCharsets.UTF_8);
                    }
                    if (plan.ddl != null) {
                        stage = "执行建表";
                        plan.ddl.execute(connection, indicator, created, new ArrayList<>(), false);
                    }
                    if (!statements.isEmpty()) {
                        stage = "执行注册";
                        connection.setAutoCommit(false);
                        try (var statement = connection.createStatement()) {
                            statement.setQueryTimeout(60);
                            if (clearRegistration) {
                                for (Map<String, String> target : deleteTargets) {
                                    indicator.checkCanceled();
                                    indicator.setText2("清理 " + target.get("table"));
                                    statement.executeUpdate(CodeTemplates.render("bmf/lcdp/sql/delete-record.sql",
                                            Map.of("target", target)).stripTrailing());
                                }
                            }
                            for (String sql : statements) {
                                indicator.checkCanceled();
                                statement.executeUpdate(sql);
                            }
                            connection.commit();
                        } catch (Exception error) {
                            try {
                                connection.rollback();
                            } catch (SQLException rollback) {
                                error.addSuppressed(rollback);
                            }
                            throw error;
                        }
                    }
                    stage = "保存发布结果";
                    save(script, plan, "已执行");
                }
            } else if (plan.ddl == null && statements.isEmpty()) {
                save(script, plan, "已生成");
            }
            return script;
        } catch (Exception error) {
            try {
                save(script, plan, "失败 · " + stage);
            } catch (IOException saveFailure) {
                error.addSuppressed(saveFailure);
            }
            throw new IllegalStateException(stage + "失败 · " + error.getMessage() + "\n发布记录：" + script
                    + (created.isEmpty() ? "" : "\n已建表：" + String.join("、", created))
                    + (backups.isEmpty() ? "" : "\n已创建备份表：" + String.join("、", backups)), error);
        }
    }

    private static void checkApp(Connection connection, BmfLcdpPlan plan) throws SQLException {
        var settings = plan.settings;
        try (var statement = connection.prepareStatement(
                "SELECT pk_appregister FROM sm_appregister WHERE UPPER(code) = UPPER(?) AND COALESCE(dr, 0) = 0")) {
            statement.setString(1, settings.code());
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    if (!recordId(plan, "app").equals(rows.getString(1).trim())) {
                        throw new SQLException("目标库已有同编码应用：" + settings.code());
                    }
                }
            }
        }
        try (var statement = connection.prepareStatement(
                "SELECT pk_appregister FROM sm_appregister WHERE pk_appregister = ? AND own_module = ?"
                        + " AND apptype = 0 AND COALESCE(dr, 0) = 0")) {
            statement.setString(1, settings.appCategory());
            statement.setString(2, settings.moduleCode());
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("找不到指定模块下的应用分类：" + settings.appCategory());
                }
            }
        }
        if (!settings.menuParent().isBlank()) {
            try (var statement = connection.prepareStatement(BmfLcdpTemplates.render("parent-menu-location.sql",
                    Map.of("code", "?")))) {
                statement.setString(1, settings.menuParent());
                try (var rows = statement.executeQuery()) {
                    if (!rows.next() || rows.getString(1) == null || rows.next()) {
                        throw new SQLException("找不到唯一的上级菜单项：" + settings.menuParent());
                    }
                }
            }
        }
    }

    private static void checkUserDef(Connection connection, BmfLcdpPlan plan) throws SQLException {
        try (var query = connection.prepareStatement(BmfLcdpTemplates.render("userdef-category.sql"))) {
            query.setString(1, plan.settings.pc.userDefCategory);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("找不到用户定义属性组分类：" + plan.settings.pc.userDefCategory);
                }
            }
        }
        try (var query = connection.prepareStatement(BmfLcdpTemplates.render("userdef-entity.sql"))) {
            for (BmfLcdpPlan.Entity entity : plan.userDefEntities()) {
                query.setString(1, entity.id);
                try (var rows = query.executeQuery()) {
                    while (rows.next()) {
                        if (!stableId("userdef-rule/" + entity.id).equals(rows.getString(1).trim())) {
                            throw new SQLException("实体已有自定义项注册，请保留现有配置：" + entity.label);
                        }
                    }
                }
            }
        }
    }

    private static void checkReference(Connection connection, BmfLcdpPlan plan) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT pk_refinfo FROM bd_refinfo WHERE COALESCE(dr, 0) = 0 AND (UPPER(code) = UPPER(?) OR name = ?)"
        )) {
            statement.setString(1, plan.settings.code());
            statement.setString(2, plan.settings.name());
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    if (!referenceId(plan).equals(rows.getString(1).trim())) {
                        throw new SQLException("目标库已存在同编码或同名称的参照：" + plan.settings.code());
                    }
                }
            }
        }
    }

    static Connection connect(NCDataSourceVO source) throws SQLException {
        try {
            return DatabaseConnections.connect(source);
        } catch (ClassNotFoundException missingDriver) {
            throw new SQLException("当前数据源的 JDBC 驱动不可用：" + source.getDriverClassName(), missingDriver);
        }
    }

    private static void write(Path module, Path frontend, Map<String, String> files, boolean overwrite) {
        Map<String, String> backendFiles = new java.util.LinkedHashMap<>();
        Map<String, String> frontendFiles = new java.util.LinkedHashMap<>();
        files.forEach((path, source) -> (path.startsWith("hotwebs/") ? frontendFiles : backendFiles).put(path, source));
        BmfJavaOutput.write(module, backendFiles, overwrite);
        BmfJavaOutput.write(frontend, frontendFiles, overwrite);
    }

    static Path outputRoot(Path module, Path frontend, String name) {
        return name.startsWith("hotwebs/") ? frontend : module;
    }

    private static void validateOutputs(Path module, Path frontend, Map<String, String> files) throws IOException {
        for (String name : files.keySet()) {
            Path root = outputRoot(module, frontend, name);
            Path path = root.resolve(name).normalize();
            if (!path.startsWith(root) || path.equals(root) || (Files.exists(path) && !Files.isRegularFile(path))) {
                throw new IOException("生成路径越界：" + name);
            }
            for (Path part = path; part != null && !part.equals(root); part = part.getParent()) {
                if (Files.isSymbolicLink(part)) {
                    throw new IOException("生成路径包含符号链接：" + part);
                }
            }
        }
    }

    static Path newDirectory(Path root) throws IOException {
        Path script = root.resolve("script");
        if (Files.isSymbolicLink(script)) {
            throw new IOException("脚本目录是符号链接：" + script);
        }
        Files.createDirectories(script);
        if (!script.toRealPath().startsWith(root)) {
            throw new IOException("脚本目录超出所属模块：" + script);
        }
        LocalDateTime time = LocalDateTime.now();
        for (int index = 0; index < 60; index++) {
            try {
                return Files.createDirectory(script.resolve(STAMP.format(time.plusSeconds(index))));
            } catch (FileAlreadyExistsException occupied) {
                // Another publish reserved this timestamp.
            }
        }
        throw new IOException("无法分配发布脚本目录：" + script);
    }

    private static void save(Path directory, BmfLcdpPlan plan, String state) throws IOException {
        var settings = plan.settings;
        Properties properties = new Properties();
        properties.setProperty("historyFormat", BmfLcdpPlan.HISTORY_FORMAT);
        properties.setProperty("component", plan.component);
        properties.setProperty("dialect", plan.dialect.name());
        properties.setProperty("kind", settings.kind().name());
        properties.setProperty("layout", settings.layout().name());
        properties.setProperty("module", settings.module());
        properties.setProperty("code", settings.code());
        properties.setProperty("name", settings.name());
        properties.setProperty("javaPackage", settings.javaPackage());
        properties.setProperty("codeField", settings.codeField());
        properties.setProperty("nameField", settings.nameField());
        properties.setProperty("parentField", settings.parentField());
        properties.setProperty("front", Boolean.toString(settings.front()));
        properties.setProperty("java", Boolean.toString(settings.java()));
        properties.setProperty("vo", Boolean.toString(settings.vo()));
        properties.setProperty("metadata", Boolean.toString(settings.metadata()));
        properties.setProperty("ddl", Boolean.toString(settings.ddl()));
        properties.setProperty("moduleCode", settings.moduleCode());
        properties.setProperty("appCategory", settings.appCategory());
        properties.setProperty("orgType", settings.orgType());
        properties.setProperty("menuParent", settings.menuParent());
        properties.setProperty("billType", settings.billType());
        properties.setProperty("functionType", settings.pc.functionType.name());
        properties.setProperty("menuCode", settings.pc.menuCode);
        properties.setProperty("menuName", settings.pc.menuName);
        properties.setProperty("attachments", Boolean.toString(settings.pc.attachments));
        properties.setProperty("printing", Boolean.toString(settings.pc.printing));
        properties.setProperty("listDetails", Boolean.toString(settings.pc.listDetails));
        properties.setProperty("embeddedReports", Boolean.toString(settings.pc.embeddedReports));
        properties.setProperty("approvalFlow", Boolean.toString(settings.pc.approvalFlow));
        if (settings.pc.archiveReference != null) {
            properties.setProperty("archiveReference", settings.pc.archiveReference.name());
        }
        properties.setProperty("archiveStatus", Boolean.toString(settings.pc.archiveStatus));
        properties.setProperty("codeRule", Boolean.toString(settings.pc.codeRule));
        properties.setProperty("userDefCategory", settings.pc.userDefCategory);
        properties.setProperty("openApi", Boolean.toString(settings.pc.openApi));
        properties.setProperty("spreadsheet", Boolean.toString(settings.pc.spreadsheet));
        properties.setProperty("state", state);
        Path temporary = Files.createTempFile(directory, "lcdp-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, null);
            }
            Files.move(temporary, directory.resolve(RECORD), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
