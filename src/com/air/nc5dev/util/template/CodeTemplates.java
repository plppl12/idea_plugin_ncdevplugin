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
