package com.navlab.dynamicnav;

/** 所有 NavLab 导航视图共用的选中回调。 */
public interface OnNavItemSelectedListener {
    /**
     * @param index 新的选中索引（从 0 开始）
     * @param label 当前项的标签文本，可能为空字符串
     */
    void onNavItemSelected(int index, String label);
}
