package com.air.nc5dev.editor.common;

import com.intellij.ui.JBColor;
import com.intellij.util.ui.JBUI;

import javax.swing.JButton;
import javax.swing.Box;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;

/** A narrow edge control that gives the canvas back the space of a collapsed sidebar. */
public final class CanvasSideRail {
    private CanvasSideRail() {
    }

    public static JPanel create(String arrow, String label, Runnable expand) {
        Dimension size = JBUI.size(18, 24);
        JPanel rail = new JPanel(new BorderLayout());
        JButton button = new ExpandButton(arrow);
        button.setMargin(JBUI.emptyInsets());
        button.setBorder(JBUI.Borders.empty());
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setMinimumSize(size);
        button.setPreferredSize(size);
        button.setToolTipText(label);
        button.getAccessibleContext().setAccessibleName(label);
        button.addActionListener(event -> {
            rail.setVisible(false);
            expand.run();
        });
        rail.setOpaque(false);
        rail.add(button, BorderLayout.NORTH);
        rail.setVisible(false);
        return rail;
    }

    public static JPanel stack(JPanel... rails) {
        Box buttons = Box.createVerticalBox();
        for (JPanel rail : rails) {
            buttons.add(rail);
        }
        JPanel edge = new JPanel(new BorderLayout());
        edge.setOpaque(false);
        edge.add(buttons, BorderLayout.NORTH);
        return edge;
    }

    private static final class ExpandButton extends JButton {
        private static final int DURATION_MILLIS = 900;
        private static final JBColor OUTLINE = new JBColor(0xB5C4D6, 0x566579);
        private static final JBColor ACTIVE = new JBColor(0x376CB9, 0x7BA8E0);
        private static final JBColor BEAM = new JBColor(0x426CF0, 0xA3CAFF);
        private final Timer timer;
        private long startedAt;

        private ExpandButton(String arrow) {
            super(arrow);
            timer = new Timer(30, event -> tick());
            addHierarchyListener(event -> {
                if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                    if (isShowing()) {
                        startedAt = System.nanoTime();
                        timer.restart();
                    } else {
                        timer.stop();
                    }
                }
            });
        }

        private void tick() {
            if (progress() >= 1 || !isShowing()) {
                timer.stop();
            }
            repaint();
        }

        private double progress() {
            return (System.nanoTime() - startedAt) / (DURATION_MILLIS * 1_000_000.0);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            float width = getWidth() - 3f;
            float height = getHeight() - 3f;
            if (width <= 0 || height <= 0) {
                return;
            }
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                float radius = JBUI.scale(6);
                var border = new RoundRectangle2D.Float(1.5f, 1.5f, width, height, radius, radius);
                g.setStroke(new BasicStroke(JBUI.scale(1f)));
                g.setColor(getModel().isRollover() || isFocusOwner() ? ACTIVE : OUTLINE);
                g.draw(border);
                if (timer.isRunning()) {
                    Point2D center = pointOnEdge(width, height, progress());
                    g.setPaint(new RadialGradientPaint(center, JBUI.scale(9f), new float[]{0, 1},
                            new Color[]{BEAM, new Color(BEAM.getRed(), BEAM.getGreen(), BEAM.getBlue(), 0)}));
                    g.setStroke(new BasicStroke(JBUI.scale(2f)));
                    g.draw(border);
                }
            } finally {
                g.dispose();
            }
        }

        private static Point2D pointOnEdge(float width, float height, double progress) {
            double distance = progress * 2 * (width + height);
            if (distance < width) {
                return new Point2D.Double(1.5 + distance, 1.5);
            }
            distance -= width;
            if (distance < height) {
                return new Point2D.Double(1.5 + width, 1.5 + distance);
            }
            distance -= height;
            if (distance < width) {
                return new Point2D.Double(1.5 + width - distance, 1.5 + height);
            }
            return new Point2D.Double(1.5, 1.5 + height - (distance - width));
        }
    }
}
