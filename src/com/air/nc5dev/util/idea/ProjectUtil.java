package com.air.nc5dev.util.idea;

import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.StrUtil;
import com.air.nc5dev.ui.actionurlsearch.ActionResultListTable;
import com.air.nc5dev.util.*;
import com.air.nc5dev.util.template.CodeTemplates;
import com.air.nc5dev.vo.NCDataSourceVO;
import com.google.common.collect.Lists;
import com.intellij.ide.highlighter.XmlFileType;
import com.intellij.notification.Notification;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.notification.Notifications;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.components.ServiceManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.LogicalPosition;
import com.intellij.openapi.editor.ScrollType;
import com.intellij.openapi.fileEditor.*;
import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.fileTypes.FileTypeManager;
import com.intellij.openapi.fileTypes.FileTypes;
import com.intellij.openapi.fileTypes.PlainTextFileType;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.roots.impl.libraries.LibraryEx;
import com.intellij.openapi.roots.libraries.LibraryTable;
import com.intellij.openapi.roots.libraries.LibraryTablesRegistrar;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.psi.PsiClass;
import com.intellij.psi.impl.java.stubs.index.JavaFullClassNameIndex;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.ProjectAndLibrariesScope;
import com.intellij.util.Alarm;
import org.dom4j.Document;
import org.dom4j.DocumentException;
import org.dom4j.DocumentHelper;
import org.dom4j.Element;
import org.jetbrains.annotations.NotNull;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 项目 工具类<br>
 * <br>
 * <br>
 * <br>
 *
 * @author air Email: 209308343@qq.com
 * @version NC505, JDK1.5+, V1.0
 * @date 2019/12/25 0025 8:43
 * @project
 */
public class ProjectUtil {
    private static final Logger LOG = Logger.getInstance(ProjectUtil.class);
    private static volatile Project project;
    /**
     * 本插件 默认的 非模态提醒的 统一 组id
     */
  /*  public static final NotificationGroup NOTIFICATION_GROUP = new NotificationGroup(
            "com.air.nc5dev.tool.plugin.nc5devtool"
            , NotificationDisplayType.STICKY_BALLOON, false);*/

    /**
     * 显示一个 错误的 非模态提醒      <br>
     * <br>
     * <br>
     * <br>
     *
     * @return void
     * @author air Email: 209308343@qq.com
     * @date 2020/2/20 0020 17:05
     * @Param [msg]
     */
    public static void errorNotification(String msg, Project project) {
        Notification notification = createNotification(msg, NotificationType.ERROR);
        notification.setSubtitle("错误:");
        Notifications.Bus.notify(notification, project == null ? getDefaultProject() : project);
    }

    private static Notification createNotification(String msg, NotificationType notificationType) {
        return NotificationGroupManager.getInstance()
                .getNotificationGroup("com.air.nc5dev.tool.plugin.nc5devtool")
                .createNotification(msg, notificationType)
                ;
    }

    /**
     * 显示一个 警告的 非模态提醒      <br>
     * <br>
     * <br>
     * <br>
     *
     * @return void
     * @author air Email: 209308343@qq.com
     * @date 2020/2/20 0020 17:05
     * @Param [msg]
     */
    public static void warnNotification(String msg, Project project) {
        Notification notification = createNotification(msg, NotificationType.WARNING);
        notification.setSubtitle("警告:");
        Notifications.Bus.notify(notification, project == null ? getDefaultProject() : project);
    }

    /**
     * 显示一个 正常消息提醒的 非模态提醒      <br>
     * <br>
     * <br>
     * <br>
     *
     * @return void
     * @author air Email: 209308343@qq.com
     * @date 2020/2/20 0020 17:05
     * @Param [msg]
     */
    public static void infoNotification(String msg, Project project) {
        Notification notification = createNotification(msg, NotificationType.INFORMATION);
        notification.setSubtitle("提醒:");
        Notifications.Bus.notify(notification, project == null ? getDefaultProject() : project);
    }

