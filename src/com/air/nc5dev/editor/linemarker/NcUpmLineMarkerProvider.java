package com.air.nc5dev.editor.linemarker;

import com.air.nc5dev.acion.OpenIntefaceInNCHOMEUpmFileAction;
import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.Icons;
import com.air.nc5dev.vo.UpmFileVO;
import com.intellij.codeInsight.daemon.LineMarkerInfo;
import com.intellij.codeInsight.daemon.LineMarkerProvider;
import com.intellij.openapi.editor.markup.GutterIconRenderer;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiAnonymousClass;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiIdentifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 在 Java 类/接口的行号槽上显示一个「UPM」图标：<br>
 * 1. 已经在 NCHOME 的 upm/xml/aop 里找到配置的类/接口 → 显示图标，tooltip 列出实现类，点击直接打开配置文件；<br>
 * 2. 还没扫描过 NCHOME 时，接口上也会显示图标，点击即开始扫描（扫描一次后缓存），避免"功能藏在菜单里"。 <br>
 * 只做缓存查表，不在这里做磁盘扫描，所以不会拖慢代码高亮。
 */
public class NcUpmLineMarkerProvider implements LineMarkerProvider {

    private static final int MAX_TOOLTIP_ITEMS = 6;

    @Nullable
    @Override
    public LineMarkerInfo<?> getLineMarkerInfo(@NotNull PsiElement element) {
        if (!(element instanceof PsiClass)) {
            return null;
        }
        PsiClass psiClass = (PsiClass) element;
        if (psiClass instanceof PsiAnonymousClass || psiClass.isAnnotationType()) {
            return null;
        }
        PsiIdentifier identifier = psiClass.getNameIdentifier();
        if (identifier == null) {
            return null;
        }
        Project project = psiClass.getProject();
        if (project.isDefault() || project.isDisposed()) {
            return null;
        }
        final String qualifiedName = psiClass.getQualifiedName();
        if (qualifiedName == null || qualifiedName.isEmpty()) {
            return null;
        }

        final Set<UpmFileVO> vos = OpenIntefaceInNCHOMEUpmFileAction.findInCache(project, qualifiedName);
        final boolean initialized = OpenIntefaceInNCHOMEUpmFileAction.isInitialized(project);
        if (CollUtil.isEmpty(vos)) {
            // 扫描过还是没找到 → 不显示，避免满屏图标
            if (initialized || !psiClass.isInterface()) {
                return null;
            }
        }

        final String tooltip = buildTooltip(psiClass, qualifiedName, vos, initialized);
        return new LineMarkerInfo<>(psiClass, identifier.getTextRange(), Icons.UPM,
                ignored -> tooltip,
                (mouseEvent, target) -> OpenIntefaceInNCHOMEUpmFileAction.openUpmOf(
                        target.getProject(), Collections.singletonList(qualifiedName)),
                GutterIconRenderer.Alignment.LEFT);
    }

    private static String buildTooltip(@NotNull PsiClass psiClass, @NotNull String qualifiedName,
                                       @NotNull Set<UpmFileVO> vos, boolean initialized) {
        StringBuilder sb = new StringBuilder("<html>");
        if (CollUtil.isEmpty(vos)) {
            sb.append("在 NCHOME 的 upm/aop 配置里查找 ").append(escape(shortName(psiClass))).append("<br>");
            sb.append("<i>点一下开始扫描（只扫描一次，之后点图标直接打开）</i>");
        } else {
            sb.append("NCHOME 中有 ").append(vos.size()).append(" 处配置（点击打开）<br>");
            sb.append("<b>").append(escape(shortName(psiClass))).append("</b><br>");
            int i = 0;
            for (UpmFileVO vo : vos) {
                if (i++ >= MAX_TOOLTIP_ITEMS) {
                    sb.append("… 还有 ").append(vos.size() - MAX_TOOLTIP_ITEMS).append(" 处");
                    break;
                }
                String impl = vo.getImplName();
                if (impl != null && impl.equals(qualifiedName)) {
                    impl = vo.getInterfaceName();
                }
                sb.append("• ");
                if (impl != null && !impl.isEmpty()) {
                    sb.append(escape(impl)).append(" ");
                }
                String module = vo.getModule();
                if (module != null && !module.isEmpty()) {
                    sb.append("<font color='gray'>[").append(escape(module)).append("]</font> ");
                }
                String fileName = fileName(vo.getPath());
                if (fileName != null) {
                    sb.append("<font color='gray'>").append(escape(fileName)).append("</font>");
                }
                sb.append("<br>");
            }
            if (initialized) {
                sb.append("<i>点击可在编辑器中打开配置文件</i>");
            }
        }
        sb.append("</html>");
        return sb.toString();
    }

    @NotNull
    private static String shortName(@NotNull PsiClass psiClass) {
        String name = psiClass.getName();
        return name == null ? "?" : name;
    }

    @Nullable
    private static String fileName(@Nullable String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        int index = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return index < 0 ? path : path.substring(index + 1);
    }

    @NotNull
    private static String escape(@Nullable String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /**
     * 便于将来扩展：返回所有命中的 upm 配置（菜单/调试用）。
     */
    @NotNull
    public static List<UpmFileVO> collect(@Nullable PsiClass psiClass) {
        if (psiClass == null || psiClass.getQualifiedName() == null) {
            return Collections.emptyList();
        }
        return new ArrayList<>(OpenIntefaceInNCHOMEUpmFileAction.findInCache(
                psiClass.getProject(), psiClass.getQualifiedName()));
    }
}
