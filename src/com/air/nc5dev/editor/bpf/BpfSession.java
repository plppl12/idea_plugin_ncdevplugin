package com.air.nc5dev.editor.bpf;

import com.air.nc5dev.editor.common.BpfNotice;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.vfs.VirtualFile;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

final class BpfSession implements BpfContracts.XmlSource {
    private static final Key<Map<VirtualFile, BpfSession>> SESSIONS = Key.create("nc.bpf.editor.session");
    private final PropertyChangeSupport events = new PropertyChangeSupport(this);
    private BpfWorkspace workspace;
    private String baseline;
    private String pending;
    private String pendingBase;
    private String selected;
    private byte[] snapshot;

    static BpfSession get(Project project, VirtualFile file) {
        Map<VirtualFile, BpfSession> sessions = project.getUserData(SESSIONS);
        if (sessions == null) {
            sessions = new HashMap<>();
            project.putUserData(SESSIONS, sessions);
        }
        return sessions.computeIfAbsent(file, BpfSession::new);
    }

    static void forget(Project project, VirtualFile file) {
        Map<VirtualFile, BpfSession> sessions = project.getUserData(SESSIONS);
        if (sessions != null) sessions.remove(file);
    }

    private BpfSession(VirtualFile file) {
        baseline = "";
        snapshot = new byte[0];
        try {
            snapshot = file.contentsToByteArray();
            baseline = normalize(new BpfXmlSupport.Image(snapshot, file.getCharset()).text);
        } catch (IOException | RuntimeException ignored) {
            // 文件加载器负责显示读取错误。 The file loader reports read errors.
        }
    }

    void attach(BpfWorkspace value, BpfLoadResult result) {
        workspace = value;
        baseline = normalize(result.text());
        snapshot = result.raw();
        changed();
    }

    void detach(BpfWorkspace value) {
        if (workspace == value) workspace = null;
    }

    static String normalize(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    void changed() { events.firePropertyChange("xml", null, null); }
    public String currentXml() { return workspace == null ? baseline : normalize(workspace.currentXml()); }
    public String baselineXml() { return baseline; }
    public String selectedKey() { return selected; }
    public void setSelectedKey(String key) {
        String previous = selected;
        selected = key;
        events.firePropertyChange("selection", previous, key);
    }
    public boolean hasPendingXml() { return pending != null; }

    String xmlForCopy() {
        if (workspace != null && !workspace.commitCell()) {
            throw new IllegalArgumentException("请先完成当前属性编辑");
        }
        if (pending != null) {
            if (!Objects.equals(pendingBase, currentXml())) {
                throw new IllegalArgumentException("画板和 XML 草稿均有改动，请合并后再复制");
            }
            return pending;
        }
        return workspace == null ? null : workspace.currentXml();
    }

    public void recordViewEdit(String renderedBase, String draft) {
        pendingBase = normalize(renderedBase);
        pending = pendingBase.equals(draft) ? null : draft;
    }

    void discardPending() {
        pending = null;
        events.firePropertyChange("reload", null, null);
    }

    public String applyPendingXml() {
        if (pending == null) return null;
        if (workspace == null) return "BPF 画板尚未加载";
        if (!Objects.equals(pendingBase, currentXml())) return "画板已修改，请先合并 XML 草稿与画板内容";
        String draft = pending;
        pending = null;
        String error = workspace.applyXmlFromView(draft);
        if (error != null) pending = draft;
        return error;
    }

    static String save(BpfFileEditorProvider.BpfFileEditor editor) {
        if (!(editor.workspace() instanceof BpfWorkspace)) return editor.loadError();
        BpfWorkspace workspace = (BpfWorkspace) editor.workspace();
        BpfSession session = (BpfSession) editor.xmlSource();
        if (session.workspace != workspace) return "此 BPF 的画板会话已切换，请在当前画板保存";
        if (!workspace.commitCell()) return "请先完成当前单元格编辑";
        String error = session.applyPendingXml();
        if (error != null) return error;
        if (!workspace.isDirty()) return null;
        VirtualFile file = editor.file();
        String draft = workspace.currentXml();
        String candidate = workspace.renderCandidate();
        BpfXmlSupport.parse(candidate);
        var issues = workspace.validate();
        if (!issues.isEmpty() && BpfSaveValidationDialog.confirm(editor.project(), issues, candidate)
                != BpfSaveValidationDialog.Decision.FORCE) return null;
        if (!editor.isUsable() || session.hasPendingXml() || !draft.equals(workspace.currentXml())) {
            return "确认期间草稿已变化，请重新保存";
        }
        byte[] bytes = workspace.encode(candidate);
        String[] failure = {null};
        WriteCommandAction.runWriteCommandAction(editor.project(), () -> {
            try {
                if (!file.isValid() || !file.isWritable()) {
                    failure[0] = "BPF 文件已失效或不可写";
                } else if (!Arrays.equals(session.snapshot, file.contentsToByteArray())) {
                    failure[0] = "BPF 文件已被外部修改，请保留草稿并核对磁盘内容";
                } else {
                    file.setBinaryContent(bytes);
                }
            } catch (IOException exception) {
                failure[0] = exception.toString();
            }
        });
        if (failure[0] != null) return failure[0];
        session.snapshot = bytes;
        session.baseline = normalize(candidate);
        workspace.markSaved(candidate, bytes);
        editor.markSaved(true);
        BpfNotice.info(editor.project(), "已保存 BPF " + file.getName());
        return null;
    }

    public void addXmlListener(PropertyChangeListener listener) { events.addPropertyChangeListener("xml", listener); }
    public void removeXmlListener(PropertyChangeListener listener) { events.removePropertyChangeListener("xml", listener); }
    public void addReloadListener(PropertyChangeListener listener) { events.addPropertyChangeListener("reload", listener); }
    public void removeReloadListener(PropertyChangeListener listener) { events.removePropertyChangeListener("reload", listener); }
    public void addSelectionListener(PropertyChangeListener listener) { events.addPropertyChangeListener("selection", listener); }
    public void removeSelectionListener(PropertyChangeListener listener) { events.removePropertyChangeListener("selection", listener); }
}
