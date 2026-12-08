package com.air.nc5dev.editor.hints;

import com.air.nc5dev.acion.OpenIntefaceInNCHOMEUpmFileAction;
import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.Icons;
import com.air.nc5dev.vo.UpmFileVO;
import com.intellij.codeInsight.hints.FactoryInlayHintsCollector;
import com.intellij.codeInsight.hints.ImmediateConfigurable;
import com.intellij.codeInsight.hints.InlayHintsCollector;
import com.intellij.codeInsight.hints.InlayHintsProvider;
import com.intellij.codeInsight.hints.InlayHintsSink;
import com.intellij.codeInsight.hints.NoSettings;
import com.intellij.codeInsight.hints.SettingsKey;
import com.intellij.codeInsight.hints.presentation.InlayPresentation;
import com.intellij.codeInsight.hints.presentation.MouseButton;
import com.intellij.codeInsight.hints.presentation.PresentationFactory;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.psi.PsiAnonymousClass;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiIdentifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JPanel;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 类名后面显示一个可点击的提示「对方类简名 · 接口配置 xml 文件名」。 <br>
 * 1. 接口类、实现类都能命中 NCHOME 的 upm/xml/aop 缓存 → 显示 `SaleOrderImpl · saleorder.upm`，
 * 点一下打开配置文件并定位到对应行列（同一类命中多份配置时弹 IDEA 标准列表让用户选）；<br>
 * 项目启动后后台扫描，命中时在声明上方显示配置文件和实现类。
 * 这里只查内存缓存，不做磁盘扫描，所以不会拖慢高亮。
 */
public class NcUpmInlayHintProvider implements InlayHintsProvider<NoSettings> {

    @Override
    public InlayHintsCollector getCollectorFor(@NotNull PsiFile psiFile
            , @NotNull Editor editor
            , @NotNull NoSettings settings
            , @NotNull InlayHintsSink inlayHintsSink) {
        return createCollector(psiFile, editor, settings);
    }

    public InlayHintsCollector createCollector(@NotNull PsiFile psiFile
            , @NotNull Editor editor
            , @NotNull NoSettings settings) {
        return new FactoryInlayHintsCollector(editor) {
            @Override
            public boolean collect(@NotNull PsiElement element, @NotNull Editor editor, @NotNull InlayHintsSink sink) {
                if (!(element instanceof PsiClass)) {
                    return true;
                }
                PsiClass psiClass = (PsiClass) element;
                if (psiClass instanceof PsiAnonymousClass || psiClass.isAnnotationType()) {
                    return true;
                }
                PsiIdentifier identifier = psiClass.getNameIdentifier();
                if (identifier == null) {
                    return true;
                }
                Project project = element.getProject();
                if (project.isDefault() || project.isDisposed()) {
                    return true;
                }
                final String qualifiedName = psiClass.getQualifiedName();
                if (qualifiedName == null || qualifiedName.isEmpty()) {
                    return true;
                }

                // 缓存里接口名、实现类名都建了索引，所以接口类和实现类这里都能查到
                final Set<UpmFileVO> vos = OpenIntefaceInNCHOMEUpmFileAction.findInCache(project, qualifiedName);
                if (CollUtil.isEmpty(vos)) {
                    return true;
                }

                String text = " " + describe(vos);
                String tooltip = tooltip(vos, qualifiedName);

                PresentationFactory factory = getFactory();
                InlayPresentation content = factory.seq(factory.icon(Icons.UPM), factory.text(text));
                InlayPresentation withTip = factory.withTooltip(tooltip, content);
                InlayPresentation clickable = factory.onClick(withTip, MouseButton.Left, (event, payload) -> {
                    // 单个目标 NcTargetChooser 会直接打开，多个时弹 IDEA 标准列表让用户选
                    NcTargetChooser.openOrChoose(project, "选择要打开的 upm 配置", toTargets(vos));
                    return null;
                });

                sink.addBlockElement(identifier.getTextOffset(), false, true, 0, clickable);
                return true;
            }
        };
    }

    /**
     * 显示配置文件名和配置中的实现类全名，多个结果可点击选择。
     */
    @NotNull
    static String describe(@NotNull Set<UpmFileVO> vos) {
        UpmFileVO first = vos.stream().min(java.util.Comparator
                .comparing((UpmFileVO vo) -> vo.getType() == UpmFileVO.TYPE_AOP)
                .thenComparing(vo -> java.util.Objects.toString(vo.getPath(), ""))
                .thenComparingInt(UpmFileVO::getRow)).orElseThrow();
        String file = fileName(first.getPath());
        String text = file == null || file.isEmpty() ? "UPM" : file;
        String implementation = first.getImplName();
        if (implementation != null && !implementation.isBlank()) {
            text += " · " + implementation;
        }
        return vos.size() > 1 ? text + " +" + (vos.size() - 1) : text;
    }

