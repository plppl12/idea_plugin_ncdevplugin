package com.air.nc5dev.editor.common;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import org.jetbrains.annotations.NotNull;

/** Project shutdown guard shared by BPF editors without depending on the BMF package. */
public final class BpfProjectGuard {
    private static final Key<Boolean> CLOSING_PROJECT = Key.create("nc.bpf.closing.project");

    private BpfProjectGuard() {
    }

    /** Returns whether callbacks touching PSI or Swing must be abandoned. */
    public static boolean isClosingOrDisposed(Project project) {
        return project == null || project.isDisposed() || Boolean.TRUE.equals(project.getUserData(CLOSING_PROJECT));
    }

    /** Marks a project as closing. This method deliberately performs no I/O. */
    public static void markClosing(@NotNull Project project) {
        if (!project.isDisposed()) {
            project.putUserData(CLOSING_PROJECT, Boolean.TRUE);
        }
    }
}
