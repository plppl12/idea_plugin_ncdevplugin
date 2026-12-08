package com.air.nc5dev.listeners;

import cn.hutool.core.util.StrUtil;
import com.air.nc5dev.acion.ExportChangeCodeFilesAction;
import com.air.nc5dev.util.CollUtil;
import com.intellij.ide.projectView.PresentationData;
import com.intellij.ide.projectView.ProjectViewNode;
import com.intellij.ide.projectView.ProjectViewNodeDecorator;
import com.intellij.ide.util.treeView.PresentableNodeDescriptor.ColoredFragment;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.packageDependencies.ui.PackageDependenciesNode;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiJavaFile;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.LayeredIcon;
import com.intellij.ui.SimpleTextAttributes;

import javax.swing.Icon;
import java.awt.*;
import java.io.File;
import java.util.*;

/**
 * 项目树装饰：命中标品类的文件加提示颜色 + " *标品类" 文本，tooltip 汇总 NCHOME 副本与 MD5 一致情况。 <br>
 * 走 IDEA 自带的 ProjectViewNodeDecorator / PresentationData.addText 机制，不自造渲染器。 <br>
 * <br>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2026/1/22 0022 18:03
 * @project
 * @Version
 */
public class ProjectNodeDecorator implements ProjectViewNodeDecorator {
    public static SimpleTextAttributes tagStyle = SimpleTextAttributes.GRAYED_ATTRIBUTES;

    static {
        try {
            tagStyle = new SimpleTextAttributes(
                    SimpleTextAttributes.STYLE_SMALLER, // 让字体略小一点，更有层次感
                    new com.intellij.ui.JBColor(new Color(0, 120, 215), new Color(100, 150, 255)) // 适配明亮/黑暗模式
            );
        } catch (Throwable e) {
        }
    }

