package com.air.nc5dev.editor.bmf.publish;

import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.util.NlsContexts;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 委托包装 {@link ProgressIndicator}：进度条行为完全交给底层真实 indicator，
 * 同时把 setText/setText2 的状态文本同步写入 {@link PublishLogDialog}。
 *
 * <p>这样发布核心逻辑（BmfSwingNodePublish / BmfLcdpPublish）不用改，
 * 原来的进度条保留，日志窗口也能实时看到每一阶段的状态。</p>
 */
public final class LoggingProgressIndicator implements ProgressIndicator {
    private final ProgressIndicator delegate;
    private final PublishLogDialog log;

    public LoggingProgressIndicator(ProgressIndicator delegate, PublishLogDialog log) {
        this.delegate = delegate;
        this.log = log;
    }

    @Override
    public void start() { delegate.start(); }

    @Override
    public void stop() { delegate.stop(); }

    @Override
    public boolean isRunning() { return delegate.isRunning(); }

    @Override
    public void cancel() { delegate.cancel(); }

    @Override
    public boolean isCanceled() { return delegate.isCanceled(); }

    @Override
    public void setText(@NlsContexts.ProgressText String text) {
        delegate.setText(text);
        log.append(text);
    }

    @Override
    public @NlsContexts.ProgressText String getText() { return delegate.getText(); }

    @Override
    public void setText2(@NlsContexts.ProgressDetails String text) {
        delegate.setText2(text);
        log.append(text);
    }

    @Override
    public @NlsContexts.ProgressDetails String getText2() { return delegate.getText2(); }

    @Override
    public double getFraction() { return delegate.getFraction(); }

    @Override
    public void setFraction(double v) { delegate.setFraction(v); }

    @Override
    public void pushState() { delegate.pushState(); }

    @Override
    public void popState() { delegate.popState(); }

    @Override
    public boolean isModal() { return delegate.isModal(); }

    @Override
    public @NotNull ModalityState getModalityState() { return delegate.getModalityState(); }

    @Override
    public void setModalityProgress(@Nullable ProgressIndicator progress) { delegate.setModalityProgress(progress); }

    @Override
    public boolean isIndeterminate() { return delegate.isIndeterminate(); }

    @Override
    public void setIndeterminate(boolean b) { delegate.setIndeterminate(b); }

    @Override
    public void checkCanceled() { delegate.checkCanceled(); }

    @Override
    public boolean isPopupWasShown() { return delegate.isPopupWasShown(); }

    @Override
    public boolean isShowing() { return delegate.isShowing(); }
}
