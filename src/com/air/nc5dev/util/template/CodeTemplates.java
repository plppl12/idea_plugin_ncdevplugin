package com.air.nc5dev.util.template;

import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.unbescape.xml.XmlEscape;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/** Renders plugin-owned UTF-8 templates for generated source, configuration and SQL. */
public final class CodeTemplates {
    private static final TemplateEngine ENGINE = createEngine();

    private CodeTemplates() {
    }

    public static String render(String name) {
        return render(name, Map.of());
    }

    public static String render(String name, Map<String, Object> model) {
        return ENGINE.process(name, new Context(Locale.ROOT, model)).replace("\r\n", "\n");
    }

    /** 内联文本渲染引擎（用于文件名这类含 ${} 的动态字符串）。 */
    private static final TemplateEngine INLINE_ENGINE = createInlineEngine();

    /**
     * 把一段文本当作 Thymeleaf 模板渲染，用于渲染文件名这类含 ${} 的动态字符串。
     */
    public static String renderInline(String text, Map<String, Object> model) {
        // 文件名里的 ${a.b.c} 直接按 OGNL 属性链取值替换。
        String result = text;
        java.util.regex.Matcher matcher =
                java.util.regex.Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_.]*)\\}").matcher(text);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String expr = matcher.group(1);
            Object value = resolvePath(model, expr.split("\\."));
            matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(
                    value == null ? "" : value.toString()));
        }
        matcher.appendTail(out);
        return out.toString().replace("\r\n", "\n");
    }

    private static Object resolvePath(Map<String, Object> model, String[] path) {
        Object current = model;
        for (String part : path) {
            if (!(current instanceof Map)) return "";
            current = ((Map<?, ?>) current).get(part);
            if (current == null) return "";
        }
        return current;
    }

    private static TemplateEngine createInlineEngine() {
        var resolver = new org.thymeleaf.templateresolver.StringTemplateResolver();
        resolver.setTemplateMode(TemplateMode.TEXT);
        resolver.setCacheable(true);
        var engine = new TemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    public static String xml(String value) {
        return XmlEscape.escapeXml10(value);
    }

    private static TemplateEngine createEngine() {
        var resolver = new ClassLoaderTemplateResolver(CodeTemplates.class.getClassLoader());
        resolver.setPrefix("templates/");
        resolver.setSuffix(".tpl");
        resolver.setForceSuffix(true);
        resolver.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resolver.setTemplateMode(TemplateMode.TEXT);
        resolver.setForceTemplateMode(true);
        resolver.setCacheable(true);
        var engine = new TemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }
}