    /**
     * 显示一个 正常消息提醒的 非模态提醒      <br>
     * <br>
     * <br>
     * <br>
     *
     * @return void
     * @author air Email: 209308343@qq.com
     * @date 2020/2/20 0020 17:05
     * @Param [msg]
     */
    public static void notifyAndHide(String msg, Project project) {
        Notification notification = createNotification(msg, NotificationType.INFORMATION);
        notification.setSubtitle("提醒:");
        Notifications.Bus.notifyAndHide(notification, project == null ? getDefaultProject() : project);
    }

    /**
     * 显示一个 正常消息提醒的 非模态提醒      <br>
     * <br>
     * <br>
     * <br>
     *
     * @return void
     * @author air Email: 209308343@qq.com
     * @date 2020/2/20 0020 17:05
     * @Param [msg]
     */
    public static void notifyAndHide(String msg, Project project, int delayMillis) {
        if (delayMillis < 500) {
            delayMillis = (int) TimeUnit.SECONDS.toMillis(5L);
        }

        Notification notification = createNotification(msg, NotificationType.INFORMATION);
        notification.setSubtitle("提醒:");
        Notifications.Bus.notify(notification, project == null ? getDefaultProject() : project);

        Alarm alarm = new Alarm((Disposable) (project == null ? ApplicationManager.getApplication() : project));
        alarm.addRequest(() -> {
            notification.expire();
            Disposer.dispose(alarm);
        }, delayMillis);
    }

    /* *
     *     获取默认的项目      <br>
     *           <br>
     *           <br>
     *           <br>
     * @author air Email: 209308343@qq.com
     * @date 2019/12/25 0025 8:44
     * @Param []
     * @return com.intellij.openapi.project.Project
     */
    public static Project getDefaultProject() {
        //因为IDEA可能打开多个项目，所以这里 2个办法 先根据之前按钮触发的最后一次 项目如果不是null 直接返回
        if (project != null && project.isOpen() && !project.isDisposed()) {
            return project;
        }
        //实在没办法了，直接返回最后一个打开的项目
        Project[] openProjects = getProjectMannager().getOpenProjects();
        return null == openProjects || openProjects.length < 1 ? project : openProjects[openProjects.length - 1];
    }

    /* *
     *    TODO  根据项目名字获取项目,未实现，返回默认项目      <br>
     *           <br>
     *           <br>
     *           <br>
     * @author air Email: 209308343@qq.com
     * @date 2019/12/25 0025 8:47
     * @Param [name]
     * @return com.intellij.openapi.project.Project
     */
    @Deprecated
    public static Project getProjectByName(String name) {
        Project[] openProjects = getProjectMannager().getOpenProjects();
        if (openProjects == null || openProjects.length < 1) {
            return null;
        }

        for (Project p : openProjects) {
            if (p.getName().equals(name)) {
                return p;
            }
        }
        return null;
    }

    /* *
     *    获取项目管理器       <br>
     *           <br>
     *           <br>
     *           <br>
     * @author air Email: 209308343@qq.com
     * @date 2019/12/25 0025 8:46
     * @Param []
     * @return com.intellij.openapi.project.ProjectManager
     */
    @NotNull
    public static ProjectManager getProjectMannager() {
        return ProjectManager.getInstance();
    }

    private ProjectUtil() {
        throw new RuntimeException("cannot instance Util Class!");
    }

    public static void setProject(Project project) {
        ProjectUtil.project = project;
    }

    public static Project getProject() {
        return project;
    }


    static Map<Project, Map<Class, Object>> cacheMap = new ConcurrentHashMap<>();

    public static <T> T getService(Project project, Class<T> clazz) {
        Map<Class, Object> map = cacheMap.get(project);
        if (map == null) {
            synchronized (cacheMap) {
                map = cacheMap.get(project);
                if (map == null) {
                    cacheMap.put(project, new ConcurrentHashMap<>());
                    map = cacheMap.get(project);
                }
            }
        }

        T t = (T) map.get(clazz);
        if (t == null) {
            synchronized (cacheMap) {
                if (map.get(clazz) != null) {
                    return (T) map.get(clazz);
                }

                try {
                    //  ApplicationManager.getApplication().getComponent(EditorFactory.class);
                    t = ServiceManager.getService(project, clazz);
                    if (t != null) {
                        map.put(clazz, t);
                    }
                } catch (Throwable e) {
                    return null;
                }
            }
        }

        return t;
    }

