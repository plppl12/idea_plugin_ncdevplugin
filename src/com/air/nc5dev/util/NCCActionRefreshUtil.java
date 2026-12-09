package com.air.nc5dev.util;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.air.nc5dev.nccrequstsearch.RequestMappingItemProvider;
import com.air.nc5dev.ui.actionurlsearch.ActionResultListTable;
import com.air.nc5dev.util.idea.ProjectUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.vo.NCCActionInfoVO;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.roots.impl.libraries.LibraryEx;
import com.intellij.openapi.roots.libraries.LibraryTable;
import com.intellij.openapi.roots.libraries.LibraryTablesRegistrar;
import com.intellij.psi.PsiAnnotation;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiClassType;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiReferenceList;
import com.intellij.psi.impl.compiled.ClsFileImpl;
import com.intellij.psi.impl.compiled.ClsJavaCodeReferenceElementImpl;
import com.intellij.psi.impl.java.stubs.index.JavaAnnotationIndex;
import com.intellij.psi.impl.java.stubs.index.JavaSuperClassNameOccurenceIndex;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.ProjectAndLibrariesScope;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Collectors;

/**
 * <br>
 * <br>
 * <br>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2022/2/16 0016 9:16
 * @project
 * @Version
 */
public class NCCActionRefreshUtil {

    public static void reloadProjectAction(Project project) {
        if (project == null) {
            return;
        }

  /*      ProjectUtil.setProject(project);
        if (NcVersionEnum.NCC != ProjectNCConfigUtil.getNCVerSIon()) {

        }*/

        Module[] modules = IdeaProjectGenerateUtil.getProjectModules(project);
        if (modules == null) {
            return;
        }

        //重新扫描前先清掉本项目「按类名 / 按原始 action 名」的索引，避免上一次的旧数据（比如 xml 已删）残留；其他项目的数据不动。
        //但 initScan 是先 loadNCHome 再 reloadProjectAction，HOME 来源的 VO 不能跟着工程旧数据一起清掉，先留一份再写回。
        String projectKey = RequestMappingItemProvider.getKey(project);
        Map<String, List<NCCActionInfoVO>> retainedClass = retainHomeEntries(
                RequestMappingItemProvider.ALL_ACTIONS_BY_CLASS, projectKey);
        Map<String, List<NCCActionInfoVO>> retainedAction = retainHomeEntries(
                RequestMappingItemProvider.ALL_ACTIONS_BY_ACTION_NAME, projectKey);
        if (projectKey != null) {
            RequestMappingItemProvider.ALL_ACTIONS_BY_CLASS.remove(projectKey);
            RequestMappingItemProvider.ALL_ACTIONS_BY_ACTION_NAME.remove(projectKey);
        }

        var configRoots = new java.util.LinkedHashSet<File>();
        for (Module module : modules) {
            for (File client : com.intellij.openapi.application.ReadAction.compute(() -> clientRoots(module))) {
                configRoots.add(new File(client, "yyconfig"));
            }
        }
        for (File yyconfig : configRoots) {
            loadDir4yyconfig(project, yyconfig, NCCActionInfoVO.FROM_SRC);
        }
        for (Module module : modules) {
            File moduleDir = new File(module.getModuleFilePath()).getParentFile();
            File metainf = new File(moduleDir, "META-INF");
            if (metainf.isDirectory()) {
                loadDir4upm(project, metainf, NCCActionInfoVO.FROM_SRC);
            }

            loadServletNoUpm4Src(project, module);
            loadSpringmvc4Src(project, module);
            loadJaxrs4Src(project, module);
        }

        //工程 VO 扫完后再把 HOME VO 写回，保证同一个类/action 名能同时看到 NCHOME 和工程两个来源
        restoreHomeEntries(RequestMappingItemProvider.ALL_ACTIONS_BY_CLASS, projectKey, retainedClass);
        restoreHomeEntries(RequestMappingItemProvider.ALL_ACTIONS_BY_ACTION_NAME, projectKey, retainedAction);
    }

    /**
     * 清空索引前，把指定项目下来自 NCHOME 的 VO 按原索引 key 拷出来。 <br>
     * 索引里的 list 是 {@link Collections#synchronizedList(List)}，遍历必须加锁，且要 new 新 list，
     * 否则原 map 被 remove 后这些条目就丢了。
     *
     * @param root       按类名或按 action 名的索引
     * @param projectKey 项目 key，见 {@link RequestMappingItemProvider#getKey(Project)}
     * @return key → HOME 来源 VO 列表（永不返回 null）
     */
    static Map<String, List<NCCActionInfoVO>> retainHomeEntries(
            Map<String, Map<String, List<NCCActionInfoVO>>> root, String projectKey) {
        Map<String, List<NCCActionInfoVO>> retained = new HashMap<>();
        if (root == null || StringUtil.isBlank(projectKey)) {
            return retained;
        }

        Map<String, List<NCCActionInfoVO>> byKey = root.get(projectKey);
        if (byKey == null) {
            return retained;
        }

        for (Map.Entry<String, List<NCCActionInfoVO>> entry : byKey.entrySet()) {
            List<NCCActionInfoVO> list = entry.getValue();
            if (list == null) {
                continue;
            }

            List<NCCActionInfoVO> homeVos = new ArrayList<>();
            synchronized (list) {
                for (NCCActionInfoVO vo : list) {
                    if (vo != null && vo.getFrom() == NCCActionInfoVO.FROM_HOME) {
                        homeVos.add(vo);
                    }
                }
            }
            if (!homeVos.isEmpty()) {
                retained.put(entry.getKey(), homeVos);
            }
        }
        return retained;
    }

