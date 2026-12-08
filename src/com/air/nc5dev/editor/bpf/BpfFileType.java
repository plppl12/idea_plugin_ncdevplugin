package com.air.nc5dev.editor.bpf;

import com.intellij.lang.xml.XMLLanguage;
import com.intellij.openapi.fileTypes.LanguageFileType;
import com.intellij.openapi.util.IconLoader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.Icon;

/** NC business-interface metadata file type. XML supplies syntax highlighting and PSI. */
public final class BpfFileType extends LanguageFileType {
    private static final Icon FILE_ICON = IconLoader.getIcon("/images/bpf.svg", BpfFileType.class);
    public static final BpfFileType INSTANCE = new BpfFileType();

    private BpfFileType() {
        super(XMLLanguage.INSTANCE);
    }

    @NotNull
    @Override
    public String getName() {
        return "NC BPF";
    }

    @NotNull
    @Override
    public String getDisplayName() {
        return getName();
    }

    @NotNull
    @Override
    public String getDescription() {
        return "NC 业务接口元数据";
    }

    @NotNull
    @Override
    public String getDefaultExtension() {
        return BpfContracts.EXT;
    }

    @Nullable
    @Override
    public Icon getIcon() {
        return FILE_ICON;
    }
}
