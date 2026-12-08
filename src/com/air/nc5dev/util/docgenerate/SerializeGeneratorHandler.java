package com.air.nc5dev.util.docgenerate;

import com.air.nc5dev.util.idea.LogUtil;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.JavaTokenType;
import com.intellij.psi.PsiAnonymousClass;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiElementFactory;
import com.intellij.psi.PsiExpression;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiLiteral;
import com.intellij.psi.PsiManager;
import com.intellij.psi.PsiPrefixExpression;
import com.intellij.psi.PsiTypeParameter;
import com.intellij.psi.codeStyle.CodeStyleManager;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.util.IncorrectOperationException;
import com.siyeh.ig.fixes.SerialVersionUIDBuilder;
import com.siyeh.ig.psiutils.SerializationUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.air.nc5dev.util.template.CodeTemplates;

import java.util.Map;

/**
 * 生成 serialVersionUID。
 * <p>
 * 老实现只挂在一个 BaseGenerateAction 上，必须「编辑器里有光标 + 有 PSI_FILE」才可用，
 * 从项目树右键进来（项目树菜单组 nc5devtool）时 action 直接被隐藏/点了没反应。
 * 现在入口改成 {@link #generate(AnActionEvent)}，类由 PsiUtil#resolvePsiClass 统一识别，
 * 并且每一步都有明确的提示（不是可序列化类、已经有了、计算失败……）。
 *
 * @author Beeant
 * @version 2020/6/6
 */
public class SerializeGeneratorHandler implements com.intellij.codeInsight.CodeInsightActionHandler {

    private static final boolean m_ignoreSerializableDueToInheritance = false;

    @Nullable
    public static PsiClass getPsiClass(@Nullable VirtualFile virtualFile,
                                       @NotNull PsiManager manager,
                                       @NotNull Editor editor) {
        final PsiFile psiFile = (virtualFile == null) ? null : manager.findFile(virtualFile);

        if (psiFile == null) {
            return null;
        }
        final PsiElement elementAtCaret = psiFile.findElementAt(editor.getCaretModel().getOffset());

        return findPsiClass(elementAtCaret);
    }

    public static PsiClass findPsiClass(@Nullable PsiElement element) {
        while (true) {
            final PsiClass psiClass = (element instanceof PsiClass) ? (PsiClass) element
                    : PsiTreeUtil.getParentOfType(element, PsiClass.class);

            if (psiClass == null || !(psiClass.getContainingClass() instanceof PsiAnonymousClass)) {
                return psiClass;
            }
            element = psiClass.getParent();
        }
    }

    /**
     * 菜单/按钮入口：不依赖 editor，编辑器内光标所在类、项目树选中的 .java 文件都能用。
     */
    public static void generate(@Nullable AnActionEvent e) {
        final PsiClass psiClass = PsiUtil.resolvePsiClass(e);
        if (psiClass == null) {
            LogUtil.infoAndHide("生成 serialVersionUID 失败：请把光标放在 Java 类的代码里，"
                    + "或者在项目树里选中一个 .java 文件。");
            return;
        }

        final String className = psiClass.getName() == null ? "匿名类" : psiClass.getName();
        final PsiFile psiFile = psiClass.getContainingFile();
        if (psiFile == null || !psiFile.isValid()) {
            LogUtil.infoAndHide("生成 serialVersionUID 失败：" + className + " 所在文件无效，请先保存文件。");
            return;
        }

        if (psiClass.isInterface() || psiClass.isAnnotationType() || psiClass.isEnum()) {
            LogUtil.infoAndHide("生成 serialVersionUID 失败：" + className + " 是接口/注解/枚举，不需要。");
            return;
        }

        final PsiField oldField = getUIDField(psiClass);
        if (oldField != null) {
            LogUtil.infoAndHide(className + " 已经有 serialVersionUID 了（" + oldField.getText() + "），未做修改。");
            return;
        }

        boolean serializable;
        try {
            serializable = needsUIDField(psiClass);
        } catch (Throwable t) {
            LogUtil.error("判断 " + className + " 是否实现 Serializable 失败", t);
            return;
        }
        if (!serializable) {
            LogUtil.infoAndHide("生成 serialVersionUID 失败：" + className
                    + " 没有实现 java.io.Serializable，不需要 serialVersionUID。");
            return;
        }

        final long serialVersionUIDValue;
        try {
            serialVersionUIDValue = SerialVersionUIDBuilder.computeDefaultSUID(psiClass);
        } catch (Throwable t) {
            LogUtil.error("计算 " + className + " 的 serialVersionUID 失败", t);
            return;
        }

        final Project project = psiClass.getProject();
        final VirtualFile virtualFile = psiFile.getVirtualFile();
        final String extension = virtualFile == null ? "java" : virtualFile.getExtension();

        try {
            WriteCommandAction.writeCommandAction(project, psiFile)
                    .withGlobalUndo()
                    .run(() -> insertSerialVersionUID(project, extension, psiClass, serialVersionUIDValue));
        } catch (Throwable t) {
            LogUtil.error("写入 serialVersionUID 失败", t);
            return;
        }

        LogUtil.infoAndHide("已为 " + className + " 生成 serialVersionUID = " + serialVersionUIDValue + "L");
    }

