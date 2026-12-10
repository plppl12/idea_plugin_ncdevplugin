package com.air.nc5dev.editor.bmf.publish.generate_nc6;

import com.air.nc5dev.editor.bmf.canvas.BmfCanvasDocument;
import com.air.nc5dev.util.template.CodeTemplates;
import org.dom4j.Element;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 按官方 UAP-STUDIO 模板清单生成 NC6 节点发布的全部文件。
 *
 * <p>116 个官方 Velocity 模板已 1:1 转成插件自己的 Thymeleaf TEXT 模板，放在
 * templates/bmf/official_nc6/ 下按单据类型分子目录。官方每种单据类型生成 15-43 个文件，
 * 本类枚举对应类型的全部 .tpl 并逐一渲染；文件路径中的 ${变量} 用官方 context 渲染后
 * 作为实际文件名，做到文件数量、文件名、内容结构与官方 1:1 对齐。产物保持 JDK6 语法。</p>
 */
public final class BmfSwingOfficialSources {
    private static final String PREFIX = "bmf/official_nc6/";

    private BmfSwingOfficialSources() {
    }

    public static void generate(Map<String, String> files, BmfCanvasDocument model, List<Element> entities,
                                BmfSwingNodePlan.Request request, String billId, String queryId,
                                BmfSwingEditSources editSources) {
        String type = BmfSwingOfficialContext.officialType(request.kind);
        Map<String, Object> context = BmfSwingOfficialContext.build(model, entities, request,
                billId, queryId, editSources);
        for (String template : listTemplates(type)) {
            // CodeTemplates.render 会自动补 .tpl 后缀，这里传去掉后缀的模板名。
            String templateName = template.endsWith(".tpl")
                    ? template.substring(0, template.length() - 4) : template;
            String content = CodeTemplates.render(PREFIX + type + "/" + templateName, context);
            // 文件名本身含 ${变量}（如 ${funCode}.upm.tpl），单独渲染得到实际输出文件名。
            String outputPath = CodeTemplates.renderInline(template, context).trim();
            if (outputPath.endsWith(".tpl")) {
                outputPath = outputPath.substring(0, outputPath.length() - 4);
            }
            // 官方 .vm 模板名用点号描述包路径（如 nc.bs.pub.action.N_XXX_SAVE.java），
            // 必须还原成真实目录，否则会生成「nc.bs.pub.action.N_XXX_SAVE.java」这种字面量文件名。
            outputPath = restorePackagePath(outputPath);
            files.put(outputPath, content);
        }
    }

    /**
     * 官方模板清单中 src/ 下的「包名.类名.java」和「包名.文件名.xml」必须转成
     * 「包名/目录/类名.java」结构；client/service/META-INF 等平铺资源保持原名。
     */
    private static String restorePackagePath(String rendered) {
        String path = rendered.replace('\\', '/');
        if (!path.startsWith("src/")) {
            return path;
        }
        int slash = path.lastIndexOf('/');
        String dir = path.substring(0, slash + 1);
        String file = path.substring(slash + 1);
        int dot = file.lastIndexOf('.');
        if (dot <= 0) {
            return path;
        }
        String extension = file.substring(dot + 1);
        String stem = file.substring(0, dot);
        // Java 全限定类名：最后两段是「简单类名.java」，其余是包路径。
        if ("java".equals(extension)) {
            int packageEnd = stem.lastIndexOf('.');
            if (packageEnd > 0) {
                return dir + stem.substring(0, packageEnd).replace('.', '/')
                        + "/" + stem.substring(packageEnd + 1) + ".java";
            }
        }
        // 其他资源（如 xxx.ace.view.XXX_config.xml）：最后一段是文件名，其余是包路径。
        if (stem.indexOf('.') > 0) {
            int nameStart = stem.lastIndexOf('.');
            return dir + stem.substring(0, nameStart).replace('.', '/')
                    + "/" + stem.substring(nameStart + 1) + "." + extension;
        }
        return path;
    }

    /** 列出官方某类型的全部模板相对路径（从索引文件读，保证顺序稳定）。 */
    private static List<String> listTemplates(String type) {
        List<String> result = new ArrayList<>();
        String indexResource = "templates/" + PREFIX + type + "/.templates.index";
        InputStream in = BmfSwingOfficialSources.class.getClassLoader().getResourceAsStream(indexResource);
        if (in == null) {
            throw new IllegalStateException("官方模板索引不存在：" + indexResource);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) {
                    result.add(line);
                }
            }
        } catch (java.io.IOException error) {
            throw new IllegalStateException("读取官方模板索引失败：" + type, error);
        }
        return result;
    }
}
