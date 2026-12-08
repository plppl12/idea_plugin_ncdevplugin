package com.air.nc5dev.editor.bmf.publish.lcdp;

import com.air.nc5dev.util.template.CodeTemplates;

import java.util.Map;

final class BmfLcdpTemplates {
    private BmfLcdpTemplates() {
    }

    static String render(String name) {
        return CodeTemplates.render("bmf/lcdp/" + name);
    }

    static String render(String name, Map<String, Object> model) {
        return CodeTemplates.render("bmf/lcdp/" + name, model);
    }
}