    /**
     * 把先前留下的 HOME VO 重新写回索引，复用和正常扫描一致的去重逻辑，避免和刚扫出来的工程 VO 重复。
     *
     * @param root       按类名或按 action 名的索引
     * @param projectKey 项目 key
     * @param retained   {@link #retainHomeEntries(Map, String)} 的结果
     */
    static void restoreHomeEntries(Map<String, Map<String, List<NCCActionInfoVO>>> root,
                                   String projectKey,
                                   Map<String, List<NCCActionInfoVO>> retained) {
        if (root == null || StringUtil.isBlank(projectKey)
                || retained == null || retained.isEmpty()) {
            return;
        }

        for (Map.Entry<String, List<NCCActionInfoVO>> entry : retained.entrySet()) {
            List<NCCActionInfoVO> homeVos = entry.getValue();
            if (homeVos == null) {
                continue;
            }
            for (NCCActionInfoVO vo : homeVos) {
                indexInto(root, projectKey, entry.getKey(), vo);
            }
        }
    }

    public static void loadJaxrs4Src(Project project, Module module) {
        loadJaxrs(project, module);
    }

    public static void loadSpringmvc4Src(Project project, Module module) {
        loadSpringmvc(project, module);
    }

    public static void loadServletNoUpm4Src(Project project, Module module) {
        loadServletNoUpm(project, module);
    }

    private static void loadDir4upm(Project project, File metainf, int from) {
        if (!metainf.isDirectory()) {
            return;
        }

        File[] fs = metainf.listFiles();
        if (CollUtil.isEmpty(fs)) {
            return;
        }

        for (File f : fs) {
            if (!f.isFile()
                    || !StringUtil.containsAny(f.getName().toLowerCase(), ".xml", ".upm")) {
                continue;
            }

            loadUpm(project, f, from);
        }
    }

    /**
     * @param project
     * @param f
     * @param from    {@link com.air.nc5dev.vo.NCCActionInfoVO#FROM_SRC 等}
     */
    public static void loadUpm(Project project, File f, int from) {
        if (f == null || !f.isFile()) {
            return;
        }

        Document document = XmlUtil.xmlFile2Document2(f);
        Element rootElement = XmlUtil.getRootElement(document);
        if (rootElement == null) {
            return;
        }

        List<Element> es = new LinkedList<>();

        NodeList publicList = rootElement.getElementsByTagName("public");
        if (publicList != null) {
            for (int i = 0; i < publicList.getLength(); i++) {
                if (publicList.item(i) instanceof Element) {
                    es.add((Element) publicList.item(i));
                }
            }
        }
        List<String> lines = FileUtil.readUtf8Lines(f);
        LinkedList<NCCActionInfoVO> vos = new LinkedList<>();
        for (Element p : es) {
            NodeList compomentList = p.getElementsByTagName("component");

            for (int x = 0; x < compomentList.getLength(); x++) {
                Element c = (Element) compomentList.item(x);
                Map<String, Object> map = XmlUtil.xmlToMap(c);
                if (CollUtil.isEmpty(map)) {
                    continue;
                }

                if (!StringUtil.isAllNotBlank((String) map.get("implementation")
                        , c.getAttribute("name"))
                        || !"NONE".equals(c.getAttribute("tx"))
                        || !"false".equals(c.getAttribute("remote"))
                        || (c.getElementsByTagName("interface") != null && c.getElementsByTagName("interface").getLength() > 0)
                ) {
                    continue;
                }

                NCCActionInfoVO vo = new NCCActionInfoVO();
                vo.setXmlPath(f.getPath());
                vo.setClazz((String) map.get("implementation"));
                vo.setName(ProjectNCConfigUtil.getNCClientIP() + ":"
                        + StringUtil.get(ProjectNCConfigUtil.getNCClientPort(), "80")
                        + "/service/" + c.getAttribute("name"));
                vo.setLabel(StringUtil.get(c.getAttribute("label")) + "  -UPM文件配置的Servlet");
                vo.setAppcode("UPM配置的Servlet");
                vo.setProject(project != null ? project.getBasePath() : null);
                vo.setFrom(from);
                vo.setType(NCCActionInfoVO.TYPE_UPM);
                vo.setClazz(StrUtil.trim(vo.getClazz()));

                matchRowColumn(lines, vo);

                vos.add(vo);
            }
        }

        if (CollUtil.isNotEmpty(vos)) {
            set2Cache(project, vos);
        }
    }