    public static <T> T getService(Class<T> clazz, Project project) {
        try {
            return getService(project, clazz);
        } catch (Throwable e) {
            return null;
        }
    }

    public static File getResourceTemplates(String name) {
        return new File(getResource().getPath()
                + File.separatorChar + "templates", name);
    }

    public static String getResourceTemplatesUtf8Txt(String name) {
        InputStream input = ProjectUtil.class.getResourceAsStream("/templates/" + name);
        if (input == null) {
            return null;
        }

        try {
            return IoUtil.readUtf8(input);
        } catch (Exception e) {
            return null;
        }
    }

    public static byte[] getResourceByte(String name) {
        InputStream input = ProjectUtil.class.getResourceAsStream("/templates/" + name);
        if (input == null) {
            return null;
        }

        try {
            return IoUtil.readBytes(input);
        } catch (Exception e) {
            return null;
        }
    }

    public static File getResource() {
        return new File(ProjectUtil.class.getResource("/").getPath());
    }

    /**
     * 往IDEA的数据库database管理工具 新增数据连接
     *
     * @param basePath      项目ROOT文件夹路径
     * @param dataSourceVOS 数据源们
     * @throws IOException
     */
    /**
     * 把 NC 的数据源追加到 IDEA 的 Database 连接列表。 <br>
     * <br>
     * 以前是直接拼 XML 写文件，IDEA 不会重读，所以用户必须先手工建几个连接、让 Database 面板
     * 把数据源存储初始化起来，插件的连接才会被加载。这里改成：<br>
     * 1. 文件不存在时按 IDEA 的结构渲染空骨架；<br>
     * 2. 已存在则按 component 名精确合并，补全 format / multifile-model / created-in；<br>
     * 3. 通过 VFS 写盘（IDEA 能感知文件变化），写完后主动打开一次 Database 面板触发加载，
     * 再反射尝试让已打开的面板重载，避免"必须先手工加几个"。
     *
     * @return 本次新增的连接数
     */
    public static int addDatabaseToolLinks(Project project, String basePath, List<NCDataSourceVO> dataSourceVOS)
            throws IOException {
        if (CollUtil.isEmpty(dataSourceVOS) || StrUtil.isBlank(basePath)) {
            return 0;
        }

        File ideaDir = new File(basePath, ".idea");
        if (!ideaDir.isDirectory() && !ideaDir.mkdirs()) {
            LogUtil.error("无法创建 .idea 目录，数据源未写入：" + ideaDir.getPath());
            return 0;
        }

        File dsxml = new File(ideaDir, "dataSources.xml");
        File dslxml = new File(ideaDir, "dataSources.local.xml");

        Document document = loadOrCreate(dsxml, "DataSourceManagerImpl", true);
        Document documentLocal = loadOrCreate(dslxml, "dataSourceStorageLocal", false);
        Element component = ensureComponent(document, "DataSourceManagerImpl", true);
        Element componentLocal = ensureComponent(documentLocal, "dataSourceStorageLocal", false);

        final String dataSourceElementName = "data-source";
        List<Element> elementDs = component.elements(dataSourceElementName);
        if (CollUtil.isEmpty(elementDs)) {
            elementDs = Lists.newArrayListWithCapacity(dataSourceVOS.size());
        }

        List<NCDataSourceVO> newDs = Lists.newArrayListWithCapacity(dataSourceVOS.size());
        for (NCDataSourceVO dataSourceVO : dataSourceVOS) {
            String name = getDsName(dataSourceVO);
            final List<Element> exists = elementDs;
            if (exists.stream().noneMatch(element -> name.equals(element.attributeValue("name")))) {
                newDs.add(dataSourceVO);
            }
        }

        if (newDs.isEmpty()) {
            LogUtil.info("过滤掉已有同名数据源的连接,没有可以新增的连接!");
            return 0;
        }

        LogUtil.info("新增数据源连接，共 " + newDs.size() + " 个");
        for (NCDataSourceVO d : newDs) {
            String id = UUID.fastUUID().toString();
            String name = getDsName(d);

            String user = StringUtil.get(d.getUser(), "");
            component.add(renderDataSource("shared-entry.xml", Map.of(
                    "id", id, "name", CodeTemplates.xml(name),
                    "driverRef",
                    CodeTemplates.xml(StringUtil.get(d.getDatabaseType(), "").toLowerCase(java.util.Locale.ROOT)),
                    "remarks", CodeTemplates.xml(user + '@' + StringUtil.get(d.getPassword(), "")),
                    "driverClass", CodeTemplates.xml(StringUtil.get(d.getDriverClassName(), "")),
                    "url", CodeTemplates.xml(StringUtil.get(d.getDatabaseUrl(), "")))).detach());

            String dbms = dbmsOf(d);
            componentLocal.add(renderDataSource("local-entry.xml", Map.of(
                    "id", id, "name", CodeTemplates.xml(name), "hasDbms", StrUtil.isNotBlank(dbms),
                    "dbms", CodeTemplates.xml(dbms == null ? "" : dbms), "user", CodeTemplates.xml(user))).detach());
        }

        writeXml(project, dsxml, document);
        writeXml(project, dslxml, documentLocal);

        // 关键：写完再打开 Database 面板，让它在初始化时读到的就是新文件；
        // 面板如果已经打开过，内存里是旧模型，尝试反射让它重载。
        activateDatabaseToolWindow(project);
        reloadDataSourceCache(project);

        LogUtil.info("生成数据库连接成功，共 " + newDs.size() + " 个");
        return newDs.size();
    }

