package dev.yingji.app;

import android.view.View;

/** 主界面四个标签页的统一契约。 */
public interface MainTab {
    View view();

    /** 成为当前可见标签页（或从后台返回）时调用。 */
    void onShow();

    /** 切换到其他标签页时调用。 */
    void onHide();
}