    public static List<File> clientRoots(Module module) {
        var roots = new java.util.LinkedHashSet<File>();
        var moduleRoot = new File(module.getModuleFilePath()).getParentFile();
        addClientRoots(roots, moduleRoot);
        var manager = ModuleRootManager.getInstance(module);
        for (VirtualFile root : manager.getContentRoots()) {
            addClientRoots(roots, new File(root.getPath()));
        }
        for (VirtualFile root : manager.getSourceRoots()) {
            File folder = new File(root.getPath());
            for (File parent = folder; parent != null; parent = parent.getParentFile()) {
                if ("client".equalsIgnoreCase(parent.getName())) {
                    roots.add(parent);
                    roots.add(folder);
                    break;
                }
            }
        }
        return new ArrayList<>(roots);
    }

    private static void addClientRoots(java.util.Set<File> roots, File root) {
        roots.add(new File(root, "src/client"));
        roots.add(new File(root, "client"));
    }

    public static void loadDir4yyconfig(Project project, File yyconfig, int from) {
        scanConfigFiles(project, new File(yyconfig, "modules"), from);
    }

    private static boolean isConfigXml(String path) {
        String normalized = path.replace('\\', '/').toLowerCase(Locale.ROOT);
        return normalized.endsWith(".xml") && normalized.matches(".*(?:^|/)yyconfig/modules/.*/config/(?:actions?|authorizes?)/[^/]+");
    }

    private static boolean isAuthorization(String path) {
        String normalized = path.replace('\\', '/').toLowerCase(Locale.ROOT);
        return normalized.contains("/config/authorize/") || normalized.contains("/config/authorizes/");
    }

    private static void scanConfigFiles(Project project, File root, int from) {
        if (!root.isDirectory()) {
            return;
        }
        List<NCCActionInfoVO> records = new ArrayList<>();
        try (var files = java.nio.file.Files.walk(root.toPath())) {
            files.filter(java.nio.file.Files::isRegularFile)
                    .filter(path -> isConfigXml(path.toString()))
                    .forEach(path -> {
                        try {
                            readConfig(project, path.toString(), java.nio.file.Files.readAllBytes(path), from, records);
                        } catch (Exception error) {
                            LogUtil.infoAndHide("读取 Action 配置失败：" + path + " " + error.getMessage());
                        }
                    });
        } catch (java.io.IOException error) {
            LogUtil.infoAndHide("扫描 Action 配置失败：" + root + " " + error.getMessage());
        }
        cacheConfigs(project, records);
    }

    private static void readConfig(Project project, String path, byte[] bytes, int from, List<NCCActionInfoVO> records)
            throws Exception {
        Document document = XmlUtil.xmlFile2Document2(new ByteArrayInputStream(bytes));
        Element root = XmlUtil.getRootElement(document);
        if (root == null) {
            return;
        }
        List<String> lines = IoUtil.readUtf8Lines(new ByteArrayInputStream(bytes), new ArrayList<>());
        String source = String.join("\n", lines);
        Map<String, Integer> offsets = new HashMap<>();
        if (isAuthorization(path)) {
            NodeList authorizations = root.getElementsByTagName("authorize");
            for (int index = 0; index < authorizations.getLength(); index++) {
                Element authorization = (Element) authorizations.item(index);
                Element actions = XmlUtil.getElement(authorization, "actions");
                if (actions == null) {
                    continue;
                }
                NodeList names = actions.getElementsByTagName("action");
                for (int item = 0; item < names.getLength(); item++) {
                    String name = names.item(item).getTextContent().trim();
                    if (name.isEmpty()) {
                        continue;
                    }
                    NCCActionInfoVO vo = NCCActionInfoVO.builder().build();
                    vo.setProject(project.getBasePath());
                    vo.setFrom(from);
                    vo.setType(NCCActionInfoVO.TYPE_ACTION);
                    vo.setName(name);
                    vo.setActionName(name);
                    vo.setAppcode(XmlUtil.elementText(authorization, "appcode"));
                    vo.setAuthPath(path);
                    int[] location = findLocation(source, "action", name, offsets);
                    vo.setAuth_row(location[0]);
                    vo.setAuth_column(location[1]);
                    records.add(vo);
                }
            }
            return;
        }
        NodeList actions = root.getElementsByTagName("action");
        for (int index = 0; index < actions.getLength(); index++) {
            NCCActionInfoVO vo = XmlUtil.xmlToBean(actions.item(index), NCCActionInfoVO.class);
            if (StringUtil.isBlank(vo.getName()) || StringUtil.isBlank(vo.getClazz())) {
                continue;
            }
            String name = vo.getName().trim();
            vo.setActionName(name);
            vo.setName(ProjectNCConfigUtil.getNCClientIP(project) + ":" + StringUtil.get(ProjectNCConfigUtil.getNCClientPort(project), "80")
                    + "/nccloud/" + name.replace('.', '/') + ".do");
            vo.setClazz(vo.getClazz().trim());
            vo.setProject(project.getBasePath());
            vo.setType(NCCActionInfoVO.TYPE_ACTION);
            vo.setFrom(from);
            vo.setXmlPath(path);
            int[] location = findLocation(source, "name", name, offsets);
            vo.setRow(location[0]);
            vo.setColumn(location[1]);
            records.add(vo);
        }
    }

