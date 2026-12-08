package com.air.nc5dev.editor.bpf;

import com.air.nc5dev.editor.common.BpfNotice;
import com.air.nc5dev.editor.common.BpfProjectGuard;
import com.intellij.codeInsight.folding.CodeFoldingManager;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.ScrollType;
import com.intellij.openapi.editor.event.CaretEvent;
import com.intellij.openapi.editor.event.CaretListener;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.MarkupModel;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.openapi.fileEditor.FileEditor;
import com.intellij.openapi.fileEditor.FileEditorLocation;
import com.intellij.openapi.fileEditor.FileEditorState;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.FileEditorPolicy;
import com.intellij.openapi.fileEditor.FileEditorProvider;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.UserDataHolderBase;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiFileFactory;
import com.intellij.ui.JBColor;
import com.intellij.util.LocalTimeCounter;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Editable XML tab sharing the canvas draft; this editor never writes disk directly. */
public final class BpfXmlViewFileEditorProvider implements FileEditorProvider, DumbAware {
    private static final Pattern ID_ATTRIBUTE = Pattern.compile("\\bid\\s*=\\s*[\"']([^\"']+)[\"']");

    @Override
    public boolean accept(@NotNull Project project, @NotNull VirtualFile file) {
        return BpfFileEditorProvider.isBpf(file);
    }

    @NotNull
    @Override
    public FileEditor createEditor(@NotNull Project project, @NotNull VirtualFile file) {
        return new BpfXmlViewFileEditor(project, file);
    }

    @NotNull
    @Override
    public String getEditorTypeId() {
        return BpfContracts.XML_VIEW_TYPE_ID;
    }

    @NotNull
    @Override
    public FileEditorPolicy getPolicy() {
        return FileEditorPolicy.PLACE_BEFORE_DEFAULT_EDITOR;
    }

    /** XML FileEditor with guarded PSI commit, folding and draft synchronization. */
    public static final class BpfXmlViewFileEditor extends UserDataHolderBase implements FileEditor {
        private final Project project;
        private final VirtualFile file;
        private final JPanel component;
        private final JLabel statusLabel;
        private final BpfContracts.XmlSource source;
        private final Document document;
        private final Editor editor;
        private final AtomicBoolean programmatic = new AtomicBoolean(false);
        private final List<RangeHighlighter> highlights = new ArrayList<>();
        private final List<PropertyChangeListener> sessionListeners = new ArrayList<>();
        private Timer applyTimer;
        private DocumentListener documentListener;
        private CaretListener caretListener;
        private HierarchyListener hierarchyListener;
        private String renderedXml = "";
        private boolean initialFoldingsBuilt;
        private volatile boolean disposed;

