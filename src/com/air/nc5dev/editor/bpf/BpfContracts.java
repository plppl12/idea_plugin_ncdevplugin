package com.air.nc5dev.editor.bpf;

import com.air.nc5dev.editor.bpf.model.BpfDocument;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;

import javax.swing.JComponent;
import java.beans.PropertyChangeListener;
import java.nio.charset.Charset;
import java.util.List;

/** Contracts that keep T01 entry points independent from later parsing, save and canvas implementations. */
public final class BpfContracts {
    private BpfContracts() {
    }

    public static final String EDITOR_TYPE_ID = "nc-bpf-metadata";
    public static final String XML_VIEW_TYPE_ID = "nc-bpf-xml-view";
    public static final String EXT = "bpf";

    /** Implemented by the T03 BpfXmlSupport loader. */
    public interface Loader {
        BpfLoadResult load(Project project, VirtualFile file);
    }

    /** Implemented by the T04 canvas panel factory. */
    public interface WorkspaceFactory {
        Workspace create(Project project, VirtualFile file, BpfLoadResult result);
    }

    /** Implemented by the T03 BpfSourceImage. */
    public interface SourceImage {
        byte[] raw();

        Charset charset();

        byte[] encode(String text);
    }

    /** Implemented by T03 BpfXmlWriter; the only XML text producer. */
    public interface TextRenderer {
        String render(BpfDocument document);

        /** Renders the supplied cloned candidate without mutating it or the live draft. */
        String render(org.dom4j.Document candidate, long candidateVersion);
    }

    /** Implemented by T03 BpfXmlSupport secure parser. */
    public interface Parser {
        org.dom4j.Document parse(String text);
    }

    /** Implemented by T03 BpfSaveService. */
    public interface SaveHandler {
        String save(BpfFileEditorProvider.BpfFileEditor editor);
    }

    /** Canvas operations required by both editor entry points. */
    public interface Workspace {
        JComponent component();

        boolean commitCell();

        boolean isEditing();

        String currentXml();

        String renderCandidate();

        List<String> validate();

        /** Returns null on success or a readable error. */
        String applyXmlFromView(String xml);

        void markSaved(String canonical, byte[] bytes);

        void addChangeListener(PropertyChangeListener listener);

        void removeChangeListener(PropertyChangeListener listener);

        void dispose();
    }

    /** Creates the T03 per-file shared session. */
    public interface XmlSourceFactory {
        XmlSource create(Project project, VirtualFile file);
    }

    /** Read/write bridge backed by the T03 BpfEditorSession. */
    public interface XmlSource {
        String currentXml();

        String baselineXml();

        String selectedKey();

        void setSelectedKey(String key);

        boolean hasPendingXml();

        void recordViewEdit(String renderedBase, String draft);

        String applyPendingXml();

        void addXmlListener(PropertyChangeListener listener);

        void addReloadListener(PropertyChangeListener listener);

        void addSelectionListener(PropertyChangeListener listener);

        void removeSelectionListener(PropertyChangeListener listener);

        void removeXmlListener(PropertyChangeListener listener);

        void removeReloadListener(PropertyChangeListener listener);
    }

    public static final Loader LOADER = BpfXmlSupport::load;
    public static final WorkspaceFactory FACTORY = BpfWorkspace::new;
    public static final TextRenderer RENDERER = new TextRenderer() {
        public String render(BpfDocument document) { return BpfXmlSupport.render(document.xml()); }
        public String render(org.dom4j.Document candidate, long version) { return BpfXmlSupport.render(candidate); }
    };
    public static final Parser PARSER = BpfXmlSupport::parse;
    public static final SaveHandler SAVER = BpfSession::save;
    public static final XmlSourceFactory SOURCE_FACTORY = BpfSession::get;
}