    private static void cacheConfigs(Project project, List<NCCActionInfoVO> records) {
        String key = RequestMappingItemProvider.getKey(project);
        Map<String, NCCActionInfoVO> firstAuthorization = new HashMap<>();
        List<NCCActionInfoVO> registrations = new ArrayList<>();
        for (NCCActionInfoVO vo : records) {
            if (StringUtil.isBlank(vo.getXmlPath())) {
                indexByActionName(key, vo);
                firstAuthorization.putIfAbsent(vo.getActionName(), vo);
            } else {
                registrations.add(vo);
            }
        }
        for (NCCActionInfoVO vo : registrations) {
            NCCActionInfoVO auth = firstAuthorization.get(vo.getActionName());
            if (auth != null) {
                vo.setAuthPath(auth.getAuthPath());
                vo.setAppcode(auth.getAppcode());
                vo.setAuth_row(auth.getAuth_row());
                vo.setAuth_column(auth.getAuth_column());
            }
        }
        set2Cache(project, registrations);
    }

    private static void set2Cache(Project project, List<NCCActionInfoVO> vos) {
        String pkey = RequestMappingItemProvider.getKey(project);
        final String key = pkey == null ? "" : pkey;
        //注册到缓存里
        for (NCCActionInfoVO vo : vos) {
            //所有的 url信息, key=project getBasePath(),value={key=url完整地址，value=url信息}
            RequestMappingItemProvider.ALL_ACTIONS.computeIfAbsent(key
                    , k -> new ConcurrentHashMap<>()).put(vo.getName().toLowerCase(), vo);

            //同时按类名注册一份，给编辑器里的内联提示用
            indexByClass(key, vo);
            //按原始点分 action 名注册一份，给鉴权 xml 里的内联提示反查用
            indexByActionName(key, vo);
        }
    }

    /**
     * 追加 xmlPath（Servlet / SpringMVC / JaxRs 的类型没有配置 xml，只能记实现类文件路径）。 <br>
     * 老实现直接字符串相加，同一个类被扫到多次时路径会重复追加、越拼越长，
     * 这里做去重，并用空格分隔（点击时会按空格拆成多个候选路径逐个尝试）。
     *
     * @param vo   action 信息
     * @param path 要追加的路径
     */
    private static void appendXmlPath(NCCActionInfoVO vo, String path) {
        if (vo == null || StrUtil.isBlank(path)) {
            return;
        }
        String old = StrUtil.blankToDefault(vo.getXmlPath(), "");
        if (StrUtil.contains(old, path)) {
            return;
        }
        vo.setXmlPath(old.isEmpty() ? path : old + " " + path);
    }

    /**
     * 把一条 action 注册进「按类名」索引。 <br>
     * key 和 {@link RequestMappingItemProvider#ALL_ACTIONS} 一样统一用 getKey(project)，两处必须一致否则查不到。
     *
     * @param key 项目 key，见 {@link RequestMappingItemProvider#getKey(Project)}
     * @param vo  action 信息
     */
    public static void indexByClass(String key, NCCActionInfoVO vo) {
        if (StringUtil.isBlank(key) || vo == null || StringUtil.isBlank(vo.getClazz())) {
            return;
        }
        indexInto(RequestMappingItemProvider.ALL_ACTIONS_BY_CLASS, key,
                vo.getClazz().trim().toLowerCase(Locale.ROOT), vo);
    }

    /**
     * 把一条 action 注册进「按原始点分 action 名」索引。 <br>
     * key 和 {@link RequestMappingItemProvider#ALL_ACTIONS} 一样统一用 getKey(project)，两处必须一致否则查不到。
     *
     * @param key 项目 key，见 {@link RequestMappingItemProvider#getKey(Project)}
     * @param vo  action 信息
     */
    private static void indexByActionName(String key, NCCActionInfoVO vo) {
        if (StringUtil.isBlank(key) || vo == null || StringUtil.isBlank(vo.getActionName())) {
            return;
        }
        indexInto(RequestMappingItemProvider.ALL_ACTIONS_BY_ACTION_NAME, key,
                vo.getActionName().trim().toLowerCase(Locale.ROOT), vo);
    }