        /** Builds a lightweight event-enabled XML PSI document and an IDEA editor. */
        BpfXmlViewFileEditor(Project project, VirtualFile file) {
            this.project = project;
            this.file = file;
            this.component = new JPanel(new BorderLayout());
            this.statusLabel = new JLabel("可直接编辑 XML；Ctrl+S 保存画板草稿");
            this.source = BpfFileEditorProvider.source(project, file);
            String initial = source == null ? readDiskText() : source.currentXml();
            if (initial == null) {
                initial = "";
            }
            renderedXml = initial;
            final String initialText = initial;
            PsiFile[] psiHolder = new PsiFile[1];
            if (!BpfProjectGuard.isClosingOrDisposed(project)) {
                ReadAction.run(() -> {
                    psiHolder[0] = PsiFileFactory.getInstance(project).createFileFromText(
                            file.getName(), BpfFileType.INSTANCE, initialText,
                            LocalTimeCounter.currentTime(), true);
                });
            }
            PsiFile psi = psiHolder[0];
            Document created = psi == null ? null : PsiDocumentManager.getInstance(project).getDocument(psi);
            this.document = created == null ? EditorFactory.getInstance().createDocument(initialText) : created;
            VirtualFile psiFile = psi == null ? null : psi.getVirtualFile();
            this.editor = psiFile == null
                    ? EditorFactory.getInstance().createEditor(document, project, BpfFileType.INSTANCE, false)
                    : EditorFactory.getInstance().createEditor(document, project, psiFile, false);
            editor.getSettings().setFoldingOutlineShown(true);
            editor.getSettings().setIndentGuidesShown(true);
            JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, JBUI.scale(6), JBUI.scale(4)));
            toolbar.add(new JLabel("BPF XML 视图"));
            addButton(toolbar, "应用到画板", event -> applyToCanvas());
            addButton(toolbar, "从画板重新载入", event -> {
                if (source instanceof BpfSession) ((BpfSession) source).discardPending();
                else reloadFromCanvas();
            });
            addButton(toolbar, "复制全部", event -> com.intellij.openapi.ide.CopyPasteManager.getInstance()
                    .setContents(new StringSelection(document.getText())));
            component.add(toolbar, BorderLayout.NORTH);
            component.add(editor.getComponent(), BorderLayout.CENTER);
            component.add(statusLabel, BorderLayout.SOUTH);
            applyTimer = new Timer(150, event -> scheduleCommitAndFold());
            applyTimer.setRepeats(false);
            installListeners();
            if (source != null) {
                addSourceListener(this::refresh, true, false);
                addReloadListener(this::reloadFromCanvas);
                addSourceListener(this::revealSelectedNode, true, true);
            }
            hierarchyListener = event -> {
                if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && component.isShowing()) {
                    buildInitialFoldings();
                }
            };
            component.addHierarchyListener(hierarchyListener);
            ApplicationManager.getApplication().invokeLater(() -> {
                if (isUsable() && component.isShowing()) {
                    buildInitialFoldings();
                }
            });
        }

        private void addButton(JPanel panel, String text, java.awt.event.ActionListener listener) {
            JButton button = new JButton(text);
            button.setFocusable(false);
            button.addActionListener(listener);
            panel.add(button);
        }

        private void addSourceListener(Runnable action, boolean xml, boolean selection) {
            PropertyChangeListener listener = event -> {
                if (isUsable()) {
                    action.run();
                }
            };
            sessionListeners.add(listener);
            if (selection) {
                source.addSelectionListener(listener);
            } else if (xml) {
                source.addXmlListener(listener);
            } else {
                source.addReloadListener(listener);
            }
        }

        private void addReloadListener(Runnable action) {
            addSourceListener(action, false, false);
        }

        private void installListeners() {
            documentListener = new DocumentListener() {
                @Override
                public void documentChanged(@NotNull DocumentEvent event) {
                    if (disposed || BpfProjectGuard.isClosingOrDisposed(project)) {
                        return;
                    }
                    if (!programmatic.get() && source != null) {
                        source.recordViewEdit(renderedXml, document.getText());
                        statusLabel.setText("XML 已修改，点击“应用到画板”或按 Ctrl+S");
                        applyTimer.restart();
                    }
                    updateChangeHighlights();
                }
            };
            document.addDocumentListener(documentListener);
            caretListener = new CaretListener() {
                @Override public void caretPositionChanged(@NotNull CaretEvent event) {
                    if (disposed || programmatic.get() || BpfProjectGuard.isClosingOrDisposed(project)) return;
                    if (source != null) source.setSelectedKey(selectedKeyAtCaret());
                }
            };
            editor.getCaretModel().addCaretListener(caretListener);
        }

        /** Returns whether editor callbacks may safely use PSI. */
        public boolean isUsable() {
            return !disposed && !editor.isDisposed() && !BpfProjectGuard.isClosingOrDisposed(project);
        }

        private void buildInitialFoldings() {
            if (!isUsable() || initialFoldingsBuilt) {
                return;
            }
            try {
                CodeFoldingManager.getInstance(project).buildInitialFoldings(editor);
                initialFoldingsBuilt = true;
            } catch (Throwable ignored) {
                // Folding is optional; syntax highlighting and editing remain available.
            }
        }

        private void scheduleCommitAndFold() {
            if (!isUsable()) {
                return;
            }
            ApplicationManager.getApplication().invokeLater(() -> {
                if (!isUsable()) {
                    return;
                }
                try {
                    commitSafely();
                    if (isUsable()) {
                        CodeFoldingManager.getInstance(project).updateFoldRegions(editor);
                    }
                } catch (Throwable ignored) {
                    // Invalid in-progress XML is allowed until the user applies it.
                }
            });
        }

        private void commitSafely() {
            if (!isUsable() || project.isDisposed()) {
                return;
            }
            try {
                WriteCommandAction.runWriteCommandAction(project,
                        () -> PsiDocumentManager.getInstance(project).commitDocument(document));
            } catch (Throwable ignored) {
                return;
            }
            if (!isUsable() || project.isDisposed()) {
                return;
            }
        }

        /** Refreshes from the canvas only when the user has no pending XML draft. */
        public void refresh() {
            if (!isUsable() || source == null || source.hasPendingXml()) {
                return;
            }
            String text = source.currentXml();
            if (text != null) {
                renderedXml = text;
                setTextProgrammatically(text);
                statusLabel.setText("已与画板同步");
            }
            updateChangeHighlights();
        }

        /** Reloads from the canvas even when a pending draft exists. */
        public void reloadFromCanvas() {
            if (!isUsable()) {
                return;
            }
            if (applyTimer != null) {
                applyTimer.stop();
            }
            if (source != null) {
                String text = source.currentXml();
                if (text == null) {
                    text = "";
                }
                renderedXml = text;
                setTextProgrammatically(text);
                updateChangeHighlights();
            }
        }

        /** Applies the current XML text to the shared canvas draft. */
        public void applyToCanvas() {
            if (!isUsable() || source == null) {
                return;
            }
            if (applyTimer != null) {
                applyTimer.stop();
            }
            String error = source.applyPendingXml();
            if (error == null) {
                statusLabel.setText("已应用到画板");
                reloadFromCanvas();
            } else {
                statusLabel.setText("应用失败：" + error);
                BpfNotice.error(project, "XML 应用失败：" + error);
            }
        }

        private void setTextProgrammatically(String text) {
            if (!isUsable() || text.equals(document.getText())) {
                return;
            }
            boolean previous = programmatic.getAndSet(true);
            try {
                WriteCommandAction.runWriteCommandAction(project, () -> document.setText(text));
                if (isUsable()) {
                    commitSafely();
                }
            } finally {
                programmatic.set(previous);
            }
            if (isUsable()) {
                editor.getCaretModel().moveToOffset(0);
            }
        }

        /** Finds the current id/path selection and reveals its source line. */
        public void revealSelectedNode() {
            if (!isUsable() || source == null) {
                return;
            }
            String key = source.selectedKey();
            if (key == null || key.isEmpty()) {
                return;
            }
            String text = document.getText();
            int offset = -1;
            if (key.startsWith("id:")) {
                offset = findId(text, key.substring(3));
            } else if (key.startsWith("path:")) {
                String path = key.substring(5);
                int hash = path.lastIndexOf('#');
                if (hash > 0) {
                    String operationAndName = path.substring(0, hash);
                    int slash = operationAndName.indexOf('/');
                    if (slash > 0) {
                        offset = findId(text, operationAndName.substring(0, slash));
                        if (offset >= 0) {
                            String name = operationAndName.substring(slash + 1);
                            int parameter = text.indexOf("name=\"" + name + "\"", offset);
                            if (parameter >= 0) {
                                offset = parameter;
                            }
                        }
                    }
                }
            }
            if (offset >= 0) {
                boolean previous = programmatic.getAndSet(true);
                try {
                    editor.getCaretModel().moveToOffset(offset);
                    editor.getScrollingModel().scrollToCaret(ScrollType.CENTER);
                } finally {
                    programmatic.set(previous);
                }
            }
        }

        private int findId(String text, String id) {
            Matcher matcher = ID_ATTRIBUTE.matcher(text);
            while (matcher.find()) {
                if (matcher.group(1).equals(id)) {
                    return matcher.start();
                }
            }
            return -1;
        }

        private String selectedKeyAtCaret() {
            int caret = editor.getCaretModel().getOffset();
            String text = document.getText();
            Matcher matcher = ID_ATTRIBUTE.matcher(text);
            String candidate = null;
            int attributeStart = -1;
            while (matcher.find() && matcher.start() <= caret) {
                candidate = matcher.group(1);
                attributeStart = matcher.start();
            }
            if (candidate != null && caret <= text.indexOf('>', attributeStart)) {
                return "id:" + candidate;
            }
            return null;
        }

        /** Highlights changed lines against the last canvas baseline. */
        public void updateChangeHighlights() {
            if (!isUsable()) {
                return;
            }
            MarkupModel model = editor.getMarkupModel();
            for (RangeHighlighter highlighter : highlights) {
                model.removeHighlighter(highlighter);
            }
            highlights.clear();
            if (source == null) {
                return;
            }
            String baseline = source.baselineXml();
            if (baseline == null) {
                return;
            }
            java.util.Map<String, Integer> oldLines = lineCounts(baseline);
            String current = document.getText();
            int line = 0;
            for (String textLine : current.split("\r?\n", -1)) {
                Integer remaining = oldLines.get(textLine);
                boolean unchanged = remaining != null && remaining > 0;
                if (unchanged) {
                    oldLines.put(textLine, remaining - 1);
                }
                if (!unchanged && !textLine.trim().isEmpty()) {
                    int start = lineOffset(current, line);
                    highlights.add(model.addRangeHighlighter(start, start + textLine.length(),
                            HighlighterLayer.ADDITIONAL_SYNTAX,
                            new TextAttributes(null, new JBColor(new Color(255, 246, 214),
                                    new Color(92, 78, 40)), null, null, Font.PLAIN), HighlighterTargetArea.EXACT_RANGE));
                }
                line++;
            }
        }

        private java.util.Map<String, Integer> lineCounts(String text) {
            java.util.Map<String, Integer> result = new java.util.HashMap<>();
            if (text != null) {
                for (String line : text.split("\r?\n", -1)) {
                    result.merge(line, 1, Integer::sum);
                }
            }
            return result;
        }

        private int lineOffset(String text, int line) {
            int offset = 0;
            for (int index = 0; index < line; index++) {
                int next = text.indexOf('\n', offset);
                offset = next < 0 ? text.length() : next + 1;
            }
            return Math.min(offset, text.length());
        }

        private String readDiskText() {
            try {
                byte[] bytes = file.contentsToByteArray();
                String text = new String(bytes, file.getCharset());
                return text.startsWith("\uFEFF") ? text.substring(1) : text;
            } catch (Throwable ignored) {
                return "";
            }
        }

        public VirtualFile getFile() {
            return file;
        }

        @NotNull
        @Override
        public JComponent getComponent() {
            return component;
        }

        @Nullable
        @Override
        public JComponent getPreferredFocusedComponent() {
            return editor.getContentComponent();
        }

        @Override public String getName() { return "BPF XML"; }
        @Override public boolean isValid() { return isUsable() && file.isValid(); }
        @Override public FileEditorLocation getCurrentLocation() { return null; }
        @Override public void setState(@NotNull FileEditorState state) {}
        @Override public void addPropertyChangeListener(@NotNull PropertyChangeListener listener) {}
        @Override public void removePropertyChangeListener(@NotNull PropertyChangeListener listener) {}

        @Override
        public void selectNotify() {
        }

        @Override
        public void deselectNotify() {
            if (isUsable()) {
                applyToCanvas();
            }
        }

        /** This view is intentionally never a dirty FileEditor; the canvas owns dirty state. */
        @Override
        public boolean isModified() {
            return false;
        }

        @Override
        public void dispose() {
            if (disposed) {
                return;
            }
            disposed = true;
            if (applyTimer != null) {
                applyTimer.stop();
            }
            if (documentListener != null) {
                document.removeDocumentListener(documentListener);
            }
            if (caretListener != null) {
                editor.getCaretModel().removeCaretListener(caretListener);
            }
            if (hierarchyListener != null) {
                component.removeHierarchyListener(hierarchyListener);
            }
            if (source != null) {
                for (PropertyChangeListener listener : sessionListeners) {
                    source.removeXmlListener(listener);
                    source.removeReloadListener(listener);
                    source.removeSelectionListener(listener);
                }
            }
            sessionListeners.clear();
            highlights.clear();
            if (!editor.isDisposed()) {
                try {
                    CodeFoldingManager.getInstance(project).releaseFoldings(editor);
                } catch (Throwable ignored) {
                    // The editor may already be partially torn down.
                }
                EditorFactory.getInstance().releaseEditor(editor);
            }
            component.removeAll();
        }
    }
}
