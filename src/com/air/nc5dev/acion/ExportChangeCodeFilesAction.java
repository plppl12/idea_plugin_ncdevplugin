package com.air.nc5dev.acion;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.poi.excel.ExcelWriter;
import com.air.nc5dev.acion.base.AbstractIdeaAction;
import com.air.nc5dev.editor.hints.NcTargetChooser;
import com.air.nc5dev.util.CollUtil;
import com.air.nc5dev.util.IdeaProjectGenerateUtil;
import com.air.nc5dev.util.IoUtil;
import com.air.nc5dev.util.NcProductFileIndex;
import com.air.nc5dev.util.ProjectNCConfigUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.vfs.VirtualFile;
import lombok.Data;
import lombok.experimental.Accessors;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Consumer;

/**
 * 导出被修改的标品代码文件情况 <br>
 * <br>
 * <br>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2023/11/10 0010 16:17
 * @project
 * @Version
 */
@Data
public class ExportChangeCodeFilesAction extends AbstractIdeaAction {
    public static volatile String path = null;
    public static volatile Map<String, List<FileInfoDTO>> infos = new ConcurrentHashMap<>();
    public static volatile Map<String, Map<String, FileInfoDTO>> infoMap = new ConcurrentHashMap<>();
    public static volatile ReentrantReadWriteLock reentrantReadWriteLock = new ReentrantReadWriteLock();

    /*** 放开所有文件类型后，导出扫描时要跳过的二进制/图片等后缀 ***/
    private static final Set<String> SKIP_EXTS = new HashSet<>(Arrays.asList(
            ".class", ".jar", ".zip", ".png", ".jpg", ".jpeg", ".gif", ".ico"));
    /*** 单文件超过 2MB 跳过，避免把大资源/依赖包也扫进来 ***/
    private static final long MAX_FILE_SIZE = 2L * 1024 * 1024;
    /*** 空结果缓存的重试间隔：首次 NCHOME/索引未就绪时别把「非标品」永久缓存 ***/
    private static final long EMPTY_RETRY_INTERVAL_MS = 60L * 1000L;
    /*** 识别诊断日志一次性去重：每个文件只记一条，避免项目树重绘刷屏 ***/
    private static final Set<String> PRODUCT_LOG_ONCE = ConcurrentHashMap.newKeySet();

    @Override
    protected void doHandler(AnActionEvent e) {
        try {
            //选择路径
            if (path == null) {
                path = e.getProject().getBasePath();
            }

            JFileChooser fileChooser = new JFileChooser(path);
            fileChooser.setDialogTitle("保存到文件夹:");
            fileChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            fileChooser.setMultiSelectionEnabled(false);
            int flag = fileChooser.showOpenDialog(null);
            if (flag != JFileChooser.APPROVE_OPTION) {
                return;
            }
            File outDir = fileChooser.getSelectedFile();
            path = outDir.getPath();
            final File outDirFile = outDir;

            relaod(e.getProject(), (indicator) -> {
                List<FileInfoDTO> vs = ExportChangeCodeFilesAction.infos.get(e.getProject().getBasePath());
                if (vs.isEmpty()) {
                    LogUtil.infoAndHide("完成: 没有任何结果!");
                    return;
                }
                makeExcel(vs, outDirFile, indicator);
            });
        } catch (Throwable ex) {
        }
    }

    public static void relaod(Project project, Consumer<ProgressIndicator> after) {
        init(project);

//        ReadAction.run(() -> {
        //com.intellij.openapi.diagnostic.RuntimeExceptionWithAttachments: Read access is allowed from inside
        // read-action only
        // 这个错误是因为你在后台线程中直接访问了 IDEA 的项目模型（如 PSI、VirtualFile 或 Project 结构），而没有申请 Read Action（读锁）。
        // IDEA 要求所有涉及代码分析或结构读取的操作必须在读锁保护下进行，以防止并发修改导致崩溃 JetBrains Threading Model。
//        });
        ApplicationManager.getApplication().invokeLater(() -> {
            ApplicationManager.getApplication().runWriteAction(() -> {
                reload0(project, after);
            });
        });

    }