    public static boolean needsUIDField(@Nullable PsiClass aClass) {
        if (aClass == null) {
            return false;
        }
        if (aClass.isInterface() || aClass.isAnnotationType() || aClass.isEnum()) {
            return false;
        }
        if (aClass instanceof PsiTypeParameter || aClass instanceof PsiAnonymousClass) {
            return false;
        }

        if (m_ignoreSerializableDueToInheritance) {
            if (!SerializationUtils.isDirectlySerializable(aClass)) {
                return false;
            }
        }
        return SerializationUtils.isSerializable(aClass);
    }

    @Nullable
    public static PsiField getUIDField(@Nullable PsiClass psiClass) {
        if (psiClass != null) {
            for (final PsiField field : psiClass.getFields()) {
                if (isUIDField(field)) {
                    return field;
                }
            }
        }
        return null;
    }

    public static boolean isUIDField(@Nullable PsiField field) {
        return (field != null && "serialVersionUID".equals(field.getName()));
    }

    public static boolean hasUIDField(@Nullable PsiClass psiClass, long serialVersionUIDValue) {
        final PsiField field = getUIDField(psiClass);

        if (field != null) {
            PsiExpression initializer = field.getInitializer();
            int sign = 1;

            if (initializer instanceof PsiPrefixExpression) {
                final PsiPrefixExpression prefixExpression = (PsiPrefixExpression) initializer;

                if (prefixExpression.getOperationSign().getTokenType() == JavaTokenType.MINUS) {
                    sign = -1;
                }
                initializer = prefixExpression.getOperand();
            }

            final Object literalValue = (initializer instanceof PsiLiteral) ? ((PsiLiteral) initializer).getValue() :
                    null;

            return (literalValue instanceof Long && (((Long) literalValue) * sign) == serialVersionUIDValue);
        }
        return false;
    }

    @Nullable
    public static String getFullDeclaration(String sourceFileExtension, long serial) {
        for (Language language : Language.values()) {
            if (language.fileExtension.equals(sourceFileExtension)) {
                return CodeTemplates.render("idea/java/serial-uid." + language.fileExtension, Map.of("serial", serial)).stripTrailing();
            }
        }
        return null;
    }

    private static void insertSerialVersionUID(Project project, String extension, PsiClass psiClass, long serial) {
        final PsiElementFactory psiElementFactory = JavaPsiFacade.getInstance(project).getElementFactory();
        final CodeStyleManager codeStyleManager = CodeStyleManager.getInstance(project);

        try {
            String fullDeclaration = getFullDeclaration(extension, serial);
            if (fullDeclaration == null) {
                fullDeclaration = getFullDeclaration("java", serial);
            }
            if (fullDeclaration == null) {
                return;
            }

            final PsiField psiField = psiElementFactory.createFieldFromText(fullDeclaration, psiClass);
            if (psiField == null) {
                return;
            }

            final PsiField oldPsiField = getUIDField(psiClass);
            PsiElement added;
            if (oldPsiField != null) {
                added = oldPsiField.replace(psiField);
            } else {
                // 放在类的最前面（和 IDEA 自己的生成行为一致），而不是追加到末尾
                PsiElement anchor = firstMember(psiClass);
                added = anchor == null ? psiClass.add(psiField) : psiClass.addBefore(psiField, anchor);
            }
            if (added != null) {
                codeStyleManager.reformat(added);
            }
        } catch (IncorrectOperationException e) {
            LogUtil.error("插入 serialVersionUID 失败", e);
        }
    }

    /**
     * 类里第一个成员（字段 → 方法 → 内部类），用作插入位置锚点；空类返回 null。
     */
    @Nullable
    private static PsiElement firstMember(@NotNull PsiClass psiClass) {
        PsiField[] fields = psiClass.getFields();
        if (fields.length > 0) {
            return fields[0];
        }
        com.intellij.psi.PsiMethod[] methods = psiClass.getMethods();
        if (methods.length > 0) {
            return methods[0];
        }
        PsiClass[] innerClasses = psiClass.getInnerClasses();
        if (innerClasses.length > 0) {
            return innerClasses[0];
        }
        return null;
    }

    @Override
    public void invoke(@NotNull Project project, @NotNull Editor editor, @NotNull PsiFile psiFile) {
        final PsiManager manager = PsiManager.getInstance(project);
        final PsiClass psiClass = getPsiClass(psiFile.getVirtualFile(), manager, editor);
        if (psiClass == null) {
            LogUtil.infoAndHide("生成 serialVersionUID 失败：当前文件不是 Java 类。");
            return;
        }

        final long serialVersionUIDValue = SerialVersionUIDBuilder.computeDefaultSUID(psiClass);
        if (needsUIDField(psiClass) && !hasUIDField(psiClass, serialVersionUIDValue)) {
            final VirtualFile virtualFile = psiFile.getVirtualFile();
            insertSerialVersionUID(project, virtualFile == null ? "java" : virtualFile.getExtension(),
                    psiClass, serialVersionUIDValue);
        }
    }

    @Override
    public boolean startInWriteAction() {
        return true;
    }

    @SuppressWarnings("UnusedDeclaration")
    public enum Language {
        JAVA("java"),
        GROOVY("groovy"),
        SCALA("scala");

        private final String fileExtension;

        Language(@NotNull String fileExtension) {
            this.fileExtension = fileExtension;
        }

        @Nullable
        public static Language getFromExtension(String fileExtension) {
            for (Language language : Language.values()) {
                if (language.fileExtension.equals(fileExtension)) {
                    return language;
                }
            }
            return null;
        }

        public String getFileExtension() {
            return this.fileExtension;
        }
    }
}
