package com.air.nc5dev.editor.hints;

import cn.hutool.core.util.StrUtil;
import com.air.nc5dev.acion.ExportChangeCodeFilesAction;
import com.air.nc5dev.util.CollUtil;
import com.intellij.codeInsight.hints.*;
import com.intellij.codeInsight.hints.presentation.InlayPresentation;
import com.intellij.codeInsight.hints.presentation.MouseButton;
import com.intellij.codeInsight.hints.presentation.PresentationFactory;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.io.File;
import java.util.*;

/**
 * 标品类  编辑器 hints超链接提示：点击后用 IDEA 标准列表选择打开 NCHOME 里的同名文件。 <br>
 * MD5 一致（自动部署复制过去的）在文案里明确提示，并在选择列表里排到最后。 <br>
 */
public class ProductFileInlayHintProvider implements InlayHintsProvider<NoSettings> {
    public InlayHintsCollector getCollectorFor(@NotNull PsiFile psiFile
            , @NotNull Editor editor
            , @NotNull NoSettings settings
            , @NotNull InlayHintsSink inlayHintsSink) {
        return createCollector(psiFile, editor, settings);
    }

    public InlayHintsCollector createCollector(@NotNull PsiFile psiFile
            , @NotNull Editor editor
            , @NotNull NoSettings settings) {
        return new FactoryInlayHintsCollector(editor) {
            @Override
            public boolean collect(@NotNull PsiElement element, @NotNull Editor editor, @NotNull InlayHintsSink sink) {
                VirtualFile virtualFile = null;
                PsiElement identifier = null;
                if (element instanceof PsiClass) {
                    PsiClass pc = (PsiClass) element;
                    virtualFile = pc.getContainingFile() == null ? null : pc.getContainingFile().getVirtualFile();
                    identifier = pc.getNameIdentifier();
                }

                final Project project = editor.getProject();
                ExportChangeCodeFilesAction.FileInfoDTO v = null;
                if (virtualFile != null && project != null) {
                    ExportChangeCodeFilesAction.loadFile(project
                            , null
                            , new File(virtualFile.getPath())
                            , null
                            , null);

                    String path = StrUtil.replaceChars(virtualFile.getPath(), new char[]{'\\', '/',
                            File.separatorChar}, File.separator);
                    Map<String, ExportChangeCodeFilesAction.FileInfoDTO> m =
                            ExportChangeCodeFilesAction.infoMap.get(project.getBasePath());
                    v = m == null ? null : m.get(path);
                }

                if (v != null && identifier != null && CollUtil.isNotEmpty(v.getOrgins())) {
                    final Collection<VirtualFile> fs = v.getOrgins();
                    final Set<String> identicalPaths = new HashSet<>();
                    if (CollUtil.isNotEmpty(v.getIdenticalOrgins())) {
                        for (VirtualFile f : v.getIdenticalOrgins()) {
                            if (f != null) {
                                identicalPaths.add(f.getPath());
                            }
                        }
                    }

                    // 存在内容完全相同的副本时，文案里明确提示「MD5一致」
                    String hint = identicalPaths.isEmpty() ? " *标品类" : " *标品类(MD5一致)";
                    PresentationFactory factory = getFactory();
                    InlayPresentation presentation = factory.text(hint);
                    // 绑定点击：多个目标用 IDEA 标准列表选择，MD5 一致的排到最后
                    InlayPresentation onClick = factory.onClick(presentation, MouseButton.Left, (event, payload) -> {
                        List<NcTargetChooser.Target> normal = new ArrayList<>();
                        List<NcTargetChooser.Target> same = new ArrayList<>();
                        for (VirtualFile f : fs) {
                            if (f == null) {
                                continue;
                            }
                            boolean isSame = identicalPaths.contains(f.getPath());
                            String detail = f.getPath() + (isSame ? "（MD5 一致）" : "");
                            NcTargetChooser.Target t = new NcTargetChooser.Target(f, 1, 1, f.getName(), detail);
                            if (isSame) {
                                same.add(t);   // MD5 一致：垫底，减少自动部署复制文件的干扰
                            } else {
                                normal.add(t); // 真正的标品改动排前面
                            }
                        }
                        List<NcTargetChooser.Target> targets = new ArrayList<>(normal.size() + same.size());
                        targets.addAll(normal);
                        targets.addAll(same);
                        NcTargetChooser.openOrChoose(project, "打开 NCHOME 中的同名文件", targets);
                        return null;
                    });
                    // 插入到类名后面
                    sink.addInlineElement(
                            identifier.getTextRange().getEndOffset(),
                            true,
                            onClick
                    );
                }

                return true;
            }
        };
    }

    // --- 以下是 2021.2+ 必须实现的样板方法 ---

    @NotNull
    @Override
    public NoSettings createSettings() {
        return new NoSettings();
    }

    @NotNull
    @Override
    public String getName() {
        return "NC标品类提示";
    }

    @NotNull
    @Override
    public SettingsKey<NoSettings> getKey() {
        return new SettingsKey<>(this.getClass().getName());
    }

    @Nullable
    @Override
    public String getPreviewText() {
        return "class Example {}";
    }

    @NotNull
    @Override
    public ImmediateConfigurable createConfigurable(@NotNull NoSettings settings) {
        return changeListener -> new JPanel();
    }

    @Override
    public boolean isLanguageSupported(@NotNull com.intellij.lang.Language language) {
        // 这种写法兼容性最强，能适配所有 Java 变体
        return language.getID().equals("JAVA") ||
                language.getDisplayName().equalsIgnoreCase("Java");
    }

    @Override
    public boolean isVisibleInSettings() {
        return false;
    }
}
