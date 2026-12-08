package com.air.nc5dev.editor.common;

import com.intellij.openapi.ui.Splitter;
import com.intellij.util.ui.JBUI;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.function.Consumer;

/** EDT and Swing helpers kept independent of the BPF model package. */
public final class BpfSwing {
    private BpfSwing() {
    }

    /** Creates a flat toolbar button compatible with the IDEA 2021.2 UI. */
    public static JButton toolButton(String text, java.awt.event.ActionListener listener) {
        JButton button = new JButton(text);
        button.setFocusable(false);
        button.putClientProperty("JButton.buttonType", "tool");
        button.setBorder(JBUI.Borders.empty(3, 7));
        button.addActionListener(listener);
        return button;
    }

    /**
     * Installs proportion constraints on a JBSplitter. Splitter only fires "proportion";
     * the JSplitPane divider property would silently disable this listener.
     */
    public static SplitterConstraints installSplitterConstraints(Splitter splitter, float min, float max,
                                                                  Consumer<Float> onProportion) {
        SplitterConstraints constraints = new SplitterConstraints(splitter, min, max, onProportion);
        splitter.addPropertyChangeListener("proportion", event -> constraints.update());
        splitter.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                constraints.update();
            }
        });
        constraints.update();
        return constraints;
    }

    /** Owns listeners and recursion state for one splitter. Call close() on UI disposal. */
    public static final class SplitterConstraints {
        private final Splitter splitter;
        private final float min;
        private final float max;
        private final Consumer<Float> callback;
        private volatile boolean applyingLayout;
        private volatile boolean layoutDisposed;

        private SplitterConstraints(Splitter splitter, float min, float max, Consumer<Float> callback) {
            this.splitter = splitter;
            this.min = Math.max(0.0f, Math.min(1.0f, min));
            this.max = Math.max(this.min, Math.min(1.0f, max));
            this.callback = callback;
        }

        private void update() {
            if (layoutDisposed || applyingLayout) {
                return;
            }
            float current = splitter.getProportion();
            if (!Float.isFinite(current) || current <= 0.0f) {
                current = min;
            }
            float clamped = Math.max(min, Math.min(max, current));
            boolean previous = applyingLayout;
            applyingLayout = true;
            try {
                if (Math.abs(current - clamped) >= 0.0001f) {
                    splitter.setProportion(clamped);
                }
                if (callback != null) {
                    callback.accept(clamped);
                }
            } finally {
                applyingLayout = previous;
            }
        }

        /** Prevents callbacks after the owning editor has been disposed. */
        public void close() {
            layoutDisposed = true;
        }
    }
}
