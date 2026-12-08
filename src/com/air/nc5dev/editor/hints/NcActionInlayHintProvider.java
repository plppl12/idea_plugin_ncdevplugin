package com.air.nc5dev.editor.hints;

import com.air.nc5dev.nccrequstsearch.RequestMappingItemProvider;
import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.Icons;
import com.air.nc5dev.util.NCCActionRefreshUtil;
import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.idea.LogUtil;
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
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.popup.JBPopup;
import com.intellij.openapi.ui.popup.JBPopupFactory;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Action 路径与功能名称显示在类声明上方，点击可跳转到注册配置。 <br>
 * 1. 类在 META-INF/*.xml、client/yyconfig/modules/** 里注册了 action/upm → 显示 URL，点一下跳到对应的 xml；<br>
 * 2. 还没扫描过 → 后台扫一次工程配置，扫完自动重跑高亮。 <br>
 * 这里只查内存缓存（{@link RequestMappingItemProvider#ALL_ACTIONS_BY_CLASS}），
 * 扫盘都丢到后台任务里，所以不会拖慢高亮。
 */
public class NcActionInlayHintProvider implements InlayHintsProvider<NoSettings> {

    /**
     * 已经预热过的项目, key=project getBasePath()，保证每个项目只后台扫描一次
     */
    private static final Set<String> WARMING = ConcurrentHashMap.newKeySet();

    /**
     * 一行里显示的名称最多多少个字，太长就截断，避免挡住代码
     */
    private static final int MAX_LABEL_LENGTH = 30;

    /**
     * 缓存里的 name 里可能出现的 path 前缀，用来把 host（IP:端口）和 path 分开
     */
    private static final String[] URL_PATH_PREFIXES = {"/nccloud/", "/servlet/", "/service/"};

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

                List<NCCActionInfoVO> vos = RequestMappingItemProvider.findByClass(project, qualifiedName);
                if (CollUtil.isEmpty(vos)) {
                    // 缓存还是空的 → 后台扫一次；已经有缓存只是这个类没注册 → 什么都不显示
                    warmUp(project);
                    return true;
                }

                //同一个 URL 只显示一次（一个 URL 可能在多个 xml 里重复配置）
                Map<String, NCCActionInfoVO> byUrl = new LinkedHashMap<>();
                for (NCCActionInfoVO vo : vos) {
                    String url = StringUtil.get(vo.getName());
                    if (url.isEmpty() || byUrl.containsKey(url)) {
                        continue;
                    }
                    byUrl.put(url, vo);
                }
                if (byUrl.isEmpty()) {
                    return true;
                }
                final List<NCCActionInfoVO> targets = new ArrayList<>(byUrl.values());

                String text = describe(targets);
                String tooltip = tooltip(targets);

                PresentationFactory factory = getFactory();
                boolean action = targets.get(0).getType() == NCCActionInfoVO.TYPE_ACTION;
                InlayPresentation content = action ? factory.text(text)
                        : factory.seq(factory.icon(Icons.UPM), factory.text(text));
                InlayPresentation withTip = factory.withTooltip(tooltip, content);
                InlayPresentation clickable = factory.onClick(withTip, MouseButton.Left, (event, payload) -> {
                    // 只有一处注册直接跳；多处注册弹 IDEA 标准列表让用户选跳哪个 xml
                    openOrChoose(project, buildTargets(targets));
                    return null;
                });

