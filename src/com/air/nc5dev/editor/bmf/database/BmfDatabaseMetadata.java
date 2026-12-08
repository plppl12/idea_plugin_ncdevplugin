package com.air.nc5dev.editor.bmf.database;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;

import com.air.nc5dev.util.NCPropXmlUtil;
import com.air.nc5dev.util.jdbc.ConnectionUtil;
import com.air.nc5dev.util.meta.database.MetaBFMReadFromDatabaseUtil;
import com.air.nc5dev.util.meta.xml.MetaAggVOConvertToXmlUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.air.nc5dev.vo.meta.ComponentDTO;
import com.intellij.openapi.project.Project;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public final class BmfDatabaseMetadata {
    private BmfDatabaseMetadata() {
    }

    public static NCDataSourceVO defaultSource(Project project) {
        List<NCDataSourceVO> sources = NCPropXmlUtil.readDataSources(project);
        int selected = NCPropXmlUtil.getDefaultDataSourceIndex(project, sources);
        return selected < 0 ? null : sources.get(selected);
    }

    static String componentVersion(Connection connection, String id) throws SQLException {
        try (var statement = connection.prepareStatement("select version from md_component where id=?")) {
            statement.setString(1, id);
            try (var rows = statement.executeQuery()) {
                return rows.next() ? rows.getString(1) : null;
            }
        }
    }

    // 先检查组件版本，再沿用元数据导出器读取完整结构。此流程只查询数据库。
    // Check the component version before loading its structure with the metadata exporter. This path only reads the
    // database.
    public static Snapshot newerSnapshot(Project project, NCDataSourceVO source, String id, long fileVersion) throws Exception {
        Snapshot snapshot = snapshot(project, source, id);
        return snapshot.version <= fileVersion ? new Snapshot(snapshot.version, null) : snapshot;
    }

    /**
     * 始终导出完整数据库快照，供字段级差异对比使用；版本是否更新由调用方判断。
     * Always export the full snapshot for field-level diffing; the caller decides whether the version is newer.
     */
    public static Snapshot snapshot(Project project, NCDataSourceVO source, String id) throws Exception {
        try (Connection connection = ConnectionUtil.getConn(source)) {
            MetaBFMReadFromDatabaseUtil reader = new MetaBFMReadFromDatabaseUtil(connection);
            ComponentDTO component = reader.queryVO(id);
            if (component == null) throw new SQLException("数据库中未找到相同组件 ID：" + id);
            long version = versionNumber(component.getVersion(), "数据库");
            var exported = new MetaAggVOConvertToXmlUtil(reader.queryVOAgg(component, project)).toBmf();
            return new Snapshot(version, BmfCanvasDocument.read(exported.asXML()));
        }
    }

    public static long versionNumber(String value, String source) {
        try {
            long number = Long.parseLong(value.trim());
            if (number >= 0 && number < Long.MAX_VALUE) return number;
        } catch (NumberFormatException | NullPointerException ignored) {
        }
        throw new IllegalArgumentException(source + "的组件版本无法识别：" + value);
    }

    public static final class Snapshot {
        public final long version;
        public final BmfCanvasDocument document;

        Snapshot(long version, BmfCanvasDocument document) {
            this.version = version;
            this.document = document;
        }
    }
}
