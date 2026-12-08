package com.air.nc5dev.ui.listener;

import com.air.nc5dev.ui.ResetNCUserPassWordPanel;
import com.air.nc5dev.util.ProjectNCConfigUtil;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;

/**
 * <br/>
 * <br/>
 * <br/>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2020/11/23 16:01
 * @project
 * @Version
 */
public class Nc6xSelectRootXmlPathListener implements ActionListener {
    private ResetNCUserPassWordPanel panel;

    public Nc6xSelectRootXmlPathListener(ResetNCUserPassWordPanel panel) {
        this.panel = panel;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        // 统一文件选择框：xml 过滤、NC HOME/ierp 起始目录。 <br>
        java.nio.file.Path picked = com.air.nc5dev.util.FilePickUtil.chooseFile(null, "请选择xml文件:",
                new File(ProjectNCConfigUtil.getNCHomePath() + File.separatorChar + "ierp"), "*.xml", "xml");
        if (picked == null || !java.nio.file.Files.isRegularFile(picked)) {
            return;
        }

        panel.textField_nc6x_rootuserXmlPath.setText(picked.toAbsolutePath().toString());

        panel.reloadNc6RootXml();
    }
}
