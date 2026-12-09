package com.air.nc5dev.editor.hints;

import com.air.nc5dev.nccrequstsearch.RequestMappingItemProvider;
import com.air.nc5dev.util.Icons;
import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.air.nc5dev.vo.NCCActionInfoVO;
import com.intellij.codeInsight.hints.*;
import com.intellij.codeInsight.hints.presentation.InlayPresentation;
import com.intellij.codeInsight.hints.presentation.MouseButton;
import com.intellij.codeInsight.hints.presentation.PresentationFactory;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.xml.XmlTag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.io.File;
import java.util.*;

/**
 * action 配置 xml 的 <code>&lt;name&gt;</code> 行右边显示「鉴权 xml 文件名-appcode」，点击跳到鉴权 xml 里这个 action 所在行。 <br>
 * 参考 {@link NcUpmInlayHintProvider} 的「显示提示 + 点击跳转」交互；只查内存缓存，扫盘丢后台，不拖慢高亮。
 */
public class NcActionAuthInlayProvider implements InlayHintsProvider<NoSettings> {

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
                Project project = element.getProject();
                if (project.isDefault() || project.isDisposed()) {
                    return true;
                }

                VirtualFile file = psiFile.getVirtualFile();
                VirtualFile directory = file == null ? null : file.getParent();
                String folder = directory == null ? "" : directory.getName().toLowerCase(Locale.ROOT);
                boolean registration = folder.equals("action") || folder.equals("actions");
                boolean authorization = folder.equals("authorize") || folder.equals("authorizes");
                if (!registration && !authorization) {
                    return true;
                }
                NcActionInlayHintProvider.warmUp(project);
                if (registration && "clazz".equals(tag.getName()) && tag.getParent() instanceof XmlTag
                        && "action".equals(((XmlTag) tag.getParent()).getName())) {
                    String name = tag.getValue().getText().trim();
                    if (!name.isEmpty()) {
                        addJavaHint(tag, sink, project, List.of(name));
                    }
                }

                //方向一：action xml 的 <action><name>xxx</name></action> → 鉴权 xml
                if (registration && "name".equals(tag.getName())) {
                    PsiElement parent = tag.getParent();
                    if (!(parent instanceof XmlTag) || !"action".equals(((XmlTag) parent).getName())) {
                        return true;
                    }

                    //从同一个 <action> 里取 <clazz>，拿它反查 action/鉴权信息
                    XmlTag clazzTag = ((XmlTag) parent).findFirstSubTag("clazz");
                    String clazz = clazzTag == null ? "" : clazzTag.getValue().getText().trim();
                    if (clazz.isEmpty()) {
                        return true;
                    }

                    //<name> 里是原始点分 action 名，用来按 action 名索引补查其它来源的鉴权配置
                    String actionName = tag.getValue().getText().trim();
                    List<NCCActionInfoVO> authVos = findAuthVos(project, actionName);
                    if (authVos.isEmpty()) {
                        //缓存还是空的 → 后台扫一次；扫描过但这个类没有鉴权配置 → 什么都不显示
                        NcActionInlayHintProvider.warmUp(project);
                        return true;
                    }

                    //多个来源时和方向二保持一致，让用户一眼看出有几个候选
                    String text = describe(authVos.get(0))
                            + (authVos.size() == 1 ? "" : " +" + (authVos.size() - 1));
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

                //方向二：鉴权 xml 的 <action>pp.xxx.SomeAction</action> → 注册它的 action xml。 <br>
                //鉴权侧是纯文本；action xml 的 <action> 是容器，带 <name> 子标签，靠这个区分两个方向。
                if (authorization && "action".equals(tag.getName()) && tag.findFirstSubTag("name") == null
                        && tag.findFirstSubTag("clazz") == null && isAuthActionTag(tag)) {
                    String actionName = tag.getValue().getText().trim();
                    if (!actionName.isEmpty()) {
                        List<NCCActionInfoVO> actionVos = actionConfigVos(project, actionName);
                        if (actionVos.isEmpty()) {
                            //索引被 build 清掉后首次可能查不到 → 后台扫一次，扫完重启高亮刷新提示
                            NcActionInlayHintProvider.warmUp(project);
                        } else {
                            addJavaHint(tag, sink, project, actionVos.stream().map(NCCActionInfoVO::getClazz)
                                    .distinct().collect(java.util.stream.Collectors.toList()));
                            String text = describeActionConfig(actionVos.get(0))
                                    + (actionVos.size() == 1 ? "" : " +" + (actionVos.size() - 1));
                            String tooltip = actionConfigTooltip(actionVos);

                            PresentationFactory factory = getFactory();
                            InlayPresentation content = factory.seq(factory.icon(Icons.UPM), factory.text(text));
                            InlayPresentation withTip = factory.withTooltip(tooltip, content);
                            InlayPresentation clickable = factory.onClick(withTip, MouseButton.Left,
                                    (event, payload) -> {
                                openActionConfigOrChoose(project, actionVos);
                                return null;
                            });

                            sink.addInlineElement(tag.getTextRange().getEndOffset(), true, clickable);
                        }
                    }
                }
                return true;
            }

