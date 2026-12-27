# 轻盈 2.0.2 · 界面改造补丁源码（elastic-nav v6）

本目录是轻盈 2.0.2 的界面与交互补丁源码：在不修改原版 `classes.dex` 的前提下，以 `classes2.dex` 的方式接入新的导航、搜索框与路线交互，业务逻辑继续复用 2.0.2 原版类。

## 改造内容

- 底部导航：悬浮圆角胶囊 +「弹性伸缩」——页面内容铺满全屏，选中项展开为图标 + 文字，其余项收起为图标；按住可横向滑动，手指经过哪个标签即预览对应页面，松手按速度前瞻并磁吸落位。
- 位置页搜索框：未点击时收起为右侧与定位 / 指北针同列的 48dp 圆形搜索按钮，点击后从右向左展开；点外部、失焦或收起键盘自动收回，展开 / 收起只重排自身，不再带动地图滑动。
- 地图双指旋转：恢复双指旋转并调低灵敏度——保留原生 35%，加 6° 旋转死区（捏合缩放的小偏转不误触发旋转，明显旋转超过死区才按比例生效），缩放 / 平移不受影响。
- 按里程暂停：每张路线卡片底部可设置「按里程暂停 ___ 公里后暂停」，按路线分别保存，回放到设定里程自动暂停、模拟不结束。

## 目录结构

```
src/com/navlab/dynamicnav/   UI 设计库「弹性伸缩」导航组件（含本项目的铺满模式 / 胶囊描边扩展）
src/dev/yingji/app/          补丁业务类
    MainNavActivity.java         继承原 MainActivity：替换底部导航、重排视图层级、各页底部避让
    HiddenSearchController.java  搜索框隐藏：圆形按钮 / 展开收缩动画 / 失焦与键盘收起
    MapTouchGuard.java           地图触摸守护：双指旋转灵敏度 35% + 6° 死区 + 搜索框触摸兜底
    MilePauseGuard.java          按里程暂停：给路线卡片注入设置行、监听 SimState、到点暂停
stubs/dev/yingji/app/        编译桩（仅编译期使用，不打进 APK）
tools/axml_patch.py          二进制 AndroidManifest 字符串替换工具
build.py                     一键构建脚本
CHANGELOG.md                 v1–v6 迭代记录与装机验收清单
```

## 工作原理

- 原版 `classes.dex` 保持不动，补丁类打包为 `classes2.dex` 追加进 APK（与主 dex 不冲突）。
- `MainNavActivity extends MainActivity`：页面逻辑（四个标签页、外部 Intent 入口、更新检查、权限回执等）全部复用父类；
  与 2.0.2 的交互通过反射完成（`content` / `tabs` / `switchTab` / `LocationTab` / `RouteTab` / `SimState` / `MockService`），不复制业务代码。
- 清单只改启动入口：`dev.yingji.app.MainActivity` → `dev.yingji.app.MainNavActivity`。
- 页面结构：原 `LinearLayout(content + 导航)` 被替换为 `FrameLayout(content 铺满 + 导航悬浮底部)`；地图页卡片上移、列表页底部留白。

## 构建

环境要求：Python 3.8+、JDK 11+（`javac` / `keytool`）、Android SDK `build-tools 35.0.0`（`d8` / `zipalign` / `apksigner`）。

```powershell
$env:QY_APK      = "D:\path\to\qingying-2.0.2.apk"     # 原版 2.0.2 底包（必填，自备）
$env:ANDROID_SDK = "$env:LOCALAPPDATA\Android\Sdk"     # 可选
$env:JAVA_HOME   = "C:\Program Files\Java\jdk-17"       # 可选，未设置时用 PATH 中的 javac
# 可选：发布签名（不设置则自动生成 build/debug.keystore 自签，仅供自测）
$env:KS_PATH     = "D:\keys\qingying-release.keystore"
$env:KS_ALIAS    = "qingying"
$env:KS_PASS     = "******"

python build.py
```

产物：`out/qingying-2.0.2-elastic-nav-v6.apk`

> 与 2.0.2 原版同签名才能覆盖安装且保留数据；自签 debug 证书只能卸载重装，仅用于自测。

## 注意

- 本目录仅含补丁源码与构建脚本；原版 2.0.2 底包、发布签名 keystore 均不在此仓库，请勿提交。
- 正式发布包见 [`releases/qingying-2.0.2.apk`](../releases/qingying-2.0.2.apk)。
- 未做自动化测试，装机验收清单见 `CHANGELOG.md`。
