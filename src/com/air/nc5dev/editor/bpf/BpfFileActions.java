package com.air.nc5dev.editor.bpf;

import com.air.nc5dev.editor.bpf.util.BpfAttrs;
import com.air.nc5dev.editor.bpf.util.BpfIds;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.InputValidatorEx;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.Locale;

/** Project tree and canvas commands for opening or duplicating a business component. */
public final class BpfFileActions {
    private BpfFileActions() {
    }

    public static final class OpenDesigner extends DumbAwareAction {
        @Override
        public void update(@NotNull AnActionEvent event) {
            event.getPresentation().setEnabledAndVisible(event.getProject() != null
                    && BpfFileEditorProvider.isBpf(event.getData(CommonDataKeys.VIRTUAL_FILE)));
        }

        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            Project project = event.getProject();
            VirtualFile file = event.getData(CommonDataKeys.VIRTUAL_FILE);
            if (project != null && BpfFileEditorProvider.isBpf(file)) {
                openDesigner(project, file);
            }
        }
    }

    public static final class Duplicate extends DumbAwareAction {
        @Override
        public void update(@NotNull AnActionEvent event) {
            VirtualFile file = event.getData(CommonDataKeys.VIRTUAL_FILE);
            boolean visible = event.getProject() != null && BpfFileEditorProvider.isBpf(file);
            event.getPresentation().setVisible(visible);
            event.getPresentation().setEnabled(visible && writableParent(file));
        }

        @Override
        public void actionPerformed(@NotNull AnActionEvent event) {
            Project project = event.getProject();
            VirtualFile file = event.getData(CommonDataKeys.VIRTUAL_FILE);
            if (project != null && BpfFileEditorProvider.isBpf(file)) {
                duplicate(project, file);
            }
        }
    }

    private static boolean writableParent(VirtualFile file) {
        VirtualFile parent = file.getParent();
        return parent != null && parent.isValid() && parent.isWritable() && file.isInLocalFileSystem();
    }

    private static void openDesigner(Project project, VirtualFile file) {
        FileEditorManager editors = FileEditorManager.getInstance(project);
        editors.openFile(file, true);
        editors.setSelectedEditor(file, BpfContracts.EDITOR_TYPE_ID);
    }

    static void duplicate(Project project, VirtualFile file) {
        String title = "复制 BPF 文件";
        if (!file.isValid() || !writableParent(file)) {
            Messages.showErrorDialog(project, "BPF 文件所在目录不可写", title);
            return;
        }
        VirtualFile parent = file.getParent();
        String code = Messages.showInputDialog(project, "输入新文件名。新组件编码将使用文件名（不含 .bpf）。",
                title, Messages.getQuestionIcon(), file.getNameWithoutExtension() + "_copy", new InputValidatorEx() {
                    @Override
                    public String getErrorText(String input) {
                        String newCode = codeOf(input);
                        if (newCode.isEmpty() || !newCode.equals(FileUtil.sanitizeFileName(newCode))) {
                            return "请输入有效的文件名";
                        }
                        if (parent.findChild(newCode + ".bpf") != null) {
                            return "当前目录已存在同名 BPF 文件";
                        }
                        return null;
                    }

                    @Override
                    public boolean checkInput(String input) {
                        return getErrorText(input) == null;
                    }

                    @Override
                    public boolean canClose(String input) {
                        return checkInput(input);
                    }
                });
        if (code == null) {
            return;
        }
        try {
            openDesigner(project, createCopy(project, file, codeOf(code)));
        } catch (com.intellij.openapi.progress.ProcessCanceledException canceled) {
            throw canceled;
        } catch (IOException | RuntimeException error) {
            Messages.showErrorDialog(project, error.getMessage() == null ? error.toString() : error.getMessage(), title);
        }
    }

    static VirtualFile createCopy(Project project, VirtualFile file, String newCode) throws IOException {
        var image = new BpfXmlSupport.Image(file.contentsToByteArray(), file.getCharset());
        String draft = BpfSession.get(project, file).xmlForCopy();
        byte[] bytes = image.encode(image.fit(copyXml(draft == null ? image.text : draft, newCode)));
        return WriteCommandAction.writeCommandAction(project).withName("复制 BPF 文件").compute(() -> {
            VirtualFile created = file.getParent().createChildData(BpfFileActions.class, newCode + ".bpf");
            try {
                created.setCharset(image.charset());
                created.setBinaryContent(bytes);
                return created;
            } catch (IOException | RuntimeException error) {
                try {
                    created.delete(BpfFileActions.class);
                } catch (IOException | RuntimeException cleanup) {
                    error.addSuppressed(cleanup);
                }
                throw error;
            }
        });
    }

    static String copyXml(String text, String newCode) {
        var model = BpfXmlSupport.parse(text);
        var root = model.getRootElement();
        BpfIds.renewForCopy(root);
        BpfAttrs.set(root, "name", newCode);
        BpfAttrs.set(root, "version", "0");
        return BpfXmlSupport.render(model);
    }

    private static String codeOf(String input) {
        String name = input.trim();
        if (name.toLowerCase(Locale.ROOT).endsWith(".bpf")) {
            return name.substring(0, name.length() - 4).trim();
        }
        return name;
    }
}
