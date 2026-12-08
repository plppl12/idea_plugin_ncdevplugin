package com.air.nc5dev.editor.common;

import com.air.nc5dev.editor.bmf.publish.metadata.BmfDatabaseOperationDialog;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Shared entry point for the official metadata publication UI. */
public final class MetadataPublisher {
    private MetadataPublisher() {
    }

    public static void publishBusinessModel(Project project, VirtualFile file, String label, BooleanSupplier active,
                                            BooleanSupplier unsaved, Consumer<String> completed) {
        BmfDatabaseOperationDialog.publishBusinessModel(project, file, label, active, unsaved,
                (message, target) -> completed.accept(message));
    }
}