                if (action) {
                    sink.addBlockElement(identifier.getTextOffset(), false, true, 0, clickable);
                } else {
                    sink.addInlineElement(identifier.getTextRange().getEndOffset(), true, clickable);
                }
                return true;
            }
        };
    }

    /**
     * 首次没有缓存时预热：后台扫描一次项目里的 action/upm 配置，扫完重启高亮把提示刷出来。 <br>
     * 注意不能在这里同步扫，否则会卡住高亮线程。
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

        new Task.Backgroundable(project, "扫描 NC action/upm 配置...", false) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    NCCActionRefreshUtil.reloadProjectAction(project);
                } catch (Throwable e) {
                    //扫描失败就把标记去掉，下次编辑时还能再试
                    WARMING.remove(key);
                    LogUtil.infoAndHide("扫描 NC action/upm 配置失败:" + e.getMessage());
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
     * 一行里显示的文字： <br>
     * Action 显示相对路径与功能名称；其他注册类型显示类型名和 XML 文件名。 <br>
     * 有多个不同 URL 时末尾加 +N。
     */
    @NotNull
    private static String describe(@NotNull List<NCCActionInfoVO> vos) {
        NCCActionInfoVO first = vos.get(0);
        String url = actionPath(first.getName());
        String file = StringUtil.get(fileName(first.getXmlPath()));
        StringBuilder sb = new StringBuilder(first.getType() == NCCActionInfoVO.TYPE_ACTION ? "" : " ");
        if (url.isEmpty()) {
            //连 path 都拿不到 → 和 UPM/Servlet 一样显示「类型 · xml 文件名」
            sb.append(typeName(first.getType())).append(" · ").append(file);
        } else if (first.getType() == NCCActionInfoVO.TYPE_ACTION) {
            sb.append(url);
            String label = oneLine(first.getLabel());
            if (!label.isEmpty()) {
                sb.append(" · ").append(label.length() > MAX_LABEL_LENGTH
                        ? label.substring(0, MAX_LABEL_LENGTH) + "…" : label);
            }
        } else {
            sb.append(typeName(first.getType())).append(" · ").append(file);
        }

        if (vos.size() > 1) {
            sb.append(" +").append(vos.size() - 1);
        }
        return sb.toString();
    }

    static String actionPath(@Nullable String name) {
        String url = StringUtil.get(name).trim();
        int scheme = url.indexOf("://");
        int start = scheme >= 0 ? scheme + 3 : url.startsWith("//") ? 2 : 0;
        int separator = url.indexOf('/', start);
        return separator < 0 ? "" : url.substring(separator);
    }

    /**
     * 把缓存的完整 URL 变成适合显示的 URL。 <br>
     * 缓存的 name 是 {@code IP:端口/nccloud/xxx.do} 这样拼出来的，没配 NC Home 时会变成 {@code :80/nccloud/xxx.do}、
     * {@code null:80/...} 这种空 IP 的怪字符串，这里统一裁掉：IP 为空/空白/null 时只保留 path（{@code /nccloud/...}）；
     * 连 path 都找不到就返回 ""，由调用方退化成显示 xml 文件名。
     */
    @NotNull
    private static String displayUrl(@Nullable String name) {
        String url = StringUtil.get(name).trim();
        if (url.isEmpty()) {
            return "";
        }

        String lower = url.toLowerCase(Locale.ROOT);
        int path = -1;
        for (String prefix : URL_PATH_PREFIXES) {
            int index = lower.indexOf(prefix);
            if (index >= 0 && (path < 0 || index < path)) {
                path = index;
            }
        }
        if (path < 0) {
            path = lower.indexOf('/');
        }
        if (path < 0) {
            //没有 path 可言，整串当 URL 用
            return url;
        }

        //path 之前的部分是 host，形如 172.16.1.1:8080 / :80 / null:80 / 空
        String host = url.substring(0, path);
        int colon = host.lastIndexOf(':');
        String ip = colon >= 0 ? host.substring(0, colon) : host;
        if (StringUtil.isBlank(ip) || "null".equalsIgnoreCase(ip.trim())) {
            return url.substring(path);
        }
        return url;
    }

    /**
     * 鼠标悬浮的提示：把每个 URL + 名称 + xml 文件名都列出来。
     */
    @NotNull
    private static String tooltip(@NotNull List<NCCActionInfoVO> vos) {
        StringBuilder sb = new StringBuilder("<html>");

        if (vos.size() == 1) {
            NCCActionInfoVO vo = vos.get(0);
            String url = displayUrl(vo.getName());
            if (!url.isEmpty()) {
                sb.append(escape(url)).append("<br>");
            }
            if (!StringUtil.isBlank(vo.getLabel())) {
                sb.append(escape(oneLine(vo.getLabel()))).append("<br>");
            }
            String file = fileName(vo.getXmlPath());
            if (file != null) {
                sb.append("<font color='gray'>").append(escape(file)).append("</font><br>");
            }
            sb.append("<font color='gray'>点击打开配置</font>");
            sb.append("</html>");
            return sb.toString();
        }

        sb.append("这个类注册了 ").append(vos.size()).append(" 个地址（点击选择要打开的配置）：<br>");
        int i = 0;
        for (NCCActionInfoVO vo : vos) {
            if (i++ >= 8) {
                sb.append("…");
                break;
            }
            String url = displayUrl(vo.getName());
            sb.append("• ").append(escape(url));
            String label = oneLine(vo.getLabel());
            if (!label.isEmpty()) {
                sb.append(" <font color='gray'>").append(escape(label)).append("</font>");
            }
            String file = fileName(vo.getXmlPath());
            if (file != null) {
                sb.append(" <font color='gray'>").append(escape(file)).append("</font>");
            }
            sb.append("<br>");
        }
        sb.append("</html>");
        return sb.toString();
    }

    /**
     * 类型中文/简短名
     */
    @NotNull
    private static String typeName(int type) {
        switch (type) {
            case NCCActionInfoVO.TYPE_UPM:
                return "UPM";
            case NCCActionInfoVO.TYPE_SERVLET:
                return "Servlet";
            case NCCActionInfoVO.TYPE_SPRINTMVC:
                return "SpringMVC";
            case NCCActionInfoVO.TYPE_JAXRS:
                return "JaxRs";
            case NCCActionInfoVO.TYPE_ACTION:
            default:
                return "Action";
        }
    }

    /**
     * 一个可跳转目标：注册该 action 的 xml 文件 + 行/列（0-based）
     */
    private static final class Target {
        final VirtualFile file;
        final int row;
        final int column;
        final String text;

        Target(@NotNull VirtualFile file, int row, int column, @NotNull String text) {
            this.file = file;
            this.row = row;
            this.column = column;
            this.text = text;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /**
     * 把 action 信息转成「可跳转目标」，xml 文件找不到的跳过（比如 NCHOME 没配、jar 没解析出来）
     */
    @NotNull
    private static List<Target> buildTargets(@NotNull List<NCCActionInfoVO> vos) {
        List<Target> targets = new ArrayList<>(vos.size());
        for (NCCActionInfoVO vo : vos) {
            VirtualFile vf = findFile(vo.getXmlPath());
            if (vf == null) {
                continue;
            }
            String url = displayUrl(vo.getName());
            String file = fileName(vo.getXmlPath());
            String text = url.isEmpty() ? StringUtil.get(file) : url;
            String label = oneLine(vo.getLabel());
            if (!label.isEmpty()) {
                text = text + "    " + label;
            }
            if (file != null && !url.isEmpty()) {
                text = text + "    " + file;
            }
            targets.add(new Target(vf, vo.getRow(), vo.getColumn(), text));
        }
        return targets;
    }

    /**
     * 只有一个目标直接打开；多个目标弹 IDEA 标准的选择列表（JBPopupFactory 的 popup chooser），不自己造弹框。
     */
    private static void openOrChoose(@NotNull Project project, @NotNull List<Target> targets) {
        if (project.isDisposed() || targets.isEmpty()) {
            return;
        }
        if (targets.size() == 1) {
            open(project, targets.get(0));
            return;
        }

        JBPopup popup = JBPopupFactory.getInstance()
                .createPopupChooserBuilder(targets)
                .setTitle("选择要打开的 Action 配置")
                .setItemChosenCallback(target -> open(project, target))
                .createPopup();
        popup.showInFocusCenter();
    }

    /**
     * 用 OpenFileDescriptor 精确定位到 xml 的行/列。 <br>
     * 注意：这里有意的 <b>不做 +1</b>。nc 解析出来的 row/column 是 0-based（matchRowColumn 是 lines 的下标），
     * 而 OpenFileDescriptor 内部走 LazyRangeMarkerFactoryImpl.calculateOffset：
     * 校验 0 &lt;= line &lt; document.getLineCount() 后直接 document.getLineStartOffset(line)，也是 0-based。
     * 多加 1 反而会跳到下一行。
     */
    private static void open(@NotNull Project project, @NotNull Target target) {
        if (target.file == null || !target.file.isValid()) {
            return;
        }
        int line = target.row < 0 ? 0 : target.row;
        int column = target.column < 0 ? 0 : target.column;
        try {
            new OpenFileDescriptor(project, target.file, line, column).navigate(true);
        } catch (Throwable ignore) {
            //定位失败就只打开文件，别让点击完全没反应
            try {
                new OpenFileDescriptor(project, target.file).navigate(true);
            } catch (Throwable ignore2) {
                //文件打不开（比如已经被删）就不管了
            }
        }
    }

    /**
     * xmlPath → VirtualFile；支持工程/本地文件，也支持 nc 的 jar 内配置（"xx.jar/yyconfig/..."）。 <br>
     * 有些类型的 xmlPath 是多个路径用空格拼起来的，这里逐个试，能找到哪个用哪个。
     */
    @Nullable
    private static VirtualFile findFile(@Nullable String path) {
        if (StringUtil.isBlank(path)) {
            return null;
        }

        for (String one : path.trim().split("\\s+")) {
            VirtualFile vf = findFile0(one);
            if (vf != null) {
                return vf;
            }
        }
        return null;
    }

    @Nullable
    private static VirtualFile findFile0(@NotNull String path) {
        if (StringUtil.isBlank(path)) {
            return null;
        }

        //1. 已经在 VFS 里的（工程内的 xml 基本走这里）
        VirtualFile vf = null;
        try {
            vf = VirtualFileManager.getInstance().findFileByNioPath(new File(path).toPath());
        } catch (Throwable ignore) {
            //不是本地文件路径 → 当找不到处理
        }
        if (vf != null) {
            return vf;
        }

        //2. jar 内的配置，形如 xx.jar\yyconfig\modules\...  →  jar://xx.jar!/yyconfig/modules/...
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

        //3. NCHOME 在项目外、文件还没进过 VFS（点开 NCHOME 里的 xml 最常见的情况）→ 刷新一次再找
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
        if (path == null) {
            return null;
        }
        String value = path.trim();
        int space = value.indexOf(' ');
        if (space > 0) {
            //多个路径拼起来的，取第一个
            value = value.substring(0, space);
        }
        int index = Math.max(value.lastIndexOf('/'), value.lastIndexOf('\\'));
        value = index < 0 ? value : value.substring(index + 1);
        return value.isEmpty() ? null : value;
    }

    /**
     * label 里可能带换行，内联提示里统一压成一行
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

    // --- 2021.2+ 样板方法，和 NcUpmInlayHintProvider 保持一致 ---

    @NotNull
    @Override
    public NoSettings createSettings() {
        return new NoSettings();
    }

    @NotNull
    @Override
    public String getName() {
        return "NC接口Action配置提示";
    }

    @NotNull
    @Override
    public SettingsKey<NoSettings> getKey() {
        return new SettingsKey<>(this.getClass().getName());
    }

    @Nullable
    @Override
    public String getPreviewText() {
        return "public class SaleOrderAction  172.16.1.1:80/nccloud/.../SaleOrderAction.do · 销售订单保存";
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
