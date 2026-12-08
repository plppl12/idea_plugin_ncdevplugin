package com.air.nc5dev.acion;

import cn.hutool.core.collection.CollUtil;
import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.ui.compoment.SimpleDialog;
import com.air.nc5dev.ui.compoment.SimpleListJBTable;
import com.air.nc5dev.util.NCPropXmlUtil;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.intellij.openapi.actionSystem.AnActionEvent;

import java.awt.Dimension;
import java.io.IOException;
import java.util.List;

/**
 * 显示home里配置的NC的用户和密码列表 <br>
 * 表格每个单元格都可以编辑（双击进入编辑可选中文字），并支持 Ctrl+C / 右键复制，方便把密码拿走用。
 *
 * @Author 唐粟 Email: 209308343@qq.com
 * @Description
 * @Date 2020/11/9 10:56
 **/
public class ShowNCDBUserListAction extends AbstractIdeaAction {
    @Override
    protected void doHandler(AnActionEvent e) throws IOException {
        NCPropXmlUtil.loadConfFromFile(ProjectNCConfigUtil.getNCHomePath(e.getProject()));
        List<NCDataSourceVO> ds = NCPropXmlUtil.getDataSourceVOS(e.getProject());
        if (CollUtil.isEmpty(ds)) {
            LogUtil.info("没有找到数据源列表,请配置NCHOME和NC的数据源!");
            return;
        }

        SimpleListJBTable<NCDataSourceVO> table = SimpleListJBTable.of(ds);
        // 只让界面可编辑（不会回写数据），双击即可选中单元格里的文字复制；Ctrl+C / 右键也能复制
        table.setCellsEditable(true);
        table.setPreferredScrollableViewportSize(new Dimension(1100, 420));

        new SimpleDialog(e.getProject(), "数据源和密码列表（单元格可直接编辑、可复制）", table).show();
    }
}
