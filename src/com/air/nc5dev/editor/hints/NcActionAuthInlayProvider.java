package com.air.nc5dev.editor.hints;

import com.air.nc5dev.nccrequstsearch.RequestMappingItemProvider;
import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.Icons;
import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.air.nc5dev.vo.NCCActionInfoVO;
import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer;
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
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.xml.XmlTag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JPanel;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * action 配置 xml 的 <code>&lt;name&gt;</code> 行右边显示「鉴权 xml 文件名-appcode」，点击跳到鉴权 xml 里这个 action 所在行。 <br>
 * 参考 {@link NcUpmInlayHintProvider} 的「显示提示 + 点击跳转」交互；只查内存缓存，扫盘丢后台，不拖慢高亮。
 */
public class NcActionAuthInlayProvider implements InlayHintsProvider<NoSettings> {

    /**
     * 已经预热过的项目, key=project getBasePath()，保证每个项目只后台扫描一次
     */
    private static final Set<String> WARMING = ConcurrentHashMap.newKeySet();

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
                if (!(element instanceof XmlTag)) {
                    return true;
                }
                XmlTag tag = (XmlTag) element;
                if (!"name".equals(tag.getName())) {
                    return true;
                }
                PsiElement parent = tag.getParent();
                if (!(parent instanceof XmlTag) || !"action".equals(((XmlTag) parent).getName())) {
                    return true;
                }

                Project project = element.getProject();
                if (project.isDefault() || project.isDisposed()) {
                    return true;
                }

                //从同一个 <action> 里取 <clazz>，拿它反查 action/鉴权信息
                XmlTag clazzTag = ((XmlTag) parent).findFirstSubTag("clazz");
                String clazz = clazzTag == null ? "" : clazzTag.getValue().getText().trim();
                if (clazz.isEmpty()) {
                    return true;
                }

                List<NCCActionInfoVO> authVos = findAuthVos(project, clazz);
                if (authVos.isEmpty()) {
                    //缓存还是空的 → 后台扫一次；扫描过但这个类没有鉴权配置 → 什么都不显示
                    warmUp(project);
                    return true;
                }

                String text = describe(authVos.get(0));
                String tooltip = tooltip(authVos);

                PresentationFactory factory = getFactory();
                InlayPresentation content = factory.seq(factory.icon(Icons.UPM), factory.text(text));
                InlayPresentation withTip = factory.withTooltip(tooltip, content);
                InlayPresentation clickable = factory.onClick(withTip, MouseButton.Left, (event, payload) -> {
                    openAuthOrChoose(project, authVos);
                    return null;
                });

