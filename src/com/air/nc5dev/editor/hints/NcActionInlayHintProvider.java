package com.air.nc5dev.editor.hints;

import com.air.nc5dev.nccrequstsearch.RequestMappingItemProvider;
import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.Icons;
import com.air.nc5dev.util.StringUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.air.nc5dev.vo.NCCActionInfoVO;
import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer;
import com.intellij.codeInsight.hints.*;
import com.intellij.codeInsight.hints.presentation.InlayPresentation;
import com.intellij.codeInsight.hints.presentation.MouseButton;
import com.intellij.codeInsight.hints.presentation.PresentationFactory;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.psi.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.io.File;
import java.util.*;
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

                warmUp(project);
                final List<NCCActionInfoVO> vos = collectActionVos(project, qualifiedName);
                if (CollUtil.isEmpty(vos)) {
                    return true;
                }

                // 同一个 URL + 同一个 XML + 同一行才算重复；同一个类在不同 XML 注册的多个 VO 都要保留，
                // 否则工程 client / NCHOME 解压 / NCHOME jar 里只留一个，点击看不到其它注册位置。
                Map<String, NCCActionInfoVO> byUrlAndXml = new LinkedHashMap<>();
                for (NCCActionInfoVO vo : vos) {
                    String url = StringUtil.get(vo.getName());
                    if (url.isEmpty()) {
                        continue;
                    }
                    String key = url + "|" + StringUtil.firstNotBlack(vo.getXmlPath()
                            // , vo.getAuthPath()
                            , StringUtil.get(vo.getXmlPath()) + "|" + vo.getRow()
                    );
                    if (byUrlAndXml.containsKey(key)) {
                        continue;
                    }
                    byUrlAndXml.put(key, vo);
                }
                if (byUrlAndXml.isEmpty()) {
                    return true;
                }
                final List<NCCActionInfoVO> targets = new ArrayList<>(byUrlAndXml.values());
                // List.sort 稳定排序：工程 > NCHOME 解压 > NCHOME jar，同级保持缓存里原有顺序
                targets.sort(Comparator.comparingInt(NcActionInlayHintProvider::sourceRank)
                        .thenComparing(vo -> StringUtil.get(vo.getXmlPath())));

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
                    var authorizations = targets.stream().map(NCCActionInfoVO::getActionName)
                            .filter(name -> !StringUtil.isBlank(name)).distinct()
                            .flatMap(name -> NcActionAuthInlayProvider.findAuthVos(project, name).stream())
                            .collect(java.util.stream.Collectors.toList());
                    if (!authorizations.isEmpty()) {
                        var authHint = factory.onClick(factory.text(" 鉴权配置 +" + authorizations.size()),
                                MouseButton.Left, (event, payload) -> {
                                    NcActionAuthInlayProvider.openAuthOrChoose(project, authorizations);
                                    return null;
                                });
                        sink.addInlineElement(identifier.getTextRange().getEndOffset(), true, authHint);
                    }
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
    static void warmUp(@NotNull Project project) {
        String basePath = project.getBasePath();
        final String key = basePath == null ? "" : basePath;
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
                    RequestMappingItemProvider.getMe().initScan(project);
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
     * 查这个类的全部注册：先走「按类名」索引；索引被 build / reloadProjectAction 清掉后可能只剩工程 VO，
     * 这时降级从全量缓存 ALL_ACTIONS 里按 clazz 再筛一遍——NCHOME 的 VO 一直在 ALL_ACTIONS 里，
     * 否则 action xml 在 NCHOME 的 hotwebs/.../yyconfig 下时提示会「时灵时不灵」。 <br>
     * 只做内存读，不扫盘，EDT 安全。
     */
    @NotNull
    private static List<NCCActionInfoVO> collectActionVos(@NotNull Project project, @NotNull String clazz) {
        List<NCCActionInfoVO> result = new ArrayList<>(RequestMappingItemProvider.findByClass(project, clazz));

        boolean hasHome = false;
        for (NCCActionInfoVO vo : result) {
            if (vo != null && vo.getFrom() == NCCActionInfoVO.FROM_HOME) {
                hasHome = true;
                break;
            }
        }
        if (hasHome) {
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
        // 遍历 ConcurrentHashMap 前先拷贝一份，避免和其他线程写缓存相互干扰
        for (NCCActionInfoVO vo : new ArrayList<>(all.values())) {
            if (vo == null || vo.getClazz() == null) {
                continue;
            }
            if (name.equalsIgnoreCase(vo.getClazz().trim())) {
                result.add(vo);
            }
        }
        return result;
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
     * 来源优先级：工程源码 0 > NCHOME 解压 1 > NCHOME jar 2。 <br>
     * 数字越小越靠前；配合稳定排序保证同级注册保持缓存里的原有顺序。
     */
    private static int sourceRank(@Nullable NCCActionInfoVO vo) {
        if (vo == null) {
            return 1;
        }
        if (vo.getFrom() == NCCActionInfoVO.FROM_SRC) {
            return 0;
        }
        String xmlPath = StringUtil.get(vo.getXmlPath());
        if (vo.getFrom() == NCCActionInfoVO.FROM_HOME
                && xmlPath.toLowerCase(Locale.ROOT).contains(".jar")) {
            return 2;
        }
        return 1;
    }

    /**
     * 来源标注，显示在 chooser 列表的 detail 里，让用户看清每个目标来自哪。
     */
    @NotNull
    private static String sourceLabel(@Nullable NCCActionInfoVO vo) {
        int rank = sourceRank(vo);
        if (rank == 0) {
            return "（工程）";
        }
        if (rank == 2) {
            return "（NCHOME-jar）";
        }
        return "（NCHOME解压）";
    }

    /**
     * 一个可跳转目标：注册该 action 的 xml 文件 + 行/列（0-based）。 <br>
     * file 解析不到（NCHOME 在项目外、xml 没进 VFS）时保留 path，交给 NcTargetChooser 后台刷新 VFS。
     */
    private static final class Target {
        final VirtualFile file;
        /**
         * 原始路径。file 为 null 时用它兜底打开，不能为 null（xmlPath 空串时该目标会被跳过）。
         */
        @NotNull
        final String path;
        final int row;
        final int column;
        final String text;
        /**
         * 来源标注（工程 / NCHOME解压 / NCHOME-jar），显示在 chooser 列表的 detail 里。
         */
        @NotNull
        final String detail;

        Target(@NotNull VirtualFile file, int row, int column, @NotNull String text) {
            this(file, file.getPath(), row, column, text, "");
        }

        Target(@Nullable VirtualFile file, @NotNull String path, int row, int column,
               @NotNull String text, @NotNull String detail) {
            this.file = file;
            this.path = path;
            this.row = row;
            this.column = column;
            this.text = text;
            this.detail = detail;
        }

        @NotNull
        String getPath() {
            return path;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /**
     * 把 action 信息转成「可跳转目标」。 <br>
     * 注意：onClick 在 EDT，这里只做纯读解析（{@link #findFile}），绝不调用 refreshAndFindFileByIoFile
     * （2020.3+ 在非 write-safe 上下文会抛 "Write-unsafe context!" 被吞掉）。解不到 VirtualFile 时
     * 保留 path 照样构造目标，由 {@link NcTargetChooser} 在后台刷新 VFS 后打开。
     */
    @NotNull
    private static List<Target> buildTargets(@NotNull List<NCCActionInfoVO> vos) {
        List<Target> targets = new ArrayList<>(vos.size());
        for (NCCActionInfoVO vo : vos) {
            String xmlPath = StringUtil.get(vo.getXmlPath());
            if (StringUtil.isBlank(xmlPath)) {
                continue;
            }
            // EDT 里只做纯读：已在 VFS 的工程内 xml / jar 内配置走这里；NCHOME 未进 VFS 的返回 null
            VirtualFile vf = findFile(xmlPath);
            String url = displayUrl(vo.getName());
            String file = fileName(xmlPath);
            String text = url.isEmpty() ? StringUtil.get(file) : url;
            String label = oneLine(vo.getLabel());
            if (!label.isEmpty()) {
                text = text + "    " + label;
            }
            if (file != null && !url.isEmpty()) {
                text = text + "    " + file;
            }
            // 解不到 file 也保留目标：path 取第一段（xmlPath 可能是多个路径用空格拼起来的），
            // 交给 NcTargetChooser 后台刷新 VFS 后重新解析并精确跳转，失败给可见提示。
            String path = vf == null ? (vo.getType() == NCCActionInfoVO.TYPE_ACTION ? xmlPath : firstPath(xmlPath)) : vf.getPath();
            targets.add(new Target(vf, path, vo.getRow(), vo.getColumn(), text, sourceLabel(vo) + " " + path));
        }
        return targets;
    }

    /**
     * xmlPath 可能是多个路径用空格拼起来的，取一段作为「文件不在 VFS 时」的兜底路径。 <br>
     * 先整体判断：如果整串本身就是一个真实存在的文件（NCHOME 路径可能含空格），就不能按空格切开，
     * 否则交给 NcTargetChooser 后台刷新时会得到截断的错误路径。
     */
    @NotNull
    private static String firstPath(@NotNull String path) {
        String value = path.trim();
        if (new File(value).exists()) {
            return value;
        }
        String[] parts = value.split("\\s+");
        return parts.length == 0 ? "" : parts[0];
    }

    /**
     * 只有一个目标直接打开；多个目标弹 IDEA 标准选择列表。 <br>
     * 真正的打开逻辑全部委托给 {@link NcTargetChooser#openOrChoose}：它已实现「file 为空时后台线程
     * 刷新 VFS + EDT 里 OpenFileDescriptor 精确定位 + 失败可见提示」，这里只负责把 Action 的
     * Target 转成 NcTargetChooser.Target，避免在 EDT 刷新 VFS（2020.3+ 会抛 "Write-unsafe context!"）。
     */
    private static void openOrChoose(@NotNull Project project, @NotNull List<Target> targets) {
        if (project.isDisposed()) {
            return;
        }
        if (targets.isEmpty()) {
            // 配置找不到时以前是静默 return，用户点了看不到任何反馈 → 误以为"点击没反应"
            ProjectUtil.errorNotification("没有找到可跳转的 Action 配置，请检查 NC Home 路径配置。", project);
            LogUtil.infoAndHide("没有找到可跳转的 Action 配置。");
            return;
        }

        List<NcTargetChooser.Target> chooserTargets = new ArrayList<>(targets.size());
        for (Target target : targets) {
            chooserTargets.add(new NcTargetChooser.Target(
                    target.file, target.path, target.row, target.column, target.text, target.detail));
        }
        NcTargetChooser.openOrChoose(project, "选择要打开的 Action 配置", chooserTargets);
    }

    /**
     * xmlPath → VirtualFile；支持工程/本地文件，也支持 nc 的 jar 内配置（"xx.jar/yyconfig/..."）。 <br>
     * 有些类型的 xmlPath 是多个路径用空格拼起来的，这里逐个试，能找到哪个用哪个。 <br>
     * <b>只做纯读（findFileByNioPath / findFileByUrl），EDT 安全</b>；NCHOME 未进 VFS 的本地文件
     * 解不到就返回 null，由 NcTargetChooser 后台刷新 VFS 后打开。
     */
    @Nullable
    private static VirtualFile findFile(@Nullable String path) {
        if (StringUtil.isBlank(path)) {
            return null;
        }

        // 先整体试一次：NCHOME 路径可能含空格，盲目按空格切会得到不存在的路径
        String whole = path.trim();
        VirtualFile vf = findFile0(whole);
        if (vf != null) {
            return vf;
        }
        // 有些类型的 xmlPath 是多个路径用空格拼起来的，再逐个试
        for (String one : whole.split("\\s+")) {
            vf = findFile0(one);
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

        //3. 不再在 EDT 刷新 VFS：findFile 在 onClick 回调（EDT）里调用，refreshAndFindFileByIoFile
        //   在 2020.3+ 非 write-safe 上下文会抛 "Write-unsafe context!" 被 catch 吞掉，等于白做。
        //   NCHOME 里未进 VFS 的本地 xml 由 NcTargetChooser 在后台线程刷新 VFS 后再打开。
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