    /**
     * 读已有 XML；只有文件确实不存在时才按 IDEA 真实结构建空骨架。<br>
     * 已有文件解析失败时绝不重建覆盖 —— 那会把用户已有的数据源连接物理删除。
     */
    private static Document loadOrCreate(File file, String componentName, boolean shared) throws IOException {
        if (file.isFile()) {
            // 1. 正常解析
            try {
                Document document = XmlUtil.xmlFile2DocumentSax(file);
                if (document != null && document.getRootElement() != null) {
                    return document;
                }
            } catch (Throwable ignore) {
                // 走到下面的容错恢复
            }

            // 2. 容错恢复：历史版本往文件里写过两份 <?xml ...?> 声明，JDOM 会直接拒绝加载
            //    （Illegal processing instruction target: 'xml'），IDEA 里已有连接会全部"消失"。
            //    只保留第一个声明再解析一次，原有连接就能原样读回来，数据一个不丢。
            byte[] raw;
            try {
                raw = java.nio.file.Files.readAllBytes(file.toPath());
            } catch (IOException e) {
                throw new IOException("读取数据源配置失败：" + file.getPath(), e);
            }
            String original = new String(raw, java.nio.charset.StandardCharsets.UTF_8);
            String recovered = keepFirstXmlDeclaration(original);
            if (!recovered.equals(original)) {
                try {
                    Document document = DocumentHelper.parseText(recovered);
                    if (document != null && document.getRootElement() != null) {
                        LogUtil.info("已自动修复 " + file.getName()
                                + " 里重复的 XML 声明，原有数据源连接全部保留。");
                        return document;
                    }
                } catch (Throwable ignore) {
                    // 走到下面的中止分支
                }
            }

            // 3. 仍然解析不了：先备份再中止，绝不用空骨架覆盖用户文件
            String backup = backupFile(file);
            throw new IOException("无法解析 " + file.getPath() + "，已备份到 " + backup
                    + "，未做任何修改；请检查该文件后再试。");
        }

        // 4. 文件确实不存在才建空骨架
        String template = shared ? "dataSources.xml" : "dataSources.local.xml";
        return renderDataSource(template, Map.of(
                "componentName", CodeTemplates.xml(componentName), "createdIn", CodeTemplates.xml(createdIn())))
                .getDocument();
    }

