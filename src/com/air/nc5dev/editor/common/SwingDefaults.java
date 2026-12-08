package com.air.nc5dev.editor.common;

import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicCheckBoxMenuItemUI;
import javax.swing.plaf.basic.BasicCheckBoxUI;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicLabelUI;
import javax.swing.plaf.basic.BasicListUI;
import javax.swing.plaf.basic.BasicMenuUI;
import javax.swing.plaf.basic.BasicMenuItemUI;
import javax.swing.plaf.basic.BasicOptionPaneUI;
import javax.swing.plaf.basic.BasicPanelUI;
import javax.swing.plaf.basic.BasicPopupMenuSeparatorUI;
import javax.swing.plaf.basic.BasicPopupMenuUI;
import javax.swing.plaf.basic.BasicProgressBarUI;
import javax.swing.plaf.basic.BasicRadioButtonMenuItemUI;
import javax.swing.plaf.basic.BasicRadioButtonUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicScrollPaneUI;
import javax.swing.plaf.basic.BasicSeparatorUI;
import javax.swing.plaf.basic.BasicSpinnerUI;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.plaf.basic.BasicTableUI;
import javax.swing.plaf.basic.BasicTextAreaUI;
import javax.swing.plaf.basic.BasicTextFieldUI;
import javax.swing.plaf.basic.BasicToolBarUI;
import javax.swing.plaf.basic.BasicToolTipUI;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.plaf.basic.BasicViewportUI;

/**
 * 补齐当前主题缺失的 Swing UI 委托。
 *
 * <p>某些 IDEA 主题/沙箱下 UIManager 缺少这些键，导致 JComboBox 弹层里的
 * JScrollPane$ScrollBar、JPopupMenu 分隔线等在构造期抛
 * "no ComponentUI class for ..."。只在缺键时补，绝不覆盖平台已安装的 Darcula UI。
 */
public final class SwingDefaults {
    private SwingDefaults() {
    }

    /** Installs Basic UI delegates only for keys missing from the active theme. */
    public static void install() {
        putIfMissing("ListUI", BasicListUI.class);
        putIfMissing("ScrollBarUI", BasicScrollBarUI.class);
        putIfMissing("SeparatorUI", BasicSeparatorUI.class);
        putIfMissing("PopupMenuSeparatorUI", BasicPopupMenuSeparatorUI.class);
        putIfMissing("ComboBoxUI", BasicComboBoxUI.class);
        putIfMissing("TabbedPaneUI", BasicTabbedPaneUI.class);
        putIfMissing("ProgressBarUI", BasicProgressBarUI.class);
        putIfMissing("ScrollPaneUI", BasicScrollPaneUI.class);
        putIfMissing("ViewportUI", BasicViewportUI.class);
        putIfMissing("MenuUI", BasicMenuUI.class);
        putIfMissing("MenuItemUI", BasicMenuItemUI.class);
        putIfMissing("CheckBoxMenuItemUI", BasicCheckBoxMenuItemUI.class);
        putIfMissing("RadioButtonMenuItemUI", BasicRadioButtonMenuItemUI.class);
        putIfMissing("PopupMenuUI", BasicPopupMenuUI.class);
        putIfMissing("TableUI", BasicTableUI.class);
        putIfMissing("TreeUI", BasicTreeUI.class);
        putIfMissing("SpinnerUI", BasicSpinnerUI.class);
        putIfMissing("SplitPaneUI", BasicSplitPaneUI.class);
        putIfMissing("ToolBarUI", BasicToolBarUI.class);
        putIfMissing("ToolTipUI", BasicToolTipUI.class);
        putIfMissing("PanelUI", BasicPanelUI.class);
        putIfMissing("OptionPaneUI", BasicOptionPaneUI.class);
        putIfMissing("LabelUI", BasicLabelUI.class);
        putIfMissing("ButtonUI", BasicButtonUI.class);
        putIfMissing("CheckBoxUI", BasicCheckBoxUI.class);
        putIfMissing("RadioButtonUI", BasicRadioButtonUI.class);
        putIfMissing("TextFieldUI", BasicTextFieldUI.class);
        putIfMissing("TextAreaUI", BasicTextAreaUI.class);
    }

    private static void putIfMissing(String key, Class<?> uiClass) {
        if (UIManager.get(key) == null) {
            UIManager.put(key, uiClass.getName());
        }
    }
}