                sink.addInlineElement(tag.getTextRange().getEndOffset(), true, clickable);
                return true;
            }
        };
    }

    /**
     * 查这个类的鉴权信息：先走「按类名」索引；索引被 build 清掉后，降级从全量缓存 ALL_ACTIONS 里按 clazz 再筛一遍。 <br>
     * NCHOME 的 VO 一直在 ALL_ACTIONS 里，不会被 reloadProjectAction 清索引的操作影响，
     * 否则用户的 action xml 在 NCHOME 的 hotwebs/.../yyconfig 下时提示会「时灵时不灵」。
     */
    @NotNull
    private static List<NCCActionInfoVO> findAuthVos(@NotNull Project project, @NotNull String clazz) {
        List<NCCActionInfoVO> result = new ArrayList<>();
        for (NCCActionInfoVO vo : RequestMappingItemProvider.findByClass(project, clazz)) {
            if (hasAuth(vo)) {
                result.add(vo);
            }
        }
        if (!result.isEmpty()) {
            return result;
        }

        String key = RequestMappingItemProvider.getKey(project);
        if (key == null) {
            return result;
        }
        Map<String, NCCActionInfoVO> all = RequestMappingItemProvider.ALL_ACTIONS.get(key);
        if (CollUtil.isEmpty(all)) {
            return result;
        }

        String name = clazz.trim();
        //遍历 ConcurrentHashMap 时先拷贝一份再过滤，避免和其他线程写缓存相互干扰
        for (NCCActionInfoVO vo : new ArrayList<>(all.values())) {
            if (!hasAuth(vo) || vo.getClazz() == null) {
                continue;
            }
            if (name.equalsIgnoreCase(vo.getClazz().trim())) {
                result.add(vo);
            }
        }
        return result;
    }

    /**
     * 只有 action 类型、且配了鉴权 xml 的 VO 才显示提示
     */
    private static boolean hasAuth(@Nullable NCCActionInfoVO vo) {
        return vo != null && vo.getType() == NCCActionInfoVO.TYPE_ACTION && !StringUtil.isBlank(vo.getAuthPath());
    }

    /**
     * 首次没有缓存时预热：后台扫一次工程/NCHOME 里的 action 配置，扫完重启高亮把提示刷出来。 <br>
     * 走 initScan（幂等，首次会 loadNCHome），只调 reloadProjectAction 永远扫不到 NCHOME。 <br>
     * 不能在 collect 里同步扫，否则会卡住高亮线程。
     */
    private static void warmUp(@NotNull Project project) {
        String basePath = project.getBasePath();
        final String key = basePath == null ? "" : basePath;
        if (RequestMappingItemProvider.ALL_ACTIONS_BY_CLASS.containsKey(key)) {
            return;
        }
        if (DumbService.getInstance(project).isDumb()) {
            //索引没好，扫也扫不出来，等 smart 模式时再试
            return;
        }
        if (!WARMING.add(key)) {
            return;
        }

        new Task.Backgroundable(project, "扫描 NC action 配置...", false) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    //initScan 内部有 INITED_MAP 保护，首次会 loadNCHome 把 NCHOME 的配置也扫进来
                    RequestMappingItemProvider.getMe().initScan(project);
                } catch (Throwable e) {
                    //扫描失败就把标记去掉，下次编辑时还能再试
                    WARMING.remove(key);
                    LogUtil.infoAndHide("扫描 NC action 配置失败:" + e.getMessage());
                }
            }

            @Override
            public void onSuccess() {
                if (!project.isDisposed()) {
                    DaemonCodeAnalyzer.getInstance(project).restart();
                }
            }
        }.queue();
    }

    /**
     * 一行里的文字：「鉴权文件名-appcode」，比如 priceaudit_ext2_authorize.xml-priceaudit；appcode 为空只显示文件名。
     */
    @NotNull
    private static String describe(@NotNull NCCActionInfoVO vo) {
        String file = StringUtil.get(fileName(vo.getAuthPath()));
        String appcode = oneLine(vo.getAppcode());
        return appcode.isEmpty() ? file : file + "-" + appcode;
    }

    /**
     * 鼠标悬浮提示：列出鉴权文件、appcode，并说明点击行为。
     */
    @NotNull
    private static String tooltip(@NotNull List<NCCActionInfoVO> vos) {
        StringBuilder sb = new StringBuilder("<html>");
        for (NCCActionInfoVO vo : vos) {
            sb.append("鉴权文件: ").append(escape(StringUtil.get(fileName(vo.getAuthPath())))).append("<br>");
            if (!StringUtil.isBlank(vo.getAppcode())) {
                sb.append("appcode: ").append(escape(oneLine(vo.getAppcode()))).append("<br>");
            }
        }
        sb.append("<font color='gray'>点击跳到鉴权 xml 中该 action 所在行</font>");
        sb.append("</html>");
        return sb.toString();
    }

    /**
     * 一个 VO 可能对应多个鉴权 xml，用 IDEA 标准列表让用户选跳哪个。 <br>
     * row/column 都是 0-based，NcTargetChooser 内部走 ProjectUtil.openFile → LogicalPosition，直接传原值。
     */
    private static void openAuthOrChoose(@NotNull Project project, @NotNull List<NCCActionInfoVO> vos) {
        if (project.isDisposed()) {
            return;
        }

        List<NcTargetChooser.Target> targets = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (NCCActionInfoVO vo : vos) {
            if (StringUtil.isBlank(vo.getAuthPath())) {
                continue;
            }
            VirtualFile vf = findFile(vo.getAuthPath());
            if (vf == null) {
                continue;
            }
            String title = describe(vo);
            //lombok 对 auth_row/auth_column 生成的是 getAuth_row()/getAuth_column()
            String key = vf.getPath() + "|" + vo.getAuth_row() + "|" + vo.getAuth_column() + "|" + title;
            if (!seen.add(key)) {
                continue;
            }
            targets.add(new NcTargetChooser.Target(vf, vo.getAuth_row(), vo.getAuth_column(), title, vf.getPath()));
        }

        if (targets.isEmpty()) {
            ProjectUtil.errorNotification("没有找到可打开的鉴权配置 xml。", project);
            return;
        }
        NcTargetChooser.openOrChoose(project, "打开鉴权配置", targets);
    }

    /**
     * authPath → VirtualFile：工程 client 目录和 NCHOME 的 yyconfig 都支持；jar 内的配置走 jar:// URL。 <br>
     * 文件不在项目里、VFS 还没记录时刷新一次再找。
     */
    @Nullable
    private static VirtualFile findFile(@Nullable String path) {
        if (StringUtil.isBlank(path)) {
            return null;
        }

        VirtualFile vf = null;
        try {
            vf = VirtualFileManager.getInstance().findFileByNioPath(new File(path).toPath());
        } catch (Throwable ignore) {
            //不是本地文件路径 → 继续往下试
        }
        if (vf != null) {
            return vf;
        }

        if (path.toLowerCase(Locale.ROOT).contains(".jar")) {
            try {
                vf = VirtualFileManager.getInstance().findFileByUrl("jar://"
                        + path.replace("\\", "/").replace(".jar/", ".jar!/"));
            } catch (Throwable ignore) {
                //URL 不合法 → 继续往下试
            }
            if (vf != null) {
                return vf;
            }
        }

        try {
            File file = new File(path);
            if (file.isFile()) {
                return LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file);
            }
        } catch (Throwable ignore) {
            //刷新失败 → 放弃
        }
        return null;
    }

    @Nullable
    private static String fileName(@Nullable String path) {
        if (StringUtil.isBlank(path)) {
            return null;
        }
        String value = path.trim();
        int index = Math.max(value.lastIndexOf('/'), value.lastIndexOf('\\'));
        value = index < 0 ? value : value.substring(index + 1);
        return value.isEmpty() ? null : value;
    }

    /**
     * appcode 里可能带换行，内联提示里统一压成一行
     */
    @NotNull
    private static String oneLine(@Nullable String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\r", " ").replace("\n", " ").trim();
    }

    @NotNull
    private static String escape(@Nullable String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // --- 2021.2+ 样板方法，和 NcActionInlayHintProvider 保持一致 ---

    @NotNull
    @Override
    public NoSettings createSettings() {
        return new NoSettings();
    }

    @NotNull
    @Override
    public String getName() {
        return "NC Action鉴权配置提示";
    }

    @NotNull
    @Override
    public SettingsKey<NoSettings> getKey() {
        return new SettingsKey<>(this.getClass().getName());
    }

    @Nullable
    @Override
    public String getPreviewText() {
        return "<name>priceaudit_ext2</name>  priceaudit_ext2_authorize.xml-priceaudit";
    }

    @NotNull
    @Override
    public ImmediateConfigurable createConfigurable(@NotNull NoSettings settings) {
        return changeListener -> new JPanel();
    }

    @Override
    public boolean isLanguageSupported(@NotNull com.intellij.lang.Language language) {
        return "XML".equals(language.getID()) || "XML".equalsIgnoreCase(language.getDisplayName());
    }

    @Override
    public boolean isVisibleInSettings() {
        return false;
    }
}
