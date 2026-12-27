package dev.yingji.app;

/**
 * 编译期桩类：仅声明 MilePauseGuard 用到的监听接口与注册函数，不打包进 APK。
 * 运行时解析到 APK 原始 dex 中真实的 SimState 与 SimState$Listener。
 */
public class SimState {

    public interface Listener {
        void onSimChanged();
    }

    public static void addListener(Listener l) {
    }

    public static void removeListener(Listener l) {
    }
}
