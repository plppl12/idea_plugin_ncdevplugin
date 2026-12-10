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
            files.put(outputPath, content);
        }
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
