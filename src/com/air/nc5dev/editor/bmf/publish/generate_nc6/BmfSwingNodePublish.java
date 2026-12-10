package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.bmf.ddl.BmfDdlDialect;
import com.air.nc5dev.editor.database.DatabaseTableBackup;
import com.air.nc5dev.util.idea.LogUtil;
import com.intellij.openapi.progress.ProgressIndicator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Stream;

public final class BmfSwingNodePublish {
    private static final int SQL_TIMEOUT_SECONDS = 30;

    private BmfSwingNodePublish() {
    }

    /**
     * 发布失败必须保留原始异常，不能被日志组件自身的问题覆盖。
     * IDEA 运行时仍走 LogUtil；无 IDEA 上下文（单元测试/离线脚本）时由 JUL 兜底。
     */
    private static void logError(String message, Throwable error) {
        try {
            LogUtil.error(message, error);
        } catch (Throwable loggingFailure) {
            java.util.logging.Logger.getLogger(BmfSwingNodePublish.class.getName())
                    .log(java.util.logging.Level.SEVERE, message, error);
        }
    }

    public static void verifyFiles(BmfSwingNodePlan plan, Path root) throws IOException {
        verifyFiles(plan, root, false);
    }

    public static void verifyFiles(BmfSwingNodePlan plan, Path root, boolean replace) throws IOException {
        if (!Files.isDirectory(root)) throw new IOException("输出目录不存在 · " + root);
        List<String> conflicts = new ArrayList<>();
        for (String relative : plan.files.keySet()) {
            Path destination = root.resolve(relative).normalize();
            if (!destination.startsWith(root)) throw new IOException("文件路径超出输出目录 · " + relative);
            if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) {
                if ((!replace && !isLanguageResource(relative)) || !Files.isRegularFile(destination,
                        LinkOption.NOFOLLOW_LINKS)) {
                    conflicts.add(relative);
                }
            }
            for (Path dir = destination.getParent(); !dir.equals(root); dir = dir.getParent()) {
                if (Files.exists(dir, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(dir,
                        LinkOption.NOFOLLOW_LINKS)) {
                    conflicts.add(root.relativize(dir).toString());
                    break;
                }
            }
        }
        if (!conflicts.isEmpty()) throw new IOException("输出路径冲突 · 请选用空目录\n" + String.join("\n", conflicts));
    }

    public static void verifyDatabase(Connection connection, BmfSwingNodePlan plan, ProgressIndicator progress)
            throws SQLException {
        verifyDatabase(connection, plan, progress, false);
    }