            private void addJavaHint(XmlTag tag, InlayHintsSink sink, Project project, List<String> classes) {
                var factory = getFactory();
                var hint = factory.onClick(factory.text(" Java 实现 "), MouseButton.Left, (event, payload) -> {
                    NcActionJavaTargets.open(project, classes);
                    return null;
                });
                sink.addInlineElement(tag.getTextRange().getEndOffset(), true, hint);
            }
        };
    }

    public static List<NCCActionInfoVO> findAuthVos(Project project, String actionName) {
        List<NCCActionInfoVO> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (NCCActionInfoVO vo : RequestMappingItemProvider.findByActionName(project, actionName)) {
            if (StringUtil.isBlank(vo.getXmlPath()) && !StringUtil.isBlank(vo.getAuthPath())
                    && seen.add(vo.getAuthPath() + "|" + vo.getAuth_row() + "|" + vo.getAuth_column())) {
                result.add(vo);
            }
        }
        result.sort(Comparator.comparingInt(NcActionAuthInlayProvider::sourceRank).reversed()
                .thenComparing(NCCActionInfoVO::getAuthPath));
        return result;
    }

    /**
     * 鉴权 xml 结构是 <code>&lt;authorizes&gt;&lt;authorize&gt;&lt;actions&gt;&lt;action&gt;点分名&lt;/action&gt;</code>。 <br>
     * 父标签必须是 actions、祖父标签必须是 authorize，避免把其它 xml 里同名的纯文本 action 误判成鉴权配置。
     */
    private static boolean isAuthActionTag(@NotNull XmlTag tag) {
        PsiElement parent = tag.getParent();
        if (!(parent instanceof XmlTag) || !"actions".equals(((XmlTag) parent).getName())) {
            return false;
        }
        PsiElement grandParent = parent.getParent();
        return grandParent instanceof XmlTag && "authorize".equals(((XmlTag) grandParent).getName());
    }

    /**
     * 按鉴权 xml 里的点分 action 名反查注册它的 action xml：只保留 action 类型且配了 xmlPath 的记录，
     * 同文件同行同列去重，再按来源优先级排序（工程 &gt; NCHOME 解压 &gt; NCHOME jar）。
     */
    public static void openRegistration(Project project, String name) {
        openActionConfigOrChoose(project, actionConfigVos(project, name));
    }

    private static List<NCCActionInfoVO> actionConfigVos(@NotNull Project project, @NotNull String actionName) {
        List<NCCActionInfoVO> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (NCCActionInfoVO vo : RequestMappingItemProvider.findByActionName(project, actionName)) {
            if (vo == null || vo.getType() != NCCActionInfoVO.TYPE_ACTION || StringUtil.isBlank(vo.getXmlPath())) {
                continue;
            }
            String path = vo.getXmlPath().trim();
            String key = path + "|" + vo.getRow() + "|" + vo.getColumn();
            if (!seen.add(key)) {
                continue;
            }
            result.add(vo);
        }
        //List.sort 是稳定排序，同级保持缓存里原有顺序
        result.sort((a, b) -> Integer.compare(sourceRank(b), sourceRank(a)));
        return result;
    }

    /**
     * 来源优先级：工程源码 3，NCHOME 解压 2，NCHOME jar 1，其它 0。
     */
    private static int sourceRank(@NotNull NCCActionInfoVO vo) {
        if (vo.getFrom() == NCCActionInfoVO.FROM_SRC) {
            return 3;
        }
        if (vo.getFrom() == NCCActionInfoVO.FROM_HOME) {
            return isJarPath(StringUtil.isBlank(vo.getXmlPath()) ? vo.getAuthPath() : vo.getXmlPath()) ? 1 : 2;
        }
        return 0;
    }

    /**
     * jar 内的配置路径形如 "xx.jar/yyconfig/a.xml"，和 NCHOME 解压目录区分开。
     */
    private static boolean isJarPath(@Nullable String path) {
        return !StringUtil.isBlank(path) && path.toLowerCase(Locale.ROOT).contains(".jar");
    }

    /**
     * 跳转列表/tooltip 里显示的来源标注
     */
    @NotNull
    private static String sourceLabel(@NotNull NCCActionInfoVO vo) {
        int rank = sourceRank(vo);
        if (rank == 3) {
            return "（工程）";
        }
        if (rank == 2) {
            return "（NCHOME解压）";
        }
        if (rank == 1) {
            return "（NCHOME-jar）";
        }
        return "";
    }

    /**
     * 鉴权 xml 那一行右边的文字：action xml 文件名[-label]，多个时后面追加 "+N"。
     */
    @NotNull
    private static String describeActionConfig(@NotNull NCCActionInfoVO vo) {
        String file = StringUtil.get(fileName(vo.getXmlPath()));
        String label = oneLine(vo.getLabel());
        return label.isEmpty() ? file : file + "-" + label;
    }

    /**
     * 鼠标悬浮提示：列出每个 action xml 的文件名、来源和 URL，并说明点击行为。
     */
    @NotNull
    private static String actionConfigTooltip(@NotNull List<NCCActionInfoVO> vos) {
        StringBuilder sb = new StringBuilder("<html>");
        for (NCCActionInfoVO vo : vos) {
            sb.append("Action 配置: ").append(escape(StringUtil.get(fileName(vo.getXmlPath()))))
                    .append(sourceLabel(vo)).append("<br>");
            String url = oneLine(vo.getName());
            if (!url.isEmpty()) {
                sb.append("URL: ").append(escape(url)).append("<br>");
            }
        }
        sb.append("<font color='gray'>点击跳到注册该 action 的 xml 配置</font>");
        sb.append("</html>");
        return sb.toString();
    }

    /**
     * 点击后跳到 action xml：单个直接打开，多个弹 IDEA 标准列表；行列直接用 VO 里的 0-based 值。 <br>
     * findFile 只在点击时调用，不拖慢高亮；解析不到时用 path 兜底，由 chooser 在后台刷新 VFS 再解析。
     */
    private static void openActionConfigOrChoose(@NotNull Project project, @NotNull List<NCCActionInfoVO> vos) {
        if (project.isDisposed()) {
            return;
        }

        List<NcTargetChooser.Target> targets = new ArrayList<>();
        for (NCCActionInfoVO vo : vos) {
            String path = StringUtil.get(vo.getXmlPath());
            if (path.isEmpty()) {
                continue;
            }
            String detail = sourceLabel(vo) + " " + path;
            targets.add(new NcTargetChooser.Target(findFile(path), path,
                    vo.getRow(), vo.getColumn(), describeActionConfig(vo), detail));
        }

        if (targets.isEmpty()) {
            ProjectUtil.errorNotification("没有找到可打开的 Action 配置 xml。", project);
            return;
        }
        NcTargetChooser.openOrChoose(project, "打开 Action 配置", targets);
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
            sb.append("鉴权文件: ").append(escape(StringUtil.get(fileName(vo.getAuthPath()))))
                    .append(escape(sourceLabel(vo))).append("<br>");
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
    public static void openAuthOrChoose(@NotNull Project project, @NotNull List<NCCActionInfoVO> vos) {
        if (project.isDisposed()) {
            return;
        }

        List<NcTargetChooser.Target> targets = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<NCCActionInfoVO> ordered = new ArrayList<>(vos);
        ordered.sort(Comparator.comparingInt(NcActionAuthInlayProvider::sourceRank).reversed()
                .thenComparing(NCCActionInfoVO::getAuthPath));
        for (NCCActionInfoVO vo : ordered) {
            if (StringUtil.isBlank(vo.getAuthPath())) {
                continue;
            }
            String path = vo.getAuthPath();
            VirtualFile vf = findFile(vo.getAuthPath());
            String title = describe(vo);
            //lombok 对 auth_row/auth_column 生成的是 getAuth_row()/getAuth_column()
            //去重键用归一化路径，file 解析不到时也能正常工作
            String key = path + "|" + vo.getAuth_row() + "|" + vo.getAuth_column() + "|" + title;
            if (!seen.add(key)) {
                continue;
            }
            //和 UPM 的 toTargets 对齐：即使 VFS 纯读解析不到 file 也保留目标，
            //交给 NcTargetChooser 在后台线程刷新 VFS 后解析打开，避免 home/jar 里的鉴权配置被静默丢弃。
            String targetPath = vf == null ? path : vf.getPath();
            String detail = sourceLabel(vo) + " " + targetPath;
            targets.add(new NcTargetChooser.Target(vf, targetPath, vo.getAuth_row(), vo.getAuth_column(),
                    vf == null ? targetPath : title, detail));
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
