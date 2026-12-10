package com.air.nc5dev.util;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.template.CodeTemplates;
import com.air.nc5dev.vo.ExportContentVO;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.Scanner;
import java.util.UUID;

/**
 * 自动生成补丁xml等云管家信息  <br>
 * <br>
 * <br>
 * <br>
 *
 * @author 唐粟 Email:209308343@qq.com
 * @date 2022/10/10 0010 15:58
 * @project
 * @Version
 */
@Data
@Accessors(chain = true)
public class AutoGenerPathcherInfo4YunGuanJiaUtil {
    SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    String date = simpleDateFormat.format(new Date());
    String fullname;
    String no;
    String v;
    String applyVersion;
    String department;
    String provider;
    boolean deploy = true;
    boolean appleyjar = true;

    /**
     * @param dir       补丁根目录文件夹路径
     * @param name      补丁名称
     * @param ncc       是否ncc
     * @param contentVO
     * @throws Throwable
     */
    public void run(String dir, String name, boolean ncc, ExportContentVO contentVO) throws Throwable {
        File root = new File(dir);
        if (!root.isDirectory()) {
            logToTask(contentVO, "生成云管家描述文件错误：不是目录，" + root.getPath());
            LogUtil.error("生成云管家描述文件错误: not dir , exit." + root.getPath());
            return;
        }

        try {
            readme(dir, name, root, contentVO);
        } catch (Throwable e) {
            e.printStackTrace();
            logToTask(contentVO, "生成 readme.txt 失败：" + e.getMessage());
            LogUtil.error(e.getMessage(), e);
        }

        try {
            packmetadata(dir, name, root, contentVO);
        } catch (Throwable e) {
            e.printStackTrace();
            logToTask(contentVO, "生成 packmetadata.xml 失败：" + e.getMessage());
            LogUtil.error(e.getMessage(), e);
        }

        try {
            installpatch(dir, name, root, contentVO);
        } catch (Throwable e) {
            e.printStackTrace();
            logToTask(contentVO, "生成 installpatch.xml 失败：" + e.getMessage());
            LogUtil.error(e.getMessage(), e);
        }
    }

    private static void logToTask(ExportContentVO contentVO, String message) {
        if (contentVO != null && contentVO.logSink != null) contentVO.logSink.accept(message);
    }

    /** XML 文本转义，但保留中文原文，避免补丁名里的「前端/后端」变成数字实体。 */
    private static String xmlText(String value) {
        return Objects.toString(value, "")
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    public void installpatch(String dir, String name, File root, ExportContentVO contentVO) throws IOException {
        prepareIdentity(name);
        File[] replacements = new File(dir, "replacement").listFiles(File::isDirectory);
        List<String> folders = replacements == null ? List.of() : Arrays.stream(replacements)
                .map(File::getName).filter(folder -> !"sql".equalsIgnoreCase(folder))
                .map(CodeTemplates::xml).collect(Collectors.toList());
        String xml = CodeTemplates.render("patcher/yungu/installpatch.xml", Map.of(
                "folders", folders, "name", xmlText(fullname)));
        writeDescription(dir, "installpatch.xml", xml, contentVO);
    }

    public void packmetadata(String dir, String name, File root, ExportContentVO contentVO) throws IOException {
        prepareIdentity(name);
        String xml = CodeTemplates.render("patcher/yungu/packmetadata.xml", Map.of(
                "name", xmlText(fullname), "id", CodeTemplates.xml(no),
                "date", CodeTemplates.xml(Objects.toString(date, "")),
                "applyVersion", CodeTemplates.xml(Objects.toString(applyVersion, "")),
                "department", CodeTemplates.xml(Objects.toString(department, "")),
                "provider", CodeTemplates.xml(Objects.toString(provider, "")), "deploy", deploy));
        writeDescription(dir, "packmetadata.xml", xml, contentVO);
    }

    public void readme(String dir, String name, File root, ExportContentVO contentVO) throws IOException {
        prepareIdentity(name);
        File[] modules = new File(root, "replacement/modules").listFiles(File::isDirectory);
        String module = modules == null || modules.length == 0 ? "" : modules[0].getName();
        String readme = CodeTemplates.render("patcher/yungu/readme.txt", Map.of(
                "name", fullname, "id", no, "module", module, "date", Objects.toString(date, ""),
                "deploy", deploy, "rebuildApplet", appleyjar));
        writeDescription(dir, "readme.txt", readme, contentVO);
    }

    private void prepareIdentity(String name) {
        if (StrUtil.isBlank(v)) {
            v = "V1";
        }
        fullname = name + "-" + v;
        if (StrUtil.isBlank(no)) {
            no = UUID.randomUUID().toString();
        }
    }

    private void writeDescription(String dir, String filename, String contents, ExportContentVO contentVO) throws IOException {
        File out = new File(dir, filename);
        if (contentVO != null && contentVO.indicator != null) {
            contentVO.indicator.setText("云管家信息文件：" + out.getPath());
            String message = "云管家信息文件，输出路径：" + out.getPath();
            if (contentVO.logSink != null) contentVO.logSink.accept(message);
            else LogUtil.infoAndHide(message);
        }
        outputString2File(out, contents);
    }

    public void outputString2File(File file, String s) throws IOException {
        FileUtil.writeUtf8String(s, file);
    }

    public static File findFirstDir(File[] ss) {
        for (File s : ss) {
            if (s.isDirectory()) {
                return s;
            }
        }
        return null;
    }

    public static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    public static String read2String(InputStream in) {
        return read2String(in, "utf-8");
    }

    public static List<String> read2Strings(InputStream in) {
        return read2Strings(in, "utf-8");
    }

    public static String read2String(InputStream in, String charset) {
        List<String> ss = read2Strings(in, charset);
        return builderString(ss);
    }

    private static String builderString(List<String> ss) {
        StringBuilder sb = new StringBuilder(500);
        for (String s : ss) {
            sb.append(s);

            if (!s.endsWith("\n")) {
                sb.append('\n');
            }

        }
        return sb.toString();
    }

    public static List<String> read2Strings(InputStream in, String charset) {
        Scanner s = new Scanner(in, charset);
        ArrayList sb = new ArrayList(500);
        while (s.hasNextLine()) {
            sb.add(s.nextLine());
        }
        s.close();
        return sb;
    }
}
