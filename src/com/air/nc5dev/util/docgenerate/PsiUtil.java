package com.air.nc5dev.util.docgenerate;

import com.air.nc5dev.util.idea.LogUtil;
import com.air.nc5dev.util.template.CodeTemplates;
import com.intellij.codeInsight.generation.PsiFieldMember;
import com.intellij.ide.util.MemberChooser;
import com.intellij.ide.util.MemberChooserBuilder;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.LangDataKeys;
import com.intellij.openapi.actionSystem.PlatformDataKeys;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiAnonymousClass;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiElementFactory;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiJavaDocumentedElement;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.PsiManager;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.PsiModifierList;
import com.intellij.psi.PsiParameter;
import com.intellij.psi.impl.source.javadoc.PsiDocTokenImpl;
import com.intellij.psi.javadoc.PsiDocComment;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.psi.util.PsiUtilCore;
import com.intellij.ui.CollectionListModel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.FlowLayout;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public class PsiUtil {
    private PsiUtil() {

    }

    public static String getDescription(PsiJavaDocumentedElement element) {
        PsiDocComment docComment = element.getDocComment();

        if (null == docComment) {
            return null;
        }
        StringBuilder sb = new StringBuilder();

        PsiElement[] descriptionElements = docComment.getDescriptionElements();
        for (PsiElement descriptionElement : descriptionElements) {
            if (descriptionElement instanceof PsiDocTokenImpl) {
                sb.append(((PsiDocTokenImpl) descriptionElement).getText());
                sb.append(" ");
            }
        }

        return sb.toString();
    }

    /**
     * Gets the java element.
     *
     * @param element the Element
     * @return the Java element
     */
    @NotNull
    public static PsiElement getJavaElement(@NotNull PsiElement element) {
        PsiElement result = element;
        PsiField field = PsiTreeUtil.getParentOfType(element, PsiField.class);
        PsiMethod method = PsiTreeUtil.getParentOfType(element, PsiMethod.class);
        PsiClass clazz = PsiTreeUtil.getParentOfType(element, PsiClass.class);
        PsiParameter parameter = PsiTreeUtil.getParentOfType(element, PsiParameter.class);
        if (field != null) {
            result = field;
        } else if (parameter != null) {
            return parameter;
        } else if (method != null) {
            result = method;
        } else if (clazz != null) {
            result = clazz;
        }
        return result;
    }

    public static PsiElement getPsiElement(PsiFile file, int startPosition) {
        return PsiUtilCore.getElementAtOffset(file, startPosition);
    }

    public static boolean isAllowedElementType(@NotNull PsiElement element) {
        boolean result = false;
        if (element instanceof PsiClass ||
                element instanceof PsiField ||
                element instanceof PsiMethod) {
            result = true;
        }
        return result;
    }

    public static boolean isElementInSelection(@NotNull PsiElement element, int startPosition, int endPosition) {
        boolean result = false;
        int elementTextOffset = element.getTextRange().getStartOffset();
        if (elementTextOffset >= startPosition &&
                elementTextOffset <= endPosition) {
            result = true;
        }
        return result;
    }

    /**
     * 生成 getter / setter 的主入口。 <br>
     * 不管是 编辑器里光标所在类，还是 项目树里选中的 .java 文件，都能识别出目标类。
     */
    public static void showDialog(AnActionEvent e, EnumMethodType methodType) {
        final PsiClass psiClass = resolvePsiClass(e);
        if (null == psiClass) {
            LogUtil.infoAndHide("生成 get/set 失败：请把光标放在 Java 类的代码里，或者在项目树里选中一个 .java 文件。");
            return;
        }
        if (psiClass.isInterface() || psiClass.isAnnotationType()) {
            LogUtil.infoAndHide("生成 get/set 失败：" + className(psiClass) + " 是接口/注解，没有字段。");
            return;
        }

        final PsiFile file = psiClass.getContainingFile();
        final Project project = psiClass.getProject();
        if (file == null || !file.isValid()) {
            LogUtil.infoAndHide("生成 get/set 失败：类文件无效，请先保存文件再试。");
            return;
        }

        final PsiFieldMember[] psiMethodMembers = fields(psiClass);
        if (psiMethodMembers.length == 0) {
            LogUtil.infoAndHide("生成 get/set 失败：" + className(psiClass) + " 里没有字段。");
            return;
        }

        final boolean getter = !EnumMethodType.SET.equals(methodType);
        final boolean setter = !EnumMethodType.GET.equals(methodType);
        final String title = (getter ? (setter ? "生成 get / set 方法" : "生成 get 方法")
                : "生成 set 方法") + "（" + className(psiClass) + "）";

        // 字段选择框
        final MemberChooserBuilder<PsiFieldMember> builder = new MemberChooserBuilder<>(project);
        builder.setTitle(title);
        final MemberChooser<PsiFieldMember> dialog = builder.createBuilder(psiMethodMembers);
        dialog.selectElements(psiMethodMembers);
        if (!dialog.showAndGet()) {
            return;
        }

        final List<PsiField> selectedFields = toPsiFields(dialog.getSelectedElements());
        if (selectedFields.isEmpty()) {
            LogUtil.infoAndHide("没有勾选任何字段，已取消。");
            return;
        }

        final Template template = template(project);
        WriteCommandAction.writeCommandAction(project, file)
                .withGlobalUndo()
                .run(() -> {
                    int count = createGetSet(psiClass, selectedFields, getter, setter, template);
                    if (count > 0) {
                        LogUtil.infoAndHide("已为 " + className(psiClass) + " 生成 " + count + " 个方法。");
                    } else {
                        LogUtil.infoAndHide("没有生成任何方法：勾选的字段都已有同名方法（或都是 final 的常量）。");
                    }
                });
    }

    @Nullable
    private static Template template(Project project) {
        try {
            TemplatePersistentConfiguration configuration = TemplatePersistentConfiguration.getInstance(project);
            if (configuration != null && configuration.getTemplate() != null) {
                return configuration.getTemplate();
            }
        } catch (Throwable ignore) {
            // 服务没起来时用默认模板，保证功能可用
        }
        return new Template();
    }

    private static String className(@Nullable PsiClass psiClass) {
        if (psiClass == null) {
            return "";
        }
        String name = psiClass.getName();
        return name == null ? "anonymous" : name;
    }

    /**
     * 从 action 的数据上下文里找出要操作的 Java 类：<br>
     * 1. 编辑器里 → 光标所在的类；<br>
     * 2. 编辑器没光标信息 → 当前文件的类；<br>
     * 3. 项目树里选中 .java 文件 / 类元素 → 对应类。<br>
     * 之前只认 (EDITOR + PSI_FILE)，从项目树右键进来时两者都没有，于是点了没反应。
     */
    @Nullable
    public static PsiClass resolvePsiClass(@Nullable AnActionEvent e) {
        if (e == null) {
            return null;
        }

        // 1. 编辑器上下文
        Editor editor = e.getData(PlatformDataKeys.EDITOR);
        PsiFile psiFile = e.getData(LangDataKeys.PSI_FILE);
        if (psiFile == null) {
            psiFile = e.getData(CommonDataKeys.PSI_FILE);
        }
        if (psiFile instanceof PsiJavaFile) {
            PsiClass psiClass = editor == null ? null : classAt(psiFile, editor.getCaretModel().getOffset());
            return psiClass != null ? psiClass : defaultClass((PsiJavaFile) psiFile);
        }

        // 2. 项目树里选中的元素（类 / 文件）
        PsiElement element = e.getData(LangDataKeys.PSI_ELEMENT);
        if (element instanceof PsiClass) {
            return (PsiClass) element;
        }
        if (element instanceof PsiJavaFile) {
            PsiJavaFile javaFile = (PsiJavaFile) element;
            PsiClass psiClass = editor == null ? null : classAt(javaFile, editor.getCaretModel().getOffset());
            return psiClass != null ? psiClass : defaultClass(javaFile);
        }
        if (element instanceof PsiFile && ((PsiFile) element).getVirtualFile() != null) {
            return fromVirtualFile(e.getProject(), ((PsiFile) element).getVirtualFile());
        }

        // 3. 项目树里选中的虚拟文件
        VirtualFile virtualFile = e.getData(CommonDataKeys.VIRTUAL_FILE);
        if (virtualFile == null) {
            VirtualFile[] files = e.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY);
            if (files != null && files.length > 0) {
                virtualFile = files[0];
            }
        }
        return fromVirtualFile(e.getProject(), virtualFile);
    }

    @Nullable
    private static PsiClass fromVirtualFile(@Nullable Project project, @Nullable VirtualFile virtualFile) {
        if (project == null || virtualFile == null || !virtualFile.isValid() || virtualFile.isDirectory()) {
            return null;
        }
        if (!"java".equalsIgnoreCase(virtualFile.getExtension())) {
            return null;
        }
        PsiFile psiFile = PsiManager.getInstance(project).findFile(virtualFile);
        if (psiFile instanceof PsiJavaFile) {
            return defaultClass((PsiJavaFile) psiFile);
        }
        return null;
    }

    /**
     * 优先取和文件名同名的顶层类，没有就取第一个顶层类。
     */
    @Nullable
    public static PsiClass defaultClass(@Nullable PsiJavaFile javaFile) {
        if (javaFile == null) {
            return null;
        }
        PsiClass[] classes = javaFile.getClasses();
        if (classes.length == 0) {
            return null;
        }
        String fileName = javaFile.getName();
        if (fileName != null && fileName.endsWith(".java")) {
            String expected = fileName.substring(0, fileName.length() - ".java".length());
            for (PsiClass psiClass : classes) {
                if (expected.equals(psiClass.getName())) {
                    return psiClass;
                }
            }
        }
        return classes[0];
    }

    @Nullable
    private static PsiClass classAt(@NotNull PsiFile file, int offset) {
        if (offset < 0 || offset > file.getTextLength()) {
            return null;
        }
        PsiElement element = file.findElementAt(offset);
        if (element == null && offset > 0) {
            element = file.findElementAt(offset - 1);
        }
        PsiClass psiClass = element == null ? null : PsiTreeUtil.getParentOfType(element, PsiClass.class);
        // 匿名内部类往上找有名子的类
        while (psiClass instanceof PsiAnonymousClass && psiClass.getContainingClass() != null) {
            psiClass = psiClass.getContainingClass();
        }
        return psiClass;
    }

    public static PsiClass getPsiMethodFromContext(AnActionEvent e) {
        return resolvePsiClass(e);
    }

    public static JComponent createFieldsPanel() {
        FlowLayout layout = new FlowLayout(FlowLayout.LEFT);
        return new JPanel(layout);
    }

    public static PsiFieldMember[] fields(PsiClass psiClass) {
        List<PsiField> fields = new CollectionListModel<>(psiClass.getFields()).getItems();
        return toMembers(fields);
    }

    private static List<PsiField> toPsiFields(@Nullable List<PsiFieldMember> members) {
        List<PsiField> psiFields = new ArrayList<>();
        if (members == null) {
            return psiFields;
        }
        for (PsiFieldMember psiFieldMember : members) {
            PsiElement psiElement = psiFieldMember.getPsiElement();
            if (psiElement instanceof PsiField) {
                psiFields.add((PsiField) psiElement);
            }
        }
        return psiFields;
    }

    /**
     * 按勾选的字段生成方法，返回真正新增的方法个数。<br>
     * 已有同名方法（含父类继承来的）跳过；final 字段只生成 getter。
     */
    public static int createGetSet(PsiClass psiClass, List<PsiField> fields, boolean getter, boolean setter,
                                   Template template) {
        if (psiClass == null || fields == null || fields.isEmpty()) {
            return 0;
        }
        Set<String> methodSet = new HashSet<>();
        for (PsiMethod method : psiClass.getAllMethods()) {
            methodSet.add(methodKey(method.getName(), method.getParameterList().getParametersCount()));
        }

        PsiElementFactory elementFactory = JavaPsiFacade.getElementFactory(psiClass.getProject());
        int count = 0;
        for (PsiField field : fields) {
            if (field == null || !field.isValid()) {
                continue;
            }
            boolean isFinal = hasModifier(field, PsiModifier.FINAL);

            if (getter) {
                String getterName = getterName(field);
                if (methodSet.add(methodKey(getterName, 0))) {
                    PsiMethod method = addMethod(psiClass, elementFactory, buildGet(field, getterName, template));
                    if (method != null) {
                        count++;
                    }
                }
            }

            if (setter && !isFinal) {
                String setterName = setterName(field);
                if (methodSet.add(methodKey(setterName, 1))) {
                    PsiMethod method = addMethod(psiClass, elementFactory, buildSet(field, setterName, template));
                    if (method != null) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private static String methodKey(String name, int parameterCount) {
        return (name == null ? "" : name) + "/" + parameterCount;
    }

    private static boolean hasModifier(@NotNull PsiField field, @NotNull String modifier) {
        PsiModifierList modifierList = field.getModifierList();
        return modifierList != null && modifierList.hasModifierProperty(modifier);
    }

    @Nullable
    private static PsiMethod addMethod(PsiClass psiClass, PsiElementFactory elementFactory, @Nullable String methodText) {
        if (methodText == null || methodText.trim().isEmpty()) {
            return null;
        }
        try {
            PsiMethod toMethod = elementFactory.createMethodFromText(methodText, psiClass);
            return (PsiMethod) psiClass.add(toMethod);
        } catch (Throwable e) {
            LogUtil.error("生成方法失败: " + methodText, e);
            return null;
        }
    }

    public static PsiElement getPsiElement(AnActionEvent e) {
        PsiFile psiFile = LangDataKeys.PSI_FILE.getData(e.getDataContext());
        Editor editor = PlatformDataKeys.EDITOR.getData(e.getDataContext());
        if (psiFile != null && editor != null) {
            int offset = editor.getCaretModel().getOffset();
            return psiFile.findElementAt(offset);
        }
        return null;
    }

    public static PsiFieldMember[] toMembers(List<PsiField> fields) {
        PsiFieldMember[] dialogMembers = new PsiFieldMember[fields.size()];

        for (int i = 0; i < dialogMembers.length; i++) {
            dialogMembers[i] = new PsiFieldMember(fields.get(i));
        }
        return dialogMembers;
    }

    /**
     * 方法名后缀：`name` → `Name`，`uName` → `uName`（JavaBeans 规范：第二个字符是大写就不动）。
     */
    public static String capitalize(@Nullable String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        if (name.length() > 1 && Character.isUpperCase(name.charAt(1))) {
            return name;
        }
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    public static String getterName(@NotNull PsiField field) {
        String name = field.getName() == null ? "" : field.getName();
        boolean isBoolean = "boolean".equals(field.getType().getPresentableText());
        if (isBoolean && !name.startsWith("is")) {
            return "is" + capitalize(name);
        }
        return "get" + capitalize(name);
    }

    public static String setterName(@NotNull PsiField field) {
        String name = field.getName() == null ? "" : field.getName();
        return "set" + capitalize(name);
    }

    private static String buildGet(PsiField field, String methodName, Template template) {
        return renderAccessor("get", "getter.java", field, methodName, template);
    }

    private static String buildSet(PsiField field, String methodName, Template template) {
        return renderAccessor("set", "setter.java", field, methodName, template);
    }

    private static String renderAccessor(String kind, String source, PsiField field, String method, Template template) {
        String doc = javadoc(kind, field, template);
        boolean staticField = hasModifier(field, PsiModifier.STATIC);
        PsiClass owner = field.getContainingClass();
        String ownerName = owner == null ? null : owner.getName();
        String qualifier = "this.";
        if (staticField) {
            qualifier = ownerName == null ? "" : ownerName + ".";
        }
        return CodeTemplates.render("idea/java/" + source, Map.of(
                "javadoc", doc == null ? "" : doc, "staticField", staticField,
                "type", field.getType().getPresentableText(), "method", method,
                "field", field.getName(), "qualifier", qualifier));
    }

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_]*)\\}");

    /**
     * 按模板生成 javadoc 注释；模板为空时退化为字段自己的注释。<br>
     * 老实现会先把整个模板 toLowerCase()（模板里的中文/大小写内容会被破坏），并且用 replaceAll
     * 直接塞字段文本（字段注释里有 $ 或 \ 会抛异常），这里改成大小写无关匹配 + quoteReplacement。
     */
    @Nullable
    private static String javadoc(String kind, PsiField field, Template template) {
        String fieldComment = fieldComment(field);
        String tpl = null;
        if (template != null) {
            tpl = "get".equals(kind) ? template.getGetter() : template.getSetter();
        }
        if (tpl == null || tpl.trim().isEmpty()) {
            if (fieldComment.isEmpty()) {
                return null;
            }
            return "/**\n * " + fieldComment + "\n */\n";
        }

        DateFormat date = new SimpleDateFormat("yyyy-MM-dd");
        DateFormat dateTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        Date currentDate = new Date();
        String userName = System.getProperty("user.name", "");

        Matcher matcher = PLACEHOLDER.matcher(tpl);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1).toLowerCase();
            String value;
            switch (key) {
                case "field_comment":
                    value = fieldComment;
                    break;
                case "field_name":
                    value = field.getName() == null ? "" : field.getName();
                    break;
                case "user":
                    value = userName;
                    break;
                case "date":
                    value = date.format(currentDate);
                    break;
                case "time":
                    value = dateTime.format(currentDate);
                    break;
                default:
                    value = matcher.group(0);
                    break;
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);

        String doc = sb.toString().trim();
        if (doc.isEmpty()) {
            return null;
        }
        return doc + "\n";
    }

    /**
     * 字段注释压成一行：`/** 客户名称 *&#47;` → `客户名称`；没有注释返回空串（不返回 null）。
     */
    private static String fieldComment(@NotNull PsiField field) {
        PsiDocComment docComment = field.getDocComment();
        String text = docComment == null ? null : docComment.getText();
        if (text == null) {
            return "";
        }
        String body = text.trim();
        if (body.startsWith("/**")) {
            body = body.substring(3);
        } else if (body.startsWith("/*")) {
            body = body.substring(2);
        }
        if (body.endsWith("*/")) {
            body = body.substring(0, body.length() - 2);
        }
        body = body.replaceAll("\\r?\\n\\s*\\*?", " ");
        body = body.replaceAll("\\s+", " ").trim();
        return body;
    }
}