    /**
     * tooltip 的 html 列表：每行带上「接口 → 实现」、[模块]、配置文件名和 public/private。
     */
    @NotNull
    private static String tooltip(@NotNull Set<UpmFileVO> vos, @NotNull String qualifiedName) {
        StringBuilder sb = new StringBuilder("<html>NCHOME 中有 " + vos.size() + " 处 upm/aop 配置（点击打开）：<br>");
        int i = 0;
        for (UpmFileVO vo : vos) {
            if (i++ >= 8) {
                sb.append("…");
                break;
            }
            sb.append("• ");
            String itf = simpleNameOrNull(vo.getInterfaceName());
            String impl = simpleNameOrNull(vo.getImplName());
            if (itf != null) {
                sb.append(escape(itf));
            }
            if (itf != null && impl != null) {
                sb.append(" → ");
            }
            if (impl != null) {
                sb.append(escape(impl));
            }
            if (vo.getModule() != null && !vo.getModule().isEmpty()) {
                sb.append(" <font color='gray'>[").append(escape(vo.getModule())).append("]</font>");
            }
            String file = fileName(vo.getPath());
            if (file != null && !file.isEmpty()) {
                sb.append(" <font color='gray'>").append(escape(file)).append("</font>");
            }
            if (vo.getTag() != null && !vo.getTag().isEmpty()) {
                sb.append(" <font color='gray'>(").append(escape(vo.getTag())).append(")</font>");
            }
            sb.append("<br>");
        }
        sb.append("</html>");
        return sb.toString();
    }

    /**
     * 把缓存里的配置转成可跳转目标。优先解析 VirtualFile；NCHOME 在项目外、文件没进 VFS 时，
     * 也保留原始路径交给 {@link NcTargetChooser} 兜底打开，避免"点击没反应"。
     */
    @NotNull
    private static List<NcTargetChooser.Target> toTargets(@NotNull Set<UpmFileVO> vos) {
        List<NcTargetChooser.Target> targets = new ArrayList<>(vos.size());
        for (UpmFileVO vo : vos) {
            String path = vo.getPath();
            if (path == null || path.isEmpty()) {
                continue;
            }
            File ioFile = new File(path);
            VirtualFile file = null;
            try {
                file = VirtualFileManager.getInstance().findFileByNioPath(ioFile.toPath());
            } catch (Throwable ignore) {
            }
            if (file == null) {
                try {
                    // NCHOME 在项目外，文件第一次没进 VFS 时刷新一次再找
                    file = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(ioFile);
                } catch (Throwable ignore) {
                }
            }
            // 解析不到 VirtualFile 也保留目标：title 用路径，NcTargetChooser.open 会走字符串兜底打开。
            // 这样即使文件没进 VFS，点击仍能打开（至少用系统默认程序），不会再"点了没反应"。
            String title = file == null ? path : file.getPresentableUrl();
            // row / column 都是 0-based，ProjectUtil.openFile 内部直接 new LogicalPosition，不要 +1
            targets.add(new NcTargetChooser.Target(file, path, vo.getRow(), vo.getColumn()
                    , title, detail(vo)));
        }
        return targets;
    }

    /**
     * 列表里显示的次要信息：`ISaleOrder → SaleOrderImpl [nc_mall]`。
     */
    @Nullable
    private static String detail(@NotNull UpmFileVO vo) {
        StringBuilder sb = new StringBuilder();
        String itf = simpleNameOrNull(vo.getInterfaceName());
        String impl = simpleNameOrNull(vo.getImplName());
        if (itf != null) {
            sb.append(itf);
        }
        if (itf != null && impl != null) {
            sb.append(" → ");
        }
        if (impl != null) {
            sb.append(impl);
        }
        if (vo.getModule() != null && !vo.getModule().isEmpty()) {
            sb.append(" [").append(vo.getModule()).append("]");
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    @Nullable
    private static String simpleNameOrNull(@Nullable String qualifiedName) {
        if (qualifiedName == null || qualifiedName.isEmpty()) {
            return null;
        }
        return simpleName(qualifiedName);
    }

    @NotNull
    private static String simpleName(@NotNull String qualifiedName) {
        int index = qualifiedName.lastIndexOf('.');
        return index < 0 ? qualifiedName : qualifiedName.substring(index + 1);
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

    // --- 2021.2+ 样板方法，和 ProductFileInlayHintProvider 保持一致 ---

    @NotNull
    @Override
    public NoSettings createSettings() {
        return new NoSettings();
    }

    @NotNull
    @Override
    public String getName() {
        return "NC接口UPM配置提示";
    }

    @NotNull
    @Override
    public SettingsKey<NoSettings> getKey() {
        return new SettingsKey<>(this.getClass().getName());
    }

    @Nullable
    @Override
    public String getPreviewText() {
        return "public interface ISaleOrder  SaleOrderImpl · saleorder.upm";
    }

    @NotNull
    @Override
    public ImmediateConfigurable createConfigurable(@NotNull NoSettings settings) {
        return changeListener -> new JPanel();
    }

    @Override
    public boolean isLanguageSupported(@NotNull com.intellij.lang.Language language) {
        return language.getID().equals("JAVA")
                || language.getDisplayName().equalsIgnoreCase("Java");
    }

    @Override
    public boolean isVisibleInSettings() {
        return false;
    }
}