    /*** 标品类标记：文件名前面的橙色小圆点（明/暗两套橙），只动图标不动文件名，保留 VCS/git 状态色 ***/
    private static final Icon PRODUCT_DOT = new Icon() {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new com.intellij.ui.JBColor(new Color(0xE8, 0x8A, 0x00), new Color(0xFF, 0xB0, 0x40)));
                g2.fillOval(x, y, 6, 6);
            } finally {
                g2.dispose();
            }
        }

        @Override
        public int getIconWidth() {
            return 6;
        }

        @Override
        public int getIconHeight() {
            return 6;
        }
    };

    @Override
    public void decorate(ProjectViewNode<?> node, PresentationData data) {
        try {
            Project project = node.getProject();
            if (project == null) {
                return;
            }
            Object value = node.getValue();

            // 优先用节点自带的 VirtualFile，任何文件节点都能识别；拿不到再退回类/Java文件分支
            VirtualFile virtualFile = node.getVirtualFile();
            if (virtualFile == null) {
                if (value instanceof PsiClass) {
                    PsiClass pc = (PsiClass) value;
                    virtualFile = pc.getContainingFile() == null ? null : pc.getContainingFile().getVirtualFile();
                } else if (value instanceof PsiJavaFile) {
                    virtualFile = ((PsiJavaFile) value).getVirtualFile();
                }
            }
            if (virtualFile == null || virtualFile.isDirectory()) {
                return;
            }

            // 只做缓存查询/写入：loadFile 内部命中 infoMap 缓存即返回，不在此处做扫描
            ExportChangeCodeFilesAction.loadFile(project
                    , null
                    , new File(virtualFile.getPath())
                    , null
                    , null);

            String path = StrUtil.replaceChars(virtualFile.getPath(), new char[]{'\\', '/', File.separatorChar},
                    File.separator);
            Map<String, ExportChangeCodeFilesAction.FileInfoDTO> m =
                    ExportChangeCodeFilesAction.infoMap.get(project.getBasePath());
            ExportChangeCodeFilesAction.FileInfoDTO v = m == null ? null : m.get(path);
            if (v == null || CollUtil.isEmpty(v.getOrgins())) {
                return;
            }

            // 名字保持原样，保留 VCS/git 的修改状态颜色，只在图标左侧加橙色圆点 + 末尾追加灰色标签
            if (!hasProductTag(data)) {
                // 同一 PresentationData 被装饰多次时，圆点和标签都不重复加（否则圆点会一层层叠上去）
                Icon icon = data.getIcon(false) != null ? data.getIcon(false) : virtualFile.getFileType().getIcon();
                data.setIcon(withDot(icon));
                String fallbackName = value instanceof PsiClass ? ((PsiClass) value).getName() : virtualFile.getName();
                appendProductTag(data, fallbackName);
            }
            data.setTooltip(buildTooltip(data, v));
        } catch (Throwable ignore) {
        }
    }

    static void appendProductTag(PresentationData data, String fallbackName) {
        if (data.getColoredText().isEmpty()) {
            String name = StrUtil.blankToDefault(data.getPresentableText(), fallbackName);
            if (StrUtil.isNotBlank(name)) {
                Color foreground = data.getForcedTextForeground();
                data.addText(name, foreground == null ? SimpleTextAttributes.REGULAR_ATTRIBUTES
                        : new SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, foreground));
            }
        }
        data.addText(" *标品类", tagStyle);
    }

    /**
     * 在原文件图标左侧叠一个橙色圆点：圆点放最左、原图标右移 6+2，两者垂直居中。 <br>
     * LayeredIcon 会自动算出宽 = 6+2+base 宽、高 = max(base 高, 6)；base 为 null 时只返回圆点。
     */
    private static Icon withDot(Icon base) {
        if (base == null) {
            return PRODUCT_DOT;
        }
        int baseH = base.getIconHeight();
        int h = Math.max(baseH, 6);
        LayeredIcon layered = new LayeredIcon(2);
        layered.setIcon(PRODUCT_DOT, 0, 0, (h - 6) / 2);          // 圆点：index 0，位置 (0, (h-6)/2)
        layered.setIcon(base, 1, 6 + 2, (h - baseH) / 2);          // 原图标：index 1，位置 (6+2, (h-baseH)/2)
        return layered;
    }

    /**
     * 判断当前 PresentationData 是否已追加过 " *标品类" 标签，避免装饰多次时文本重复。
     */
    private static boolean hasProductTag(PresentationData data) {
        try {
            java.util.List<ColoredFragment> fragments = data.getColoredText();
            if (fragments == null) {
                return false;
            }
            for (ColoredFragment fragment : fragments) {
                if (fragment != null && fragment.getText() != null
                        && fragment.getText().contains("标品类")) {
                    return true;
                }
            }
        } catch (Throwable ignore) {
        }
        return false;
    }

    /**
     * tooltip：首行汇总 NCHOME 副本数与内容相同数，随后逐条列路径，MD5 一致的追加「（MD5 一致）」。
     */
    private static String buildTooltip(PresentationData data
            , ExportChangeCodeFilesAction.FileInfoDTO v) {
        Collection<VirtualFile> orgins = v.getOrgins();
        Set<String> identicalPaths = new HashSet<>();
        if (CollUtil.isNotEmpty(v.getIdenticalOrgins())) {
            for (VirtualFile f : v.getIdenticalOrgins()) {
                if (f != null) {
                    identicalPaths.add(f.getPath());
                }
            }
        }

        StringBuilder tip = new StringBuilder(256);
        tip.append("NCHOME 中有 ").append(orgins.size())
                .append(" 处，其中 ").append(identicalPaths.size()).append(" 处内容相同");
        String oldTip = StrUtil.blankToDefault(data.getTooltip(), "");
        if (!oldTip.isEmpty()) {
            tip.append('\n').append(oldTip);
        }
        for (VirtualFile of : orgins) {
            if (of == null) {
                continue;
            }
            tip.append('\n').append(of.getPath());
            if (identicalPaths.contains(of.getPath())) {
                tip.append("（MD5 一致）");
            }
        }
        return tip.toString();
    }

    @Override
    public void decorate(PackageDependenciesNode packageDependenciesNode
            , ColoredTreeCellRenderer coloredTreeCellRenderer) {

    }

    public void decorate(PackageDependenciesNode node, PresentationData data) {
        // 通常用于依赖视图，不需要可以留空
    }
}