    /**
     * 只保留第一份 XML 声明行，其余重复声明整行删掉，其它内容原样保留。<br>
     * 处理 BOM、CRLF、声明前有空白的情况。
     */
    private static String keepFirstXmlDeclaration(String text) {
        String[] lines = text.split("(?<=\\n)", -1);
        StringBuilder sb = new StringBuilder(text.length());
        boolean firstKept = false;
        for (String line : lines) {
            if (line.replace("\uFEFF", "").trim().startsWith("<?xml")) {
                if (firstKept) {
                    continue;
                }
                firstKept = true;
            }
            sb.append(line);
        }
        return sb.toString();
    }

    /**
     * 把无法解析的原文件复制一份留底，返回备份路径；备份失败也要明确写出来。
     */
    private static String backupFile(File file) {
        String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
        File bak = new File(file.getParentFile(), file.getName() + ".bak-" + stamp);
        try {
            java.nio.file.Files.copy(file.toPath(), bak.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return bak.getPath();
        } catch (IOException e) {
            LogUtil.error("备份数据源配置失败：" + file.getPath(), e);
            return "(备份失败，原文件未改动)";
        }
    }

    private static Element renderDataSource(String template, Map<String, Object> model) throws IOException {
        String xml = CodeTemplates.render("idea/datasources/" + template, model);
        try {
            return DocumentHelper.parseText(xml).getRootElement();
        } catch (DocumentException error) {
            throw new IOException("无法解析生成的数据源配置 " + template, error);
        }
    }

    /**
     * 按 component 名定位；找不到就用根下唯一的 component 兜底，并补全必需属性
     */
    private static Element ensureComponent(Document document, String name, boolean shared) {
        Element root = document.getRootElement();
        Element component = null;
        for (Element element : root.elements("component")) {
            if (name.equals(element.attributeValue("name"))) {
                component = element;
                break;
            }
        }
        if (component == null) {
            List<Element> components = root.elements("component");
            if (components.size() == 1) {
                // 老文件里 component 可能没写 name，直接复用
                component = components.get(0);
            }
        }
        if (component == null) {
            component = root.addElement("component");
        }

        component.addAttribute("name", name);
        if (shared) {
            if (StrUtil.isBlank(component.attributeValue("format"))) {
                component.addAttribute("format", "xml");
            }
            if (StrUtil.isBlank(component.attributeValue("multifile-model"))) {
                component.addAttribute("multifile-model", "true");
            }
        } else if (StrUtil.isBlank(component.attributeValue("created-in"))) {
            component.addAttribute("created-in", createdIn());
        }
        return component;
    }

    /**
     * IDEA 的 build 号，形如 IU-212.5080.55；dataSources.local.xml 的 created-in 用它
     */
    private static String createdIn() {
        try {
            return com.intellij.openapi.application.ApplicationInfo.getInstance().getBuild().asString();
        } catch (Throwable e) {
            return "IU-211.7628.21";
        }
    }

    /**
     * 数据库类型 -> IDEA 的 dbms 标识；不确定的返回空，交给 IDEA 连接后自动识别
     */
    private static String dbmsOf(NCDataSourceVO d) {
        String type = StringUtil.get(d.getDatabaseType(), "").toLowerCase();
        if (type.contains("oracle")) {
            return "ORACLE";
        }
        if (type.contains("mysql")) {
            return "MYSQL";
        }
        if (type.contains("sqlserver") || type.contains("sql server")) {
            return "SQL_SERVER";
        }
        if (type.contains("postgre")) {
            return "POSTGRES";
        }
        if (type.contains("db2")) {
            return "DB2";
        }
        if (type.contains("sqlite")) {
            return "SQLITE";
        }
        return "";
    }

    /**
     * 通过 VFS 写盘，让 IDEA 立即感知 .idea 下的配置文件变化
     */
    private static void writeXml(Project project, File file, Document document) throws IOException {
        // dom4j 的 Document.asXML() 本身自带 <?xml version="1.0" encoding="UTF-8"?>，
        // 外面再手动拼一份就会出现两个声明，第二个落在第 2 行，JDOM 直接拒绝加载整个文件：
        // "Illegal processing instruction target: 'xml'"，IDEA 里所有已有连接会"消失"。
        // 所以先剥掉自带声明，再统一补唯一一个，且保证它在第 1 行第 1 列。
        String body = document.asXML().replaceFirst("(?s)^\\s*<\\?xml[^>]*\\?>\\s*", "");
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + body;
        if (!xml.endsWith("\n")) {
            xml += "\n";
        }

        // 写盘前自检：宁可这次操作失败，也绝不能再写坏用户已有的连接配置
        int firstDeclaration = xml.indexOf("<?xml");
        if (firstDeclaration != 0 || xml.indexOf("<?xml", firstDeclaration + "<?xml".length()) >= 0) {
            throw new IOException("生成的数据源 XML 不合法（XML 声明缺失或重复），已中止写入：" + file.getPath());
        }

        byte[] bytes = xml.getBytes(java.nio.charset.StandardCharsets.UTF_8);

        com.intellij.openapi.vfs.LocalFileSystem fileSystem =
                com.intellij.openapi.vfs.LocalFileSystem.getInstance();
        VirtualFile virtualFile = fileSystem.refreshAndFindFileByIoFile(file);
        if (virtualFile == null) {
            // 文件还不存在：先落盘再刷新，否则 VFS 里找不到这个路径
            java.nio.file.Files.write(file.toPath(), bytes);
            virtualFile = fileSystem.refreshAndFindFileByIoFile(file);
        }
        if (virtualFile == null) {
            LogUtil.error("写入数据源配置失败：" + file.getPath());
            return;
        }

        final VirtualFile target = virtualFile;
        ApplicationManager.getApplication().runWriteAction(() -> {
            try {
                target.setBinaryContent(bytes);
            } catch (IOException e) {
                LogUtil.error("写入数据源配置失败：" + target.getPath(), e);
            }
        });
    }

    /**
     * 打开右侧 Database 面板：IDEA 只有面板初始化时才建立数据源存储并读取配置文件
     */
    private static void activateDatabaseToolWindow(Project project) {
        try {
            com.intellij.openapi.wm.ToolWindowManager manager =
                    com.intellij.openapi.wm.ToolWindowManager.getInstance(project);
            com.intellij.openapi.wm.ToolWindow toolWindow = manager == null ? null : manager.getToolWindow("Database");
            if (toolWindow == null || toolWindow.isVisible()) {
                return;
            }
            toolWindow.activate(null, true);
        } catch (Throwable e) {
            LogUtil.info("打开 Database 面板失败（可手动点开一次）：" + e.getMessage());
        }
    }

    /**
     * 面板已经打开过时，内存里是旧模型，反射尝试让它重读配置文件；失败就等用户重启 IDEA
     */
    private static void reloadDataSourceCache(Project project) {
        String[] classes = {"com.intellij.database.dataSource.DataSourceManagerEx",
                "com.intellij.database.dataSource.LocalDataSourceManager",
                "com.intellij.database.dataSource.DataSourceManager"};
        String[] methods = {"reloadCache", "reloadModels", "reload", "refresh"};
        for (String className : classes) {
            try {
                Class<?> clazz = Class.forName(className);
                Object instance;
                try {
                    instance = clazz.getMethod("getInstance", Project.class).invoke(null, project);
                } catch (Throwable e) {
                    instance = null;
                }
                if (instance == null) {
                    continue;
                }
                for (String method : methods) {
                    try {
                        Method m = clazz.getMethod(method);
                        m.setAccessible(true);
                        m.invoke(instance);
                        return;
                    } catch (Throwable ignore) {
                        // 该方法不存在或不可调用，继续试下一个
                    }
                }
            } catch (Throwable ignore) {
                // 没有安装 Database 插件时正常走到这里
            }
        }
    }

    private static String getDsName(NCDataSourceVO d) {
        return d.getDataSourceName() + '_' + d.getDatabaseUrl();
    }

    /**
     * 获取整个项目依赖库
     *
     * @param project
     * @param vf
     * @param row
     * @param column
     */
    public static void openFile(Project project, VirtualFile vf, int row, int column) {
        com.intellij.openapi.application.ApplicationManager.getApplication()
                .runReadAction(() -> openFile0(project, vf, row, column));
    }

    /**
     * 获取某个 类的psi
     *
     * @param className
     * @param project
     * @param scope
     * @return
     */
    public static Collection<PsiClass> findClassByFullName(String className, Project project, GlobalSearchScope scope) {
        Collection<PsiClass> psiClasses = DumbService.getInstance(project).runReadActionInSmartMode(() -> {
            return findClassByFullName0(className, project, scope);
        });

        return psiClasses;
    }

    public static Collection<PsiClass> findClassByFullName0(String className, Project project,
                                                            GlobalSearchScope scope) {
        if (scope == null) {
            scope = getGlobalSearchScope(project);
        }

        JavaFullClassNameIndex nameIndex = JavaFullClassNameIndex.getInstance();
        Collection<PsiClass> pcs = null;

        try {
            pcs = nameIndex.get(className.hashCode()
                    , project
                    , scope);
        } catch (Throwable exception) {
            //兼容版本
            Method m = null;
            try {
                m = JavaFullClassNameIndex.class.getMethod("get", CharSequence.class, Project.class,
                        GlobalSearchScope.class);
            } catch (Throwable e) {
                Method[] ms = JavaFullClassNameIndex.class.getMethods();
                for (Method m1 : ms) {
                    if (m1.getName().equals("get")) {
                        m = m1;
                        break;
                    }
                }
            }

            if (m != null) {
                try {
                    pcs = (Collection<PsiClass>) m.invoke(nameIndex, className, project, scope);
                } catch (Throwable e1) {
                }
            }
        }

        return pcs;
    }

    public static GlobalSearchScope getGlobalSearchScope(Project project) {
        GlobalSearchScope scope = null;
        try {
            scope = new ProjectAndLibrariesScope(project, true);
        } catch (Throwable exception) {
            try {
                scope = new ProjectAndLibrariesScope(project);
            } catch (Throwable e) {
                Module[] ms = IdeaProjectGenerateUtil.getProjectModules(project);
                Module module = ms[0];
                final LibraryTable.ModifiableModel model =
                        LibraryTablesRegistrar.getInstance().getLibraryTable(project).getModifiableModel();
                for (Module m : ms) {
                    LibraryEx library = (LibraryEx) model.getLibraryByName(ProjectNCConfigUtil.LIB_Middleware_Library);
                    if (library != null) {
                        module = m;
                        break;
                    }
                }
                scope = module.getModuleWithLibrariesScope();
            }
        }

        return scope;
    }

    private static void openFile0(Project project, VirtualFile vf, int row, int column) {
        FileNavigator fileNavigator = FileNavigator.getInstance();
        try {
            if (row < 1 && column < 1) {
                fileNavigator.navigate(new OpenFileDescriptor(project, vf), true);
                return;
            }
        } catch (Throwable exception) {
            exception.printStackTrace();
        }

        final FileEditorManager fileEditorManager = FileEditorManager.getInstance(project);
        ApplicationManager.getApplication().invokeLater(() -> {
            FileEditor[] editor = fileEditorManager.openFile(vf, true);

            // 匹配不到默认编辑器时（典型：.upm 未映射 FileType，被判为 UnknownFileType/二进制），
            // 运行时按扩展名补一次文本类型映射，再重新打开。幂等守卫避免覆盖用户已有映射。
            if (editor.length < 1) {
                forceTextFileTypeIfNeeded(vf);
                editor = fileEditorManager.openFile(vf, true);
            }

            if (editor.length < 1) {
                Editor textEditor = fileEditorManager.openTextEditor(
                        new OpenFileDescriptor(project, vf, Math.max(row, 0), Math.max(column, 0)), true);
                if (textEditor == null) {
                    LogUtil.error("无法以文本方式打开文件：" + vf.getPath());
                    IoUtil.tryOpenFileExpolor(new File(vf.getPath()));
                    return;
                }
                return;
            }

            // 通用定位：OpenFileDescriptor.navigate 对 TextEditor / 非 TextEditor 都处理，
            // row/column 与调用方一致，都是 0-based，不要 +1。
            new OpenFileDescriptor(project, vf, Math.max(row, 0), Math.max(column, 0)).navigate(true);

            // TextEditor 上再做居中/选行增强
            for (FileEditor e : editor) {
                if (e instanceof TextEditor) {
                    final Editor textEditor = ((TextEditor) e).getEditor();

                    final LogicalPosition problemPos = new LogicalPosition(row < 0 ? 0 : row, column < 0 ? 0 : column);
                    textEditor.getCaretModel().moveToLogicalPosition(problemPos);

                    textEditor.getScrollingModel().scrollToCaret(ScrollType.CENTER);
                    textEditor.getCaretModel().getCurrentCaret().selectLineAtCaret();
                }
            }
        }, ModalityState.NON_MODAL);
    }

    /**
     * 当文件没有可用编辑器时，按扩展名强制映射为可文本编辑的 FileType。 <br>
     * 只在当前类型未知或二进制时才改（不覆盖用户已设置的文本/XML 映射）；upm 本质是 XML，
     * 其它未知扩展名退化为 PlainText，保证 openFile 能找到编辑器。
     */
    private static void forceTextFileTypeIfNeeded(@NotNull VirtualFile vf) {
        final String extension = vf.getExtension();
        if (extension == null || extension.isEmpty()) {
            return;
        }
        final FileTypeManager ftm = FileTypeManager.getInstance();
        final FileType current = ftm.getFileTypeByFileName(vf.getName());
        if (current != FileTypes.UNKNOWN && !current.isBinary()) {
            return;
        }
        final FileType target = "upm".equalsIgnoreCase(extension)
                ? XmlFileType.INSTANCE
                : PlainTextFileType.INSTANCE;
        ApplicationManager.getApplication().runWriteAction(() ->
                ftm.associateExtension(target, extension));
    }

    /**
     * 用 IDEA 自己的编辑器打开一个本地文件（不在项目里也可以）。 <br>
     * .xml 会自动走 IDEA 的 XML 编辑器（语法高亮、结构视图、DTD 校验），.java/.js 同理。 <br>
     * 打不开时才退化成用系统默认程序打开。
     *
     * @param project 项目，null 时用默认项目
     * @param file    要打开的文件
     * @return 是否用 IDEA 编辑器打开成功
     */
    public static boolean openInEditor(Project project, File file) {
        Project p = null == project ? getDefaultProject() : project;
        if (p == null || p.isDisposed() || file == null || !file.isFile()) {
            return false;
        }

        // 文件可能不在项目里、VFS 还没记录，所以先刷新再找
        VirtualFile vf = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(file);
        if (vf == null) {
            try {
                Desktop.getDesktop().open(file);
            } catch (Throwable ignore) {
            }
            return false;
        }

        final VirtualFile target = vf;
        ApplicationManager.getApplication().invokeLater(() -> {
            FileEditorManager.getInstance(p).openFile(target, true);
        }, ModalityState.NON_MODAL);

        return true;
    }

    public static void openFile(Project project, String path, int row, int column) {
        // 直接 打开 文件 编辑
        final FileEditorManager fileEditorManager = FileEditorManager.getInstance(project);

        VirtualFile virtualFile = null;

        String jar = "jar://" + StrUtil.replace(StrUtil.replace(path, "\\", "/"), ".jar/", ".jar!/");
        if (jar.toLowerCase().contains(".jar!/")) {
            virtualFile = VirtualFileManager.getInstance().findFileByUrl(jar);
        } else {
            virtualFile = VirtualFileManager.getInstance().findFileByNioPath(new File(path).toPath());
        }

        if (virtualFile == null) {
            IoUtil.tryOpenFileExpolor(new File(path));
            return;
        }

        ActionResultListTable.openFile(project, virtualFile, row, column);
    }
}