    protected static void reload0(Project project, Consumer<ProgressIndicator> after) {
        Task.Backgroundable backgroundable = new Task.Backgroundable(project
                , "正在读取被修改的标品代码文件情况中...") {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                try {
                    Module[] modules = IdeaProjectGenerateUtil.getProjectModules(project);
                    File ncHome = ProjectNCConfigUtil.getNCHome(project);
                    List<FileInfoDTO> vs = infos.get(project.getBasePath());

                    vs.clear();
                    infoMap.get(project.getBasePath()).clear();

                    for (Module module : modules) {
                        if (indicator.isCanceled()) {
                            return;
                        }

                        VirtualFile[] sourceRoots = ModuleRootManager.getInstance(module).getSourceRoots();
                        if (sourceRoots == null) {
                            continue;
                        }

                        indicator.setText("处理模块:" + module.getName() + " ,源码目录数量: " + sourceRoots.length);
                        for (VirtualFile sourceRoot : sourceRoots) {
                            if (indicator.isCanceled()) {
                                return;
                            }

                            // 放开到所有文件类型：扫描时跳过二进制/构建产物/超大文件，避免导出 excel 把 jar 也扫进来
                            List<File> all = new ArrayList<>();
                            try {
                                collectFiles(new File(sourceRoot.toNioPath().toUri()), all, indicator);
                            } catch (Throwable ignore) {
                            }
                            indicator.setText("处理模块:" + module.getName() + " ,待检查文件数: " + all.size());
                            for (File sourceFile : all) {
                                if (indicator.isCanceled()) {
                                    return;
                                }

                                loadFile(project, vs, sourceFile, indicator, module.getName());
                            }
                        }
                    }

                    if (after != null) {
                        after.accept(indicator);
                    }
                } catch (Throwable ex) {
                    LogUtil.error("被修改的标品代码文件情况处理失败:" + ex.getLocalizedMessage(), ex);
                }
            }
        };
        backgroundable.setCancelText("停止");
        backgroundable.setCancelTooltipText("立即停止操作");
        ProgressManager.getInstance().run(backgroundable);
    }

    private void makeExcel(List<FileInfoDTO> infos, File outFile, ProgressIndicator indicator) {
        if (!StrUtil.contains(outFile.getName(), ".xls")) {
            outFile = new File(outFile, "被修改的标品代码文件情况_" + DateUtil.format(new Date(), "yyyy-MM-dd_HH_mm_ss") + ".xls");
        }
        indicator.setText("开始导出excel: " + outFile.getPath());

        ExcelWriter ew = cn.hutool.poi.excel.ExcelUtil.getWriter(outFile);
        CellStyle setBorder = ew.createCellStyle();
        setBorder.setBorderBottom(BorderStyle.MEDIUM); //下边框
        setBorder.setBorderLeft(BorderStyle.MEDIUM);//左边框
        setBorder.setBorderTop(BorderStyle.MEDIUM);//上边框
        setBorder.setBorderRight(BorderStyle.MEDIUM);//右边框
        setBorder.setWrapText(true);//设置自动换行

        ew.setSheet(0);
        ew.renameSheet("情况");
        ew.getCell(0, 0, true).setCellValue("文件路径");
        ew.getCell(1, 0, true).setCellValue("类名称");
        ew.getCell(2, 0, true).setCellValue("模块");
        ew.getCell(3, 0, true).setCellValue("标品类文件路径");

        ew.getCell(0, 0, true).setCellStyle(setBorder);
        ew.getCell(1, 0, true).setCellStyle(setBorder);
        ew.getCell(2, 0, true).setCellStyle(setBorder);
        ew.getCell(3, 0, true).setCellStyle(setBorder);

        ew.setColumnWidth(0, 100);
        ew.setColumnWidth(1, 50);
        ew.setColumnWidth(2, 10);
        ew.setColumnWidth(3, 200);

        for (int i = 0; i < infos.size(); i++) {
            int y = i + 1;
            FileInfoDTO v = infos.get(i);
            if (CollUtil.isEmpty(v.getOrgins())) {
                continue;
            }

            indicator.setText("导出excel内容: " + v.getClassFullName());

            ew.getCell(0, y, true).setCellValue(v.getSourceFile().getPath());
            ew.getCell(1, y, true).setCellValue(v.getClassFullName());
            ew.getCell(2, y, true).setCellValue(v.getModel());
            Cell cell = ew.getCell(3, y, true);
            StringBuilder sb = new StringBuilder(1000);
            for (VirtualFile of : v.getOrgins()) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(of.getPath());
            }
            cell.setCellValue(sb.toString());

            ew.getCell(0, y, true).setCellStyle(setBorder);
            ew.getCell(1, y, true).setCellStyle(setBorder);
            ew.getCell(2, y, true).setCellStyle(setBorder);
            ew.getCell(3, y, true).setCellStyle(setBorder);
        }

        ew.close();

        IoUtil.tryOpenFileExpolor(outFile);
    }

    public static void loadFile(Project project
            , List<FileInfoDTO> vs
            , File sourceFile
            , ProgressIndicator indicator
            , String modelName) {
        if (project == null || sourceFile == null) {
            return;
        }
        try {
            init(project);
            // key 与 ProjectNodeDecorator/内联提示里的查询保持一致（统一分隔符）
            String path = StrUtil.replaceChars(sourceFile.getPath()
                    , new char[]{'\\', '/', File.separatorChar}
                    , File.separator);
            Map<String, FileInfoDTO> cache = infoMap.get(project.getBasePath());
            // 项目树每次重绘都会调到这里：命中且「确实识别到标品」才直接返回；
            // 空结果（非标品）按间隔重试，避免首次 NCHOME 未就绪时被永久缓存成非标品。
            if (cache != null && cache.containsKey(path)) {
                FileInfoDTO hit = cache.get(path);
                if (hit != null && CollUtil.isNotEmpty(hit.getOrgins())) {
                    return;
                }
                long now = System.currentTimeMillis();
                if (hit != null && now - hit.getCheckedAt() < EMPTY_RETRY_INTERVAL_MS) {
                    return;
                }
            }

            // 支持所有文件类型：.java 走类名搜索，其它走路径映射
            boolean recognitionFailed = false;
            Collection<VirtualFile> orgins = new ArrayList<>();
            try {
                orgins = NcProductFileIndex.findHomeCopies(project, sourceFile);
                recognitionFailed = NcProductFileIndex.consumeLastFindFailure();
            } catch (Throwable e) {
                recognitionFailed = true;
                LogUtil.error("标品识别失败:" + sourceFile.getPath(), e);
            }

            // 类名称：java 用全限定类名，其它文件用相对路径（如 client/com/x/a.js）
            String classFullName = sourceFile.getName().toLowerCase().endsWith(".java")
                    ? NcProductFileIndex.classFullName(sourceFile)
                    : NcProductFileIndex.relativePath(project, sourceFile);
            if (classFullName == null) {
                classFullName = NcProductFileIndex.relativePath(project, sourceFile);
            }
            if (classFullName == null) {
                classFullName = sourceFile.getName();
            }

            if (indicator != null) {
                indicator.setText("开始搜索标品文件:" + classFullName);
            }

            // MD5 一致判断：只对 orgins（一般 0~3 个小文本文件）算，绝不遍历整个项目
            Collection<VirtualFile> identical = computeIdenticalOrgins(sourceFile, orgins);

            FileInfoDTO v = new FileInfoDTO()
                    .setSourceFile(sourceFile)
                    .setClassFullName(classFullName)
                    .setModel(modelName)
                    .setOrgins(orgins)
                    .setIdenticalOrgins(identical)
                    .setCheckedAt(System.currentTimeMillis());

            // 正常扫描（含 orgins 为空的非标品）写入缓存；识别异常不写，避免一次异常被永久缓存。
            // 空结果带 checkedAt，配合上面的间隔重试，首次未就绪导致的误判可在后续重绘中自愈。
            if (cache != null && !recognitionFailed) {
                cache.put(path, v);
            }

            // 诊断日志（每个文件仅一条，避免刷屏）：标记命中/未命中与 NCHOME 路径，便于用户反馈定位
            logRecognitionOnce(project, path, orgins);
            // 只有主动扫描（reload0 传入 vs）且确实命中时才加入导出列表，
            // 避免项目树重绘把 infos 越撑越大
            if (vs != null && CollUtil.isNotEmpty(orgins)) {
                vs.add(v);
            }
        } catch (Throwable ignore) {
            LogUtil.error("标品识别失败:" + sourceFile.getPath(), ignore);
        }
    }

    /**
     * 清理指定项目的标品识别缓存，供配置变更后的手动刷新入口调用。
     */
    public static void refreshProductMarks(Project project) {
        if (project == null || project.getBasePath() == null) {
            return;
        }
        String key = project.getBasePath();
        Map<String, FileInfoDTO> cache = infoMap.get(key);
        if (cache != null) {
            cache.clear();
        }
        List<FileInfoDTO> entries = infos.get(key);
        if (entries != null) {
            entries.clear();
        }
        PRODUCT_LOG_ONCE.clear();
        NcProductFileIndex.clearHomeIndex();
    }

    /**
     * 每个文件只记录一条识别结果诊断日志：命中时给出 NCHOME 副本数与首个副本路径，未命中时给出 NCHOME 路径。
     */
    private static void logRecognitionOnce(Project project, String path, Collection<VirtualFile> orgins) {
        try {
            if (!LogUtil.debugEnabled() || !PRODUCT_LOG_ONCE.add(path)) {
                return;
            }
            File home = ProjectNCConfigUtil.getNCHome(project);
            String homePath = home == null ? "未配置" : home.getPath();
            if (CollUtil.isNotEmpty(orgins)) {
                VirtualFile first = orgins.iterator().next();
                LogUtil.debug("标品识别命中: " + path + " -> NCHOME副本数=" + orgins.size()
                        + ", 首个=" + (first == null ? "" : first.getPath()) + ", NCHOME=" + homePath);
            } else {
                LogUtil.debug("标品识别未命中: " + path + ", NCHOME=" + homePath);
            }
        } catch (Throwable ignore) {
        }
    }

    /**
     * 计算和项目文件内容完全一致的标品副本（MD5 相同）。 <br>
     * 只遍历 orgins，数量一般 0~3 个且都是小文本文件，不会遍历项目。
     */
    private static Collection<VirtualFile> computeIdenticalOrgins(File sourceFile
            , Collection<VirtualFile> orgins) {
        List<VirtualFile> identical = new ArrayList<>();
        if (CollUtil.isEmpty(orgins)) {
            return identical;
        }
        try {
            String srcMd5 = NcTargetChooser.md5(sourceFile);
            if (srcMd5 == null) {
                return identical;
            }
            for (VirtualFile o : orgins) {
                if (o == null) {
                    continue;
                }
                if (srcMd5.equals(NcTargetChooser.md5(o))) {
                    identical.add(o);
                }
            }
        } catch (Throwable ignore) {
        }
        return identical;
    }

    /**
     * 递归收集源码根下所有文件，跳过二进制/构建产物/超大文件。
     */
    private static void collectFiles(File dir, List<File> out, ProgressIndicator indicator) {
        if (dir == null || !dir.isDirectory()) {
            return;
        }
        File[] fs = dir.listFiles();
        if (fs == null) {
            return;
        }
        for (File f : fs) {
            if (indicator != null && indicator.isCanceled()) {
                return;
            }
            if (f.isDirectory()) {
                if (!isSkippedDir(f.getName())) {
                    collectFiles(f, out, indicator);
                }
            } else if (f.isFile() && !isSkippedFile(f)) {
                out.add(f);
            }
        }
    }

    private static boolean isSkippedDir(String name) {
        if (name == null) {
            return false;
        }
        String n = name.toLowerCase();
        return n.startsWith(".git")
                || ".idea".equals(n)
                || "target".equals(n)
                || "out".equals(n)
                || "build".equals(n);
    }

    private static boolean isSkippedFile(File f) {
        String n = f.getName().toLowerCase();
        if (n.startsWith(".git")) {
            return true;
        }
        int dot = n.lastIndexOf('.');
        if (dot >= 0 && SKIP_EXTS.contains(n.substring(dot))) {
            return true;
        }
        return f.length() > MAX_FILE_SIZE;
    }

    @Accessors(chain = true)
    @Data
    public static class FileInfoDTO {
        File sourceFile;
        Collection<VirtualFile> orgins;
        String model;
        String classFullName;
        /*** NCHOME 中与项目文件内容完全一致（MD5 相同）的标品副本 ***/
        Collection<VirtualFile> identicalOrgins;
        /*** 最近一次识别时间：空结果按间隔重试，避免首次未就绪被永久缓存成「非标品」 ***/
        long checkedAt;
    }

    public static void init(Project project) {
        String key = project.getBasePath();
        if (infoMap.get(key) != null
                && infos.get(key) != null) {
            return;
        }

        try {
            reentrantReadWriteLock.writeLock().lock();
            if (infoMap.get(key) == null) {
                infoMap.put(key, new ConcurrentHashMap<>());
            }
            if (infos.get(key) == null) {
                infos.put(key, new CopyOnWriteArrayList<>());
            }
        } finally {
            reentrantReadWriteLock.writeLock().unlock();
        }
    }
}