    /**
     * 索引写入的统一实现：正常扫描（{@link #indexByClass(String, NCCActionInfoVO)} /
     * {@link #indexByActionName(String, NCCActionInfoVO)}）和 HOME VO 回填都走这里，去重规则只有一份。 <br>
     * 同一个 type+url+xmlPath 不重复加，防止多次 build 或回填时累积。
     *
     * @param root     目标索引
     * @param key      项目 key
     * @param indexKey 类名或原始 action 名（已小写）
     * @param vo       要写入的 action 信息
     */
    private static void indexInto(Map<String, Map<String, List<NCCActionInfoVO>>> root,
                                  String key, String indexKey, NCCActionInfoVO vo) {
        if (root == null || StringUtil.isBlank(key) || StringUtil.isBlank(indexKey) || vo == null) {
            return;
        }

        List<NCCActionInfoVO> list = root.computeIfAbsent(key, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(indexKey, k -> Collections.synchronizedList(new ArrayList<>()));

        synchronized (list) {
            for (NCCActionInfoVO it : list) {
                if (it != null
                        && it.getType() == vo.getType()
                        && StringUtil.get(it.getName()).equals(StringUtil.get(vo.getName()))
                        && StringUtil.get(it.getXmlPath()).equals(StringUtil.get(vo.getXmlPath()))
                        && it.getRow() == vo.getRow()
                        && (StringUtil.isNotBlank(vo.getXmlPath())
                            || (StringUtil.get(it.getAuthPath()).equals(StringUtil.get(vo.getAuthPath()))
                                && it.getAuth_row() == vo.getAuth_row()
                                && StringUtil.get(it.getAppcode()).equals(StringUtil.get(vo.getAppcode()))))) {
                    return;
                }
            }
            list.add(vo);
        }
    }

    /**
     * 载入 nchome里的 各种url
     *
     * @param project
     */
    public static void loadNCHome(Project project) {
        ProjectUtil.setProject(project);
        ProjectNCConfigUtil.initConfigFile(project);
        File ncHome = ProjectNCConfigUtil.getNCHome(project);
        if (ncHome == null) {
            return;
        }

        if (!ncHome.isDirectory()) {
            return;
        }
        File hotwebs = new File(ncHome, "hotwebs");
        if (!hotwebs.isDirectory()) {
            return;
        }
        File nccloud = new File(hotwebs, "nccloud");
        if (!nccloud.isDirectory()) {
            return;
        }
        File webinf = new File(nccloud, "WEB-INF");
        if (!webinf.isDirectory()) {
            return;
        }

        //读取lib jar
        File lib = new File(webinf, "lib");
        File[] libraryFiles = lib.listFiles();
        if (libraryFiles != null) {
            Arrays.sort(libraryFiles);
            for (File file : libraryFiles) {
                if (file.isFile() && file.getName().toLowerCase().endsWith(".jar")) {
                    loadYyconfigmodulesDir4Jar(project, file);
                }
            }
        }

        scanConfigFiles(project, webinf, NCCActionInfoVO.FROM_HOME);
        loadDir4yyconfig(project, new File(nccloud, "yyconfig"), NCCActionInfoVO.FROM_HOME);

        //载入UPM
        File modules = new File(ncHome, "modules");
        if (!modules.isDirectory()) {
            return;
        }
        File[] ms = modules.listFiles();
        for (File m : ms) {
            if (!m.isDirectory()) {
                continue;
            }

            File metainf = new File(m, "META-INF");
            if (metainf.isDirectory()) {
                loadDir4upm(project, metainf, NCCActionInfoVO.FROM_HOME);
            }
        }

        loadServletNoUpm4NCHOME(project);
        loadSpringmvc4NCHOME(project);
        loadJaxrs4NCHOME(project);
    }

    public static void loadJaxrs4NCHOME(Project project) {
        loadJaxrs(project, null);
    }

    public static void loadSpringmvc4NCHOME(Project project) {
        loadSpringmvc(project, null);
    }

    public static void loadServletNoUpm4NCHOME(Project project) {
        loadServletNoUpm(project, null);
    }

    /**
     * @param project
     * @param module  可空
     * @param from    {@link NCCActionInfoVO#FROM_SRC 等}
     */
    public static void loadServletNoUpm(Project project, Module module) {
        com.intellij.openapi.application.ApplicationManager.getApplication()
                .runReadAction(() -> loadServletNoUpm0(project, module));
    }

    private static void loadServletNoUpm0(Project project, Module module) {
        int from = module == null ? NCCActionInfoVO.FROM_HOME : NCCActionInfoVO.FROM_SRC;
        if (module == null) {
            Module[] ms = IdeaProjectGenerateUtil.getProjectModules(project);
            final LibraryTable.ModifiableModel model =
                    LibraryTablesRegistrar.getInstance().getLibraryTable(project).getModifiableModel();
            for (Module m : ms) {
                LibraryEx library = (LibraryEx) model.getLibraryByName(ProjectNCConfigUtil.LIB_Middleware_Library);
                if (library != null) {
                    module = m;
                    break;
                }
            }
        }

        GlobalSearchScope scope = null;
        if (from == NCCActionInfoVO.FROM_HOME) {
            try {
                scope = new ProjectAndLibrariesScope(project, true);
            } catch (Throwable exception) {
                scope = new ProjectAndLibrariesScope(project);
            }
        } else {
            scope = module.getModuleScope(false);
        }

        if (scope == null) {
            scope = module.getModuleWithLibrariesScope();
        }

        Collection<PsiReferenceList> refList = JavaSuperClassNameOccurenceIndex.getInstance()
                .get("IHttpServletAdaptor"
                        , project
                        , scope
                );

        if (CollUtil.isEmpty(refList)) {
            return;
        }

        RequestMappingItemProvider.ALL_ACTIONS.putIfAbsent(RequestMappingItemProvider.getKey(project)
                , new ConcurrentHashMap<>(30000));
        Map<String, NCCActionInfoVO> actionInfoVOMap =
                RequestMappingItemProvider.ALL_ACTIONS.get(RequestMappingItemProvider.getKey(project));
        for (PsiReferenceList ref : refList) {
            PsiElement pe = ref.getParent().getParent();
            if (!(pe instanceof ClsFileImpl)) {
                continue;
            }

            ClsFileImpl pclz = (ClsFileImpl) pe;
            PsiElement[] cs = pclz.getChildren();
            if (CollUtil.isEmpty(cs)) {
                continue;
            }

            String moduleName = from == NCCActionInfoVO.FROM_SRC ? module.getName() : getNCModule(pclz);

            for (PsiElement pce : cs) {
                if (!(pce instanceof PsiClass)) {
                    continue;
                }

                PsiClass clz = (PsiClass) pce;

                if (!hasInterface(clz, "nc.bs.framework.adaptor.IHttpServletAdaptor")) {
                    continue;
                }

                NCCActionInfoVO v = actionInfoVOMap.values().stream()
                        .filter(vo -> clz.getQualifiedName().equals(vo.getClazz())).findAny().orElse(null);
                if (v != null && v.getType() == NCCActionInfoVO.TYPE_UPM) {
                    continue;
                }

                if (v == null) {
                    v = new NCCActionInfoVO();
                    v.setClazz(clz.getQualifiedName());
                    v.setType(NCCActionInfoVO.TYPE_SERVLET);
                    v.setFrom(from);
                    v.setName(ProjectNCConfigUtil.getNCClientIP() + ":"
                            + StringUtil.get(ProjectNCConfigUtil.getNCClientPort(), "80")
                            + "/servlet/~" + moduleName + "/" + v.getClazz());
                    v.setLabel("非UPM配置的Servlet");
                    v.setXmlPath("");
                    actionInfoVOMap.put(v.getName(), v);
                }

                appendXmlPath(v, pclz.getVirtualFile().getPath());
                v.getNavigatables().add(clz);
            }
        }

        //非 UPM 的 Servlet 不走 set2Cache，这里也按类名索引一份，编辑器内联提示才看得到
        String servletKey = RequestMappingItemProvider.getKey(project);
        if (servletKey != null) {
            for (NCCActionInfoVO v : actionInfoVOMap.values()) {
                indexByClass(servletKey, v);
            }
        }
    }

    public static String getNCModule(ClsFileImpl pclz) {
        String name = "未知模块";
        if (pclz == null) {
            return name;
        }

        if (pclz.getVirtualFile() == null) {
            return name;
        }

        name = pclz.getVirtualFile().getPath();
        name = StringUtil.replaceAll(name, "/", ".");
        name = StringUtil.replaceAll(name, "\\", ".");
        name = name.substring(2);

        String nchome = ProjectNCConfigUtil.getNCHomePath();
        nchome = StringUtil.replaceAll(nchome, "/", ".");
        nchome = StringUtil.replaceAll(nchome, "\\", ".");
        nchome = nchome.substring(2);

        name = StringUtil.removeStart(name, nchome).trim();
        if (name.charAt(0) == '.') {
            name = name.substring(1);
        }

        return StringUtil.splitToArray(name, '.')[1];
    }

    public static PsiAnnotation getClassAnnotation(PsiClass psiClass, String... qualifiedName) {
        if (qualifiedName.length < 1) {
            return null;
        }
        PsiAnnotation annotation;
        for (String name : qualifiedName) {
            annotation = psiClass.getAnnotation(name);
            if (annotation != null) {
                return annotation;
            }
        }
        List<PsiClass> classes = new ArrayList<>();
        classes.add(psiClass.getSuperClass());
        classes.addAll(Arrays.asList(psiClass.getInterfaces()));
        for (PsiClass superPsiClass : classes) {
            if (superPsiClass == null) {
                continue;
            }
            PsiAnnotation classAnnotation = getClassAnnotation(superPsiClass, qualifiedName);
            if (classAnnotation != null) {
                return classAnnotation;
            }
        }
        return null;
    }

    public static boolean hasInterface(PsiClass clz, String interfacename) {
        if (clz == null) {
            return false;
        }

        PsiClassType[] is = clz.getImplementsListTypes();
        if (is == null) {
            return false;
        }

        for (PsiClassType it : is) {
            if (it.getPsiContext() instanceof ClsJavaCodeReferenceElementImpl) {
                if (interfacename.equals(((ClsJavaCodeReferenceElementImpl) it.getPsiContext()).getCanonicalText())) {
                    return true;
                }
            }
        }

        return false;
    }

    public static void loadJaxrs(Project project, Module module) {
        com.intellij.openapi.application.ApplicationManager.getApplication()
                .runReadAction(() -> loadJaxrs0(project, module));
    }

    //TODO
    private static void loadJaxrs0(Project project, Module module) {
        if (project != null) {
            return;
        }

        int from = module == null ? NCCActionInfoVO.FROM_HOME : NCCActionInfoVO.FROM_SRC;
        if (module == null) {
            Module[] ms = IdeaProjectGenerateUtil.getProjectModules(project);
            final LibraryTable.ModifiableModel model =
                    LibraryTablesRegistrar.getInstance().getLibraryTable(project).getModifiableModel();
            for (Module m : ms) {
                LibraryEx library = (LibraryEx) model.getLibraryByName(ProjectNCConfigUtil.LIB_Middleware_Library);
                if (library != null) {
                    module = m;
                    break;
                }
            }
        }

        GlobalSearchScope scope = null;
        if (from == NCCActionInfoVO.FROM_HOME) {
            try {
                scope = new ProjectAndLibrariesScope(project, true);
            } catch (Throwable exception) {
                scope = new ProjectAndLibrariesScope(project);
            }
        } else {
            scope = module.getModuleScope(false);
        }

        if (scope == null) {
            scope = module.getModuleWithLibrariesScope();
        }

        Collection<PsiAnnotation> refList = JavaAnnotationIndex.getInstance().get(
                "Path"
                , project
                , scope
        );

        if (CollUtil.isEmpty(refList)) {
            return;
        }

        RequestMappingItemProvider.ALL_ACTIONS.putIfAbsent(RequestMappingItemProvider.getKey(project)
                , new ConcurrentHashMap<>(30000));
        Map<String, NCCActionInfoVO> actionInfoVOMap =
                RequestMappingItemProvider.ALL_ACTIONS.get(RequestMappingItemProvider.getKey(project));
        for (PsiAnnotation ref : refList) {
            PsiElement pe = ref.getParent().getParent();
            if (!(pe instanceof PsiClass)) {
                continue;
            }

            PsiClass pclz = (PsiClass) pe;
            PsiElement[] cs = pclz.getChildren();
            if (CollUtil.isEmpty(cs)) {
                continue;
            }

            String moduleName = from == NCCActionInfoVO.FROM_SRC ? module.getName() : getNCModule((ClsFileImpl) pclz);

            for (PsiElement pce : cs) {
                if (!(pce instanceof PsiClass)) {
                    continue;
                }

                PsiClass clz = (PsiClass) pce;

                if (!hasInterface(clz, "nc.bs.framework.adaptor.IHttpServletAdaptor")) {
                    continue;
                }

                NCCActionInfoVO v = actionInfoVOMap.values().stream()
                        .filter(vo -> clz.getQualifiedName().equals(vo.getClazz())).findAny().orElse(null);
                if (v != null && v.getType() == NCCActionInfoVO.TYPE_UPM) {
                    continue;
                }

                if (v == null) {
                    v = new NCCActionInfoVO();
                    v.setClazz(clz.getQualifiedName());
                    v.setType(NCCActionInfoVO.TYPE_JAXRS);
                    v.setFrom(from);
                    v.setName(ProjectNCConfigUtil.getNCClientIP() + ":"
                            + StringUtil.get(ProjectNCConfigUtil.getNCClientPort(), "80")
                            + "/servlet/~" + moduleName + "/" + v.getClazz());
                    v.setLabel("非UPM配置的Servlet");
                    v.setXmlPath("");
                    actionInfoVOMap.put(v.getName(), v);
                }

                appendXmlPath(v, ActionResultListTable.getPsiClassFile(pclz).getPath());
                v.getNavigatables().add(clz);
            }
        }
    }

    public static void loadSpringmvc(Project project, Module module) {
        com.intellij.openapi.application.ApplicationManager.getApplication()
                .runReadAction(() -> loadSpringmvc0(project, module));
    }

    //TODO
    private static void loadSpringmvc0(Project project, Module module) {
        if (project != null) {
            return;
        }

        int from = module == null ? NCCActionInfoVO.FROM_HOME : NCCActionInfoVO.FROM_SRC;
        if (module == null) {
            Module[] ms = IdeaProjectGenerateUtil.getProjectModules(project);
            final LibraryTable.ModifiableModel model =
                    LibraryTablesRegistrar.getInstance().getLibraryTable(project).getModifiableModel();
            for (Module m : ms) {
                LibraryEx library = (LibraryEx) model.getLibraryByName(ProjectNCConfigUtil.LIB_Middleware_Library);
                if (library != null) {
                    module = m;
                    break;
                }
            }
        }

        GlobalSearchScope scope = null;
        if (from == NCCActionInfoVO.FROM_HOME) {
            try {
                scope = new ProjectAndLibrariesScope(project, true);
            } catch (Throwable exception) {
                scope = new ProjectAndLibrariesScope(project);
            }
        } else {
            scope = module.getModuleScope(false);
        }

        if (scope == null) {
            scope = module.getModuleWithLibrariesScope();
        }

        Collection<PsiReferenceList> refList = JavaSuperClassNameOccurenceIndex.getInstance()
                .get("IHttpServletAdaptor"
                        , project
                        , scope
                );

        if (CollUtil.isEmpty(refList)) {
            return;
        }

        RequestMappingItemProvider.ALL_ACTIONS.putIfAbsent(RequestMappingItemProvider.getKey(project)
                , new ConcurrentHashMap<>(30000));
        Map<String, NCCActionInfoVO> actionInfoVOMap =
                RequestMappingItemProvider.ALL_ACTIONS.get(RequestMappingItemProvider.getKey(project));
        for (PsiReferenceList ref : refList) {
            PsiElement pe = ref.getParent().getParent();
            if (!(pe instanceof ClsFileImpl)) {
                continue;
            }

            ClsFileImpl pclz = (ClsFileImpl) pe;
            PsiElement[] cs = pclz.getChildren();
            if (CollUtil.isEmpty(cs)) {
                continue;
            }

            String moduleName = from == NCCActionInfoVO.FROM_SRC ? module.getName() : getNCModule(pclz);

            for (PsiElement pce : cs) {
                if (!(pce instanceof PsiClass)) {
                    continue;
                }

                PsiClass clz = (PsiClass) pce;

                if (!hasInterface(clz, "nc.bs.framework.adaptor.IHttpServletAdaptor")) {
                    continue;
                }

                NCCActionInfoVO v = actionInfoVOMap.values().stream()
                        .filter(vo -> clz.getQualifiedName().equals(vo.getClazz())).findAny().orElse(null);
                if (v != null && v.getType() == NCCActionInfoVO.TYPE_UPM) {
                    continue;
                }

                if (v == null) {
                    v = new NCCActionInfoVO();
                    v.setClazz(clz.getQualifiedName());
                    v.setType(NCCActionInfoVO.TYPE_SERVLET);
                    v.setFrom(from);
                    v.setName(ProjectNCConfigUtil.getNCClientIP() + ":"
                            + StringUtil.get(ProjectNCConfigUtil.getNCClientPort(), "80")
                            + "/servlet/~" + moduleName + "/" + v.getClazz());
                    v.setLabel("非UPM配置的Servlet");
                    v.setXmlPath("");
                    actionInfoVOMap.put(v.getName(), v);
                }

                appendXmlPath(v, pclz.getVirtualFile().getPath());
                v.getNavigatables().add(clz);
            }
        }
    }

    /**
     * jar
     *
     * @param project
     * @param file
     */
    public static void loadYyconfigmodulesDir4Jar(Project project, File jar) {
        List<NCCActionInfoVO> records = new ArrayList<>();
        try (JarFile archive = new JarFile(jar)) {
            var entries = archive.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (!entry.isDirectory() && isConfigXml(entry.getName())) {
                    try (InputStream input = archive.getInputStream(entry)) {
                        readConfig(project, jar.getPath() + File.separator + entry.getName(),
                                IoUtil.readBytes(input), NCCActionInfoVO.FROM_HOME, records);
                    } catch (Exception error) {
                        LogUtil.infoAndHide("读取 JAR Action 配置失败：" + entry.getName() + " " + error.getMessage());
                    }
                }
            }
        } catch (java.io.IOException error) {
            LogUtil.infoAndHide("读取 Action JAR 失败：" + jar + " " + error.getMessage());
        }
        cacheConfigs(project, records);
    }

    private static void matchRowColumn(List<String> lines, NCCActionInfoVO vo) {
        for (int x = 0; x < lines.size(); x++) {
            if (lines.get(x).contains(vo.getClazz())) {
                vo.setRow(x);
                vo.setColumn(lines.get(x).indexOf(vo.getClazz()));
                break;
            }
        }
    }

    private static int[] findLocation(String text, String tag, String name, Map<String, Integer> offsets) {
        var expression = java.util.regex.Pattern.compile("<" + tag + "\\b[^>]*>\\s*("
                + java.util.regex.Pattern.quote(name) + ")\\s*</" + tag + "\\s*>");
        var matcher = expression.matcher(text);
        if (!matcher.find(offsets.getOrDefault(name, 0))) {
            return new int[]{0, 0};
        }
        offsets.put(name, matcher.end());
        int line = 0;
        int start = -1;
        for (int next = text.indexOf('\n'); next >= 0 && next < matcher.start(1); next = text.indexOf('\n', next + 1)) {
            line++;
            start = next;
        }
        return new int[]{line, matcher.start(1) - start - 1};
    }
}