    public static void verifyDatabase(Connection connection, BmfSwingNodePlan plan, ProgressIndicator progress,
                               boolean replace) throws SQLException {
        String product = connection.getMetaData().getDatabaseProductName();
        BmfDdlDialect actual = BmfDdlDialect.detectProduct(product);
        if (actual == null) {
            throw new SQLException("当前数据库类型不支持 Swing 节点注册 · " + product);
        }
        if (plan.dialect != null && plan.dialect != actual) {
            throw new SQLException("数据源类型与连接返回的数据库类型不一致 · " + plan.dialect + " / " + product);
        }
        Map<String, BmfSwingNodePlan.Row> tables = new LinkedHashMap<>();
        for (BmfSwingNodePlan.Row row : plan.rows) tables.putIfAbsent(row.table, row);
        SQLException schemaFailure = null;
        for (BmfSwingNodePlan.Row row : tables.values()) {
            progress.checkCanceled();
            String sql = "SELECT " + String.join(", ", row.columns.keySet()) + " FROM " + row.table + " WHERE 1=0";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setQueryTimeout(SQL_TIMEOUT_SECONDS);
                try (var ignored = statement.executeQuery()) {
                    // Check the table and columns without writing or reading any rows.
                }
            } catch (SQLException error) {
                error.printStackTrace();
                logError(error.toString(), error);
                SQLException mismatch = new SQLException(row.table + " · " + error.getMessage(),
                        error.getSQLState(), error.getErrorCode(), error);
                if (schemaFailure == null) schemaFailure = new SQLException("目标库注册表结构不匹配", mismatch);
                else schemaFailure.addSuppressed(mismatch);
            }
        }
        if (schemaFailure != null) throw schemaFailure;
        try (PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM md_component WHERE id = ?")) {
            statement.setQueryTimeout(SQL_TIMEOUT_SECONDS);
            statement.setMaxRows(1);
            statement.setString(1, plan.componentId);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new SQLException("目标库尚未发布此 BMF 元数据 · " + plan.componentId);
            }
        }
        verifyRegistrationKey(connection, plan, "sm_funcregister", "funcode", plan.request.code, replace);
        if (!plan.request.menuCode.isEmpty()) {
            verifyRegistrationKey(connection, plan, "sm_menuitemreg", "menuitemcode", plan.request.menuCode, replace);
        }
        verifyRegistrationKey(connection, plan, "pub_systemplate_base", "funnode", plan.request.code, replace);
        for (BmfSwingNodePlan.Row row : plan.rows) {
            String key = Map.of("bd_billtype", "pk_billtypecode", "pub_print_template", "vtemplatecode",
                    "pub_bcr_rulebase", "rulecode", "sm_permission_res", "resourcecode").get(row.table);
            if (key != null) {
                verifyRegistrationKey(connection, plan, row.table, key, row.columns.get(key).toString(), replace);
            }
        }
    }

    private static void verifyRegistrationKey(Connection connection, BmfSwingNodePlan plan, String table,
                                              String key, String value, boolean replace) throws SQLException {
        List<BmfSwingNodePlan.Row> targets = plan.rows.stream().filter(row -> row.table.equals(table))
                .collect(java.util.stream.Collectors.toList());
        String selection = replace ? targets.get(0).primaryKey : "1";
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT " + selection + " FROM " + table + " WHERE " + key + " = ?")) {
            statement.setQueryTimeout(SQL_TIMEOUT_SECONDS);
            statement.setString(1, value);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    String found = replace ? rows.getString(1) : null;
                    if (!replace || found == null || targets.stream().noneMatch(row -> row.id.equals(found.trim()))) {
                        throw new SQLException("节点注册已存在 · " + table + "." + key + " = " + value);
                    }
                }
            }
        }
    }

    public static void apply(BmfSwingNodePlan plan, Path output, Connection database, ProgressIndicator progress)
            throws Exception {
        apply(plan, output, database, false, new ArrayList<>(), progress);
    }

    public static void apply(BmfSwingNodePlan plan, Path output, Connection database, boolean backup,
                      List<String> backups, ProgressIndicator progress) throws Exception {
        apply(plan, output, database, backup, false, backups, progress);
    }

    public static void apply(BmfSwingNodePlan plan, Path output, Connection database, boolean backup,
                      boolean replace, List<String> backups, ProgressIndicator progress) throws Exception {
        apply(plan, output, database, backup, replace, backups, progress, null);
    }

    public static void apply(BmfSwingNodePlan plan, Path output, Connection database, boolean backup,
                      boolean replace, List<String> backups, ProgressIndicator progress, String backupSuffix)
            throws Exception {
        Path root = output.toRealPath();
        verifyFiles(plan, root, replace);
        Path staging = Files.createTempDirectory(root, ".nc-swing-");
        List<Path> installed = new ArrayList<>();
        Map<Path, Path> replacedFiles = new LinkedHashMap<>();
        List<Path> createdDirectories = new ArrayList<>();
        boolean committing = false;
        boolean transactionStarted = false;
        Throwable failure = null;
        try {
            for (Map.Entry<String, String> file : plan.files.entrySet()) {
                progress.checkCanceled();
                Path staged = staging.resolve(file.getKey());
                Files.createDirectories(staged.getParent());
                Files.writeString(staged, file.getValue(), StandardCharsets.UTF_8);
            }
            if (database != null) {
                if (backup) {
                    verifyDatabase(database, plan, progress, replace);
                    List<String> tables = plan.rows.stream().map(row -> row.table).distinct()
                            .collect(java.util.stream.Collectors.toList());
                    BmfDdlDialect actual = BmfDdlDialect.detectProduct(database.getMetaData().getDatabaseProductName());
                    DatabaseTableBackup.copy(database, actual.databaseDialect(), tables, backups, progress,
                            backupSuffix);
                }
                database.setAutoCommit(false);
                transactionStarted = true;
                verifyDatabase(database, plan, progress, replace);
                if (replace) {
                    removeRegistrations(plan, database, progress);
                }
                insertRows(plan, database, progress);
            }
            verifyFiles(plan, root, replace);
            for (String relative : plan.files.keySet()) {
                progress.checkCanceled();
                Path target = root.resolve(relative);
                progress.setText2(relative);
                createParents(root, target.getParent(), createdDirectories);
                if ((replace || isLanguageResource(relative)) && Files.isRegularFile(target,
                        LinkOption.NOFOLLOW_LINKS)) {
                    if (isLanguageResource(relative)) {
                        mergeLanguageResource(target, staging.resolve(relative), replace);
                    }
                    Path prior = Files.createTempFile(staging, "prior-", ".backup");
                    Files.move(target, prior, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    replacedFiles.put(target, prior);
                }
                Files.move(staging.resolve(relative), target);
                installed.add(target);
            }
            progress.checkCanceled();
            if (database != null) {
                committing = true;
                progress.setText2("提交数据库注册事务");
                database.commit();
            }
        } catch (Exception | Error error) {
            error.printStackTrace();
            logError(error.toString(), error);

            failure = error;
            if (transactionStarted && !committing) {
                try {
                    database.rollback();
                } catch (SQLException rollback) {
                    rollback.printStackTrace();
                    logError(rollback.toString(), rollback);
                    error.printStackTrace();
                    error.addSuppressed(rollback);
                }
            }
            if (committing) {
                throw new SQLException("数据库提交结果待核对。请核对功能编码 " + plan.request.code
                        + "、输出文件和 register.sql 后再重试。\n" + root
                        + (replacedFiles.isEmpty() ? "" : "\n旧文件备份：" + staging), error);
            }
            removePaths(installed, error);
            for (Map.Entry<Path, Path> replaced : replacedFiles.entrySet()) {
                try {
                    Files.move(replaced.getValue(), replaced.getKey());
                } catch (IOException restore) {
                    error.addSuppressed(new IOException("恢复旧文件失败：" + replaced.getKey()
                            + "，备份位置：" + replaced.getValue(), restore));
                }
            }
            removePaths(createdDirectories, error);
            throw error;
        } finally {
            try (Stream<Path> paths = Files.walk(staging)) {
                List<Path> temporary =
                        paths.sorted(Collections.reverseOrder()).collect(java.util.stream.Collectors.toList());
                for (Path path : temporary) {
                    if (failure != null && !path.equals(staging) && replacedFiles.containsValue(path)) {
                        continue;
                    }
                    if (path.equals(staging) && failure != null
                            && replacedFiles.values().stream().anyMatch(Files::exists)) {
                        continue;
                    }
                    delete(path, failure);
                }
            } catch (IOException cleanup) {
                if (failure != null) failure.addSuppressed(cleanup);
                else logError("清理临时发布文件失败", cleanup);
            }
        }
    }

    private static boolean isLanguageResource(String relative) {
        return relative.startsWith("resources/lang/") && relative.endsWith(".properties");
    }

    private static void mergeLanguageResource(Path current, Path staged, boolean replace) throws IOException {
        String existingText = Files.readString(current, StandardCharsets.ISO_8859_1);
        String generatedText = Files.readString(staged, StandardCharsets.US_ASCII);
        var existing = new java.util.Properties();
        var generated = new java.util.Properties();
        existing.load(new java.io.StringReader(existingText));
        generated.load(new java.io.StringReader(generatedText));
        for (String key : generated.stringPropertyNames()) {
            if (!replace && existing.containsKey(key)
                    && !generated.getProperty(key).equals(existing.getProperty(key))) {
                throw new IOException("多语资源编码已存在：" + key + " · " + current);
            }
        }
        if (!generated.entrySet().stream().allMatch(entry -> entry.getValue().equals(existing.get(entry.getKey())))) {
            String separator = existingText.endsWith("\n") ? "" : "\n";
            Files.writeString(staged, existingText + separator + generatedText, StandardCharsets.ISO_8859_1);
        } else {
            Files.writeString(staged, existingText, StandardCharsets.ISO_8859_1);
        }
    }

    private static void removeRegistrations(BmfSwingNodePlan plan, Connection database,
                                            ProgressIndicator progress) throws SQLException {
        Set<String> seen = new LinkedHashSet<>();
        for (int index = plan.rows.size() - 1; index >= 0; index--) {
            progress.checkCanceled();
            var row = plan.rows.get(index);
            if (!seen.add(row.table)) continue;
            progress.setText2("清理旧注册 · " + row.table);
            // 与导出 delete.sql 共用同一套业务编码定位条件，官方 HOME / 旧插件发布的行也能命中。
            Map<String, String> target = row.deleteTarget(plan.dialect);
            String sql = com.air.nc5dev.util.template.CodeTemplates.render("bmf/generate_nc6/sql/delete-record.sql",
                    Map.of("table", target.get("table"), "pk", target.get("pk"), "where", target.get("where")));
            try (PreparedStatement statement = database.prepareStatement(sql)) {
                statement.setQueryTimeout(SQL_TIMEOUT_SECONDS);
                statement.executeUpdate();
            } catch (SQLException error) {
                error.printStackTrace();
                logError(error.toString(), error);
                throw new SQLException("清理旧注册失败：" + row.table + " / " + target.get("where"),
                        error.getSQLState(), error.getErrorCode(), error);
            }
        }
    }

    private static void insertRows(BmfSwingNodePlan plan, Connection connection, ProgressIndicator progress)
            throws SQLException {
        int index = 0;
        for (BmfSwingNodePlan.Row row : plan.rows) {
            progress.checkCanceled();
            index++;
            progress.setText2("执行 " + index + "/" + plan.rows.size() + " · " + row.table);
            try (PreparedStatement statement = connection.prepareStatement(row.insert())) {
                statement.setQueryTimeout(SQL_TIMEOUT_SECONDS);
                int parameter = 0;
                for (Object value : row.columns.values()) statement.setObject(++parameter, value);
                if (statement.executeUpdate() != 1) throw new SQLException("插入结果不是一条记录");
            } catch (SQLException error) {
                error.printStackTrace();
                logError(error.toString(), error);
                throw new SQLException("注册 SQL 第 " + index + " 条失败\n" + row.script(plan.dialect),
                        error.getSQLState(), error.getErrorCode(), error);
            }
        }
    }

    private static void createParents(Path root, Path directory, List<Path> created) throws IOException {
        Path current = root;
        for (Path part : root.relativize(directory)) {
            current = current.resolve(part);
            if (Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) continue;
            Files.createDirectory(current);
            created.add(current);
        }
    }

    private static void removePaths(List<Path> paths, Throwable failure) {
        for (int index = paths.size() - 1; index >= 0; index--) delete(paths.get(index), failure);
    }

    private static void delete(Path path, Throwable failure) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException cleanup) {
            if (failure != null) failure.addSuppressed(cleanup);
            else com.intellij.openapi.diagnostic.Logger.getInstance(BmfSwingNodePublish.class).warn(cleanup);
        }
    }
}
