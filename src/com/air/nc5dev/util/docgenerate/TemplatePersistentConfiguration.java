package com.air.nc5dev.util.docgenerate;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.project.Project;
import com.intellij.util.xmlb.XmlSerializerUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@State(name = "SpringJavaPersistentConfiguration", storages = {@Storage("spring-java-config.xml")})
// 模板配置按项目隔离：多开项目时各自的 get/set 模板互不共享。
public class TemplatePersistentConfiguration implements PersistentStateComponent<TemplatePersistentConfiguration> {
    private Template template = new Template();

    public Template getTemplate() {
        return template;
    }

    public static TemplatePersistentConfiguration getInstance(Project project) {
        return project.getService(TemplatePersistentConfiguration.class);
    }

    @Override
    public @Nullable
    TemplatePersistentConfiguration getState() {
        return this;
    }

    @Override
    public void loadState(@NotNull TemplatePersistentConfiguration state) {
        XmlSerializerUtil.copyBean(state, this);
    }

    public void setTemplate(Template template) {
        this.template = template;
    }
}