package com.air.nc5dev.editor.database;

import com.air.nc5dev.util.NCPropXmlUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.SimpleListCellRenderer;

import java.util.List;

public final class DatabaseTargetPicker extends ComboBox<NCDataSourceVO> {
    public DatabaseTargetPicker(Project project) {
        List<NCDataSourceVO> sources = NCPropXmlUtil.readDataSources(project);
        int index = NCPropXmlUtil.getDefaultDataSourceIndex(project, sources);
        NCDataSourceVO preferred = index < 0 ? null : sources.get(index);
        sources.stream().filter(source -> dialect(source) != null).forEach(this::addItem);
        setSelectedItem(dialect(preferred) != null ? preferred : getItemCount() == 1 ? getItemAt(0) : null);
        setRenderer(SimpleListCellRenderer.create(
                getItemCount() == 0 ? "NC HOME 中没有受支持的数据源" : "请选择数据源",
                DatabaseTargetPicker::label));
        setEnabled(getItemCount() != 0);
    }

    public NCDataSourceVO source() {
        return (NCDataSourceVO) getSelectedItem();
    }

    public static DatabaseDialect dialect(NCDataSourceVO source) {
        return source == null ? null : DatabaseDialect.fromUrl(source.getDatabaseUrl());
    }

    public static String label(NCDataSourceVO source) {
        String target = source.getDatabaseUrl().trim().split("[?;]", 2)[0];
        int descriptor = target.lastIndexOf('@');
        int protocol = target.indexOf("://");
        if (descriptor >= 0) target = target.substring(descriptor + 1);
        else if (protocol >= 0) target = target.substring(protocol + 3);
        else target = "";
        return source.getDataSourceName() + " (" + dialect(source) + " · " + source.getUser()
                + (target.isEmpty() ? "" : " @ " + target) + ")";
    }
}
