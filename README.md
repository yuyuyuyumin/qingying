<div align="center">

# 轻盈 · Qingying

**简洁、克制的 Android 位置模拟工具** —— 地图选点、路线回放与悬浮控制窗

黑 · 灰 · 白配色 / 白色文字 / Google 淡蓝按钮 / 纯 Android 框架 · 无第三方 SDK

![Platform](https://img.shields.io/badge/Android-10%2B-8AB4F8?style=flat-square)
![Language](https://img.shields.io/badge/Java-100%25-8AB4F8?style=flat-square)
![Version](https://img.shields.io/badge/version-1.1.8-8AB4F8?style=flat-square)
![License](https://img.shields.io/badge/license-GPL--3.0-8AB4F8?style=flat-square)

[功能特性](#功能特性) · [界面预览](#界面预览) · [快速开始](#快速开始) · [权限与隐私](#权限与隐私) · [动态更新](#动态更新) · [构建](#构建) · [常见问题](#常见问题)

</div>

> **声明**：本项目仅供学习、研究与自有设备上的开发测试使用。请勿用于考勤代打卡、伪造行程、校园运动作弊、诈骗或规避监管等用途，请遵守当地法律法规及目标应用的协议。

---

## 升级与兼容说明

- **签名统一**：GitHub Releases 自 v1.1.0 起所有安装包使用同一签名（SHA-256 `f7422e30…`），v1.1.5-fix1 起开发构建也统一为此密钥。从 Releases 安装的用户，安装新版**直接覆盖、无需卸载**，数据保留。
- **v1.1.4 及以上用户**：应用内自动检查（多线路）会提示当前最新版 `v1.1.8`，点「立即更新」下载后直接安装即可；也可在「设置 → 关于 → 检查更新」手动检查（失败自动切备用线路）。
- **v1.1.0 ~ v1.1.3 用户**：旧版内置的是单线路更新检查（`raw.githubusercontent.com`），国内网络下可能收不到推送或提示网络失败。请到 [Releases](https://github.com/yuyuyuyumin/qingying/releases/latest) 手动下载 `qingying-1.1.8.apk` 安装一次（同签名直接覆盖，无需卸载）；装上之后自动更新即走 5 条配置线路 + 4 条 APK 镜像。
- **请只从 Releases 下载安装**：Actions 里的 Artifact 与个人转发的调试包使用临时调试密钥，签名与 Releases 不一致（会提示“安装失败(-7) / 与已安装应用签名不同”）。
- **曾装过调试签名版（签名 `c0ca4b2e…`）的旧安装**：安卓不允许原地更换签名，需卸载一次后安装当前最新版 `v1.1.8`；卸载前可先备份本机数据（收藏、路线、运动参数、捐赠记录）。

### 当前版本 v1.1.8 更新摘要

- 路线到达终点后进入「保持模拟中」，可转为定点模拟或手动停止（转换前二次确认）；运行时长不再计入保持时间。
- 路线编辑新增帮助页、长按节点菜单与撤销，再次点击已选节点可取消选中；选中态更醒目。
- 新增「飞行」速度档（默认 800、上限 20000 km/h）；悬浮摇杆支持 步行 / 跑步 / 骑行 / 飞行 四档配速与微调。
- 定位稳定性：模拟期间统一接管 gps / network / fused，修复高速移动时真实定位渗入与跳位；原始蓝点改为模拟开始时的快照。
- 捐赠页展示「已有 2 人捐赠」与感谢文案，移除「已支持 ¥X」显示；**感谢两位捐赠者的支持**。
- 本版为正式构建（无 debuggable 标记），签名与线上一致（`f7422e30…`），可直接覆盖安装。

## 这是什么

**轻盈（Qingying）** 是一名学生开发者在课余时间做的 Android 位置模拟应用：免费、没有广告、没有联网统计，纯 Java + Android 框架实现，不依赖 Gradle、AndroidX 或任何第三方 SDK。

它依托 Android 开发者选项里的“模拟位置信息应用”机制工作（**不需要 Root**），并把自己关心的部分做得尽量轻盈：

- 在地图上选点、搜索、输入坐标，或直接使用真实位置作为起点；
- 把多个途经点连成路线，按步行 / 跑步 / 骑行速度连续回放；
- 切到别的应用时，用可拖动、可折叠的**路线悬浮窗**看进度、调速、暂停或停止；
- 遇到新版本时，通过仓库里的 `docs/update.json` 收到更新提示。

## 功能特性

### 位置模拟
- 基于 Android 模拟位置接口，同时接管 `gps` / `network` / `fused` 定位源（不同机型可能无法接管 `fused`，其余源仍可工作）；
- 其他应用读取到的定位即为你设定的模拟坐标；
- 打开应用自动定位到真实位置（蓝色圆点）并显示地址，移动时持续跟随；定位按精度过滤，忽略明显更粗的基站/WiFi 结果，蓝点旁显示 `±X m`；
- 设置里可切换「同时显示原始位置与虚拟位置」：开启时模拟期间保留原始蓝点（仅本机显示，fused 融合定位提供真实值）；关闭后只显示虚拟位置且 gps/network/fused 全部接管；定位按精度过滤，忽略明显更粗的基站/WiFi 结果，蓝点旁显示 `±X m`；
- 设置里可切换「同时显示原始位置与虚拟位置」：开启时模拟期间保留原始蓝点（仅本机显示，fused 融合定位提供真实值）；关闭后只显示虚拟位置且 gps/network/fused 全部接管；
- 模拟运行期间暂时隐藏真实蓝点，只展示模拟位置，避免两个点造成混淆。

### 地图与选点
- 自绘瓦片地图：平移、双指缩放、点按选点、标记与路线折线；
- 底图可在 **高德地图**（默认，国内加载快，GCJ-02 显示转换）与 **OpenStreetMap**（WGS-84，需可访问海外网络）之间切换；
- 地点搜索与逆地理编码使用 [Photon](https://photon.komoot.io/)（OpenStreetMap 数据）；
- 经纬度输入独立放在「设置 → 定位经纬度」：可分别填纬度/经度或粘贴 `纬度, 经度`（如 `40.712742, -74.013382`），选择“定位到地图”或“定位并开始模拟”；
- 经纬度显示 / 输入格式与上报给系统的坐标系均支持 **WGS-84 / GCJ-02 / BD-09** 三选一（内部统一按 WGS-84 计算，避免不同地图坐标系混淆导致“不准”）；
- 数据模型统一为 WGS-84，可在设置里选择上报时转为 GCJ-02；
- 默认视角贴近街区，最高可放大到 20 级：超出底图瓦片级别时，自动用最高级瓦片平滑放大显示。

### 路线编辑与回放
- 最多 **50** 个途经点：点地图按顺序添加；点选标记后可点地图移动，或删除该点；
- 实时统计途经点数、全程距离、按当前速度模式估算的时长；
- 三种速度模式：**步行 / 跑步 / 骑行**；三种播放方式：**单次 / 循环 / 往返**；
- 回放状态：已走里程、剩余里程、剩余时间、进度条；支持暂停 / 继续 / 停止；
- 模拟进行中会锁定节点编辑，避免修改正在回放的路线；
- 新建路线自动以当前模拟位置（或真实位置）为中心，不再固定在北京；编辑面板默认收起，点面板右上角箭头展开速度 / 播放方式等设置，把地图留给途经点编辑。

### 路线悬浮窗
- 路线模拟时，在其他应用上层显示可拖动的控制小窗；回到「轻盈」时自动隐藏；
- 可折叠为「路线名 · 进度%」胶囊；
- 展开后可查看进度、已走 / 剩余里程与时间、当前速度与计时；
- 可直接切换速度模式与播放方式、以 ±0.5 km/h 微调速度、暂停 / 继续、打开路线编辑或停止；
- 所有运行时改动立即生效，并写回已保存的路线设置。

### 悬浮摇杆
- 需要悬浮窗权限；可拖动、可关闭；
- 拖动圆点控制移动方向与速度（最大速度取「骑行」预设）；
- 尚未定点时，摇杆从真实位置起步。

### 收藏与记录
- 收藏地点、收藏路线、最近 30 条模拟记录（仅保存在本机）；
- 支持重命名、复制、删除；记录卡片可一键回到对应位置。

### 经纬度与坐标系

所有坐标在内部统一按 WGS-84 计算，界面与写入系统时再按设置换算：

| 设置项（设置 → 经纬度与位置显示） | 选项 | 说明 |
| --- | --- | --- |
| 定位经纬度 | 纬度 / 经度输入 | 独立入口：可定位到地图，或“定位并开始模拟”；按当前显示格式解析 |
| 经纬度显示 / 输入格式 | WGS-84 / GCJ-02 / BD-09 | 只影响界面显示与输入的数字；高德/腾讯等地图取到的坐标可选 GCJ-02，百度地图选 BD-09 |
| 上报给系统的坐标系 | WGS-84 / GCJ-02 / BD-09 | 写入模拟位置时输出的坐标系，默认 WGS-84（大多数应用自行做偏移换算） |
| 同时显示原始位置与虚拟位置 | 开 / 关 | 开：模拟期间仍显示原始蓝点（fused 融合定位，仅本机）；关：只显示虚拟位置，gps/network/fused 全部接管 |

真实定位会做精度筛选：已有较准定位时忽略明显更粗的基站/WiFi 结果，蓝点旁实时显示精度 `±X m`。

## 动态更新
- 启动时静默检查 `docs/update.json`，版本更高即弹窗提示；检查失败 12 秒后自动重试一次；
- 配置读取与安装包下载均支持**多线路并发 / 自动切换**（GitHub Raw、GitHub API、网页直链、jsDelivr 双节点），适配国内网络；
- 应用内通过系统 DownloadManager 下载 APK，完成后拉起系统安装器；下载失败自动换线重试；
- 设置 → 关于 → **检查更新** 可手动检查；
- 支持 `force` 强制更新、“稍后”跳过该版本。

## 界面预览

<p align="center">
  <img src="docs/screenshots/01-settings.png" width="30%" alt="设置页：位置信息声明、捐赠开发者入口、权限清单" />
  <img src="docs/screenshots/02-donate.png" width="30%" alt="捐赠开发者：开发说明与金额选择" />
  <img src="docs/screenshots/03-route-editor.png" width="30%" alt="路线编辑：途经点、速度与播放方式" />
</p>
<p align="center">
  <sub>设置页 · 捐赠开发者 · 路线编辑</sub>
</p>
<p align="center">
  <img src="docs/screenshots/04-route-overlay.png" width="62%" alt="路线模拟悬浮控制窗（显示在其它应用上层）" />
</p>
<p align="center">
  <sub>路线悬浮控制窗：在其他应用上层查看进度、调速、暂停或停止</sub>
</p>

> 截图仅展示页面顶部说明，不包含赞赏码、真实位置与个人支持记录。

## 快速开始

1. 安装 APK（Android 10 及以上）。
2. 打开「设置 → 关于手机」，连续点击版本号开启**开发者选项**。
3. 进入「开发者选项 → 选择模拟位置信息应用」，选中 **轻盈**。
4. 打开轻盈 →「设置」，确认三项为“已就绪”：
   - **定位权限**：显示当前位置与启用模拟定位前台服务；
   - **模拟位置应用**：上一步所选；
   - **悬浮窗权限**（可选）：悬浮摇杆与路线悬浮窗。
5. 回到「位置」页：点地图选点、搜索地点或直接输入坐标，点击 **开始模拟**。
6. 需要路线时进入「路线」→ 新建路线 → 点地图添加途经点 → 选择速度与播放方式 → 开始模拟。

> 模拟结果是否被目标应用采纳，取决于系统策略、坐标系、缓存以及目标应用自身的检测逻辑；部分应用（例如微信等）可能忽略模拟位置。

## 权限与隐私

### 位置信息声明

- **本应用不会收集、保存或上传您的任何位置信息。**
- 定位权限仅在本机用于：在地图上显示你的当前位置（蓝色圆点）、辅助选点，以及启用 Android 要求的 `location` 类型模拟定位前台服务；
- 不含任何第三方定位 SDK 或统计 SDK；位置数据不落盘、不上传；
- 模拟坐标来自你在地图上的选点、搜索、路线编辑或当前定位，仅通过系统“模拟位置”接口写入系统；
- 模拟运行期间，系统返回的模拟坐标不会覆盖真实位置记录；停止后蓝点恢复并继续跟随真实移动。

### 权限清单

| 权限 | 用途 |
| --- | --- |
| `INTERNET`、`ACCESS_NETWORK_STATE` | 加载地图瓦片、地点搜索、检查更新与下载安装包 |
| `ACCESS_MOCK_LOCATION` | 声明后系统才会在「选择模拟位置信息应用」中列出本应用（不是读取位置的权限） |
| `ACCESS_FINE_LOCATION`、`ACCESS_COARSE_LOCATION` | 在本机显示当前位置与启用模拟定位前台服务；不采集、不上传 |
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_LOCATION` | 模拟运行期间的前台服务与状态通知 |
| `POST_NOTIFICATIONS` | 显示模拟状态通知（Android 13+） |
| `SYSTEM_ALERT_WINDOW` | 悬浮摇杆与路线悬浮控制窗（可选） |
| `WAKE_LOCK` | 模拟期间保持运行 |
| `REQUEST_INSTALL_PACKAGES` | 应用内下载新版本安装包后拉起系统安装器 |

### 网络访问

| 目的 | 域名 |
| --- | --- |
| 高德底图瓦片 | `*.is.autonavi.com` |
| OpenStreetMap 底图瓦片 | `tile.openstreetmap.org` |
| 地点搜索 / 逆地理编码（Photon） | `photon.komoot.io` |
| 更新检查 / 下载新版本 | `raw.githubusercontent.com`、`api.github.com`、`github.com`、`cdn.jsdelivr.net`、`fastly.jsdelivr.net`、`gcore.jsdelivr.net` |

除上述请求外，应用不会向其他服务器发送数据，也不包含广告或统计组件。

## 动态更新

仓库里的 [`docs/update.json`](docs/update.json) 就是动态更新配置。客户端会**并发尝试以下多条线路**，任一条返回合法配置即采用并取消其余请求，适配国内网络：

```
https://raw.githubusercontent.com/yuyuyuyumin/qingying/main/docs/update.json          (Raw)
https://api.github.com/repos/yuyuyuyumin/qingying/contents/docs/update.json?ref=main  (API 原始内容)
https://github.com/yuyuyuyumin/qingying/raw/main/docs/update.json                     (网页直链)
https://fastly.jsdelivr.net/gh/yuyuyuyumin/qingying@main/docs/update.json             (jsDelivr Fastly)
https://gcore.jsdelivr.net/gh/yuyuyuyumin/qingying@main/docs/update.json              (jsDelivr Gcore)
```

```json
{
  "versionCode": 14,
  "versionName": "1.1.8",
  "apkUrl": "https://github.com/yuyuyuyumin/qingying/releases/download/v1.1.8/qingying-1.1.8.apk",
  "apkMirrors": [
    "https://cdn.jsdelivr.net/gh/yuyuyuyumin/qingying@main/releases/qingying-1.1.8.apk",
    "https://raw.githubusercontent.com/yuyuyuyumin/qingying/main/releases/qingying-1.1.8.apk"
  ],
  "notes": "· 更新说明第一行\n· 更新说明第二行",
  "force": false,
  "publishedAt": "2026-12-22"
}
```

| 字段 | 说明 |
| --- | --- |
| `versionCode` | 整数；大于当前安装包构建号时才会提示更新 |
| `versionName` | 新版本显示名称 |
| `apkUrl` | 新版本 APK 的下载直链（GitHub Releases 资产地址） |
| `apkMirrors` | 可选；备用下载线路数组，主线路失败时按顺序自动切换重试 |
| `apkMirrors` | 可选；备用下载线路数组，主线路失败时按顺序自动切换重试 |
| `notes` | 更新说明，在更新弹窗中展示，支持 `\n` 换行 |
| `force` | `true` 时不可跳过、不可点击外部或返回关闭 |
| `publishedAt` | 发布日期，供记录使用（客户端不强制校验） |

**发布一个新版本**

1. 修改源码版本号并构建（见 [构建](#构建)）；
2. 在 GitHub 仓库创建 Release（如 `v1.1.8`），上传构建产物 APK，命名为 `qingying-1.1.8.apk`；
3. 更新 `docs/update.json` 的 `versionCode`、`versionName`、`apkUrl`、`apkMirrors`、`notes` 并提交；
4. 已安装旧版本的用户下次打开应用（或手动点击「检查更新」）即可收到提示并更新。

> 更新下载与安装：使用系统 DownloadManager 下载到「下载」目录；主线路失败会自动切换 `apkMirrors` 备用线路重试。下载完成后自动拉起系统安装器；若未开启“安装未知应用”，会先跳到系统授权页，返回应用后自动继续安装。启动静默检查失败会在 12 秒后自动重试一次；手动「检查更新」会提示“正在检查”与失败原因。

## 捐赠页与你的赞赏码（隐私说明）

- 本仓库内置一张**微信赞赏码**（`res/drawable-nodpi/donate_qr.png`）：微信官方长期有效的静态码，默认展示昵称 / 头像而非实名，单笔限额以微信支付规则为准；界面截图只展示页面顶部说明，不包含赞赏码与个人支持记录。
- 想换成自己的：用你自己的微信赞赏码替换 `res/drawable-nodpi/donate_qr.png`（裁成干净的白色卡片区域），重新执行 `python3 build.py` 即可。删除该图片重新构建时，捐赠页会自动隐藏支付按钮，只保留说明与占位提示。
- 请自行判断并承担责任：
  - 不要把你带实名的个人收款码提交到公开仓库；提交前确认图片是不含实名的赞赏码；
  - 赞赏仅适合小额、自愿的个人赠与，不要用于经营性收款，也不要把个人赞赏写成“公开募捐”；感谢记录只保存在本机，无法核验是否实际到账；
  - 上架应用商店（Google Play 或国内商店）前，请按对应商店的支付政策处理捐赠入口：删除赞赏码的构建不会展示支付按钮。

## 构建

无需 Gradle / Android Studio，仅靠 Python 与 Android SDK 命令行工具即可打包：

```
aapt2 → javac → d8 → zipalign → apksigner
```

### 环境要求

- Python 3.8+
- JDK 17（设置 `JAVA_HOME`，或保证 `javac` 在 PATH）
- Android SDK：`platforms;android-35` 与 `build-tools;35.0.0`（设置 `ANDROID_HOME`；未设置时会尝试常见默认路径）

### 命令

```bash
python3 build.py
# 产物：build/qingying.apk
```

### 签名

- 默认在 `build/debug.keystore` 自动生成调试签名（别名 `qingying`，口令 `android`）；
- 可用环境变量自定义：`QINGYING_KEYSTORE`、`QINGYING_KS_PASS`、`QINGYING_KEY_ALIAS`；
- **请妥善保管发布密钥库**：后续版本必须使用同一签名，否则旧版本用户无法覆盖安装，只能卸载重装（会丢失本机数据）；
- GitHub Releases 上的安装包自 v1.1.0 起使用同一发布签名，v1.1.5-fix1 起开发构建也统一为此密钥：可覆盖安装、无需卸载旧版。请只从 Releases 下载安装包；Actions 产物每次使用临时调试密钥，仅用于验证编译。

### 持续集成

仓库自带 [`.github/workflows/android.yml`](.github/workflows/android.yml)：每次推送到 `main` 或手动触发时，自动安装 JDK 17 与 Android SDK 并构建 APK，作为 Artifact 上传。

## 项目结构

```
.
├── AndroidManifest.xml           # 清单：权限、Activity、前台服务
├── build.py                      # 无 Gradle 的跨平台打包脚本
├── make_icons.py                 # 矢量图标生成脚本
├── res/                          # 图标、主题、颜色、字符串资源
├── docs/
│   ├── update.json               # 动态更新配置
│   └── screenshots/              # 界面截图
├── src/dev/yingji/app/           # Java 源码（纯 Android 框架）
│   ├── MapView.java              # 自绘瓦片地图：平移 / 缩放 / 标记 / 折线 / 蓝点
│   ├── MockService.java          # 模拟定位前台服务（定点 / 路线 / 摇杆）
│   ├── RouteOverlay.java         # 路线悬浮控制窗
│   ├── JoystickOverlay.java      # 悬浮摇杆
│   ├── LocationTab.java          # 位置页
│   ├── RouteTab.java             # 路线列表
│   ├── RouteEditorActivity.java  # 路线编辑
│   ├── SavedTab.java             # 收藏与模拟记录
│   ├── SettingsTab.java          # 设置
│   ├── DonateActivity.java       # 捐赠开发者
│   ├── UpdateChecker.java        # 动态更新检查
│   └── Geo / Prefs / Storage / Net / Ui / ...
└── LICENSE                       # GNU GPL v3.0
```

## 常见问题

**Q：为什么其他应用里看到的位置还是真实的？**
确认已在「开发者选项 → 选择模拟位置信息应用」选中「轻盈」，并已授予定位权限；部分应用有自己的位置检测或缓存（例如微信等可能忽略模拟位置），重启目标应用后再试。

**Q：模拟时地图上的蓝色圆点去哪了？**
模拟运行期间会暂时隐藏真实位置蓝点，只显示模拟位置；停止模拟后蓝点恢复并继续跟随真实移动。

**Q：为什么没手动选点也能开始模拟？**
应用会自动定位到你的当前位置并选中它；也可以在地图上改选任意位置，或输入坐标。

**Q：为什么路线编辑时点地图没反应？**
路线正在模拟中时节点编辑会被锁定。暂停或停止模拟后即可继续编辑；要移动某个途经点，先点选该标记，再点地图目标位置。

**Q：为什么摇杆或路线悬浮窗没有出现？**
需要授予「悬浮窗权限」，并在设置中开启对应开关；路线悬浮窗只在你离开本应用、切到其他应用或桌面时显示。

**Q：地图是空白或搜索失败？**
底图可能受网络限制。可在「设置 → 地图底图」切换高德地图 / OpenStreetMap；地点搜索依赖 Photon 服务，请检查网络后重试，或直接输入“纬度, 经度”。

**Q：检查更新失败或没有提示？**
自动检查会**并发尝试 5 条线路**（GitHub Raw / API / 网页直链 / jsDelivr 双节点），并校验 `versionCode` 是否大于当前版本；仍失败时多为网络不可用，可在网络恢复后到「设置 → 关于 → 检查更新」重试（启动失败 12 秒也会自动重试一次）。

**Q：更新时提示“签名不一致 / 无法安装”？**
新旧版本使用了不同的签名密钥。自 v1.1.5-fix1 起全部构建与 Releases 统一签名；如果你之前装的是开发构建或更早来源，请卸载重装一次当前最新版（v1.1.8），之后即可直接覆盖更新。

**Q：支持哪些系统版本？**
当前版本面向 Android 10 及以上；不同品牌系统对后台与悬浮窗的限制不同，建议在系统设置中允许自启动或后台运行。

## 致谢与许可

- 本项目以 [GNU General Public License v3.0](LICENSE) 开源。
- 功能设计与模拟定位思路参考了 [影梭 VirtGO / GoGoGo](https://github.com/ZCShou/GoGoGo)（ZCShou，GPL-3.0），界面与代码为本项目独立重写。
- 地图瓦片：高德地图 / © OpenStreetMap contributors；地点搜索：[Photon](https://photon.komoot.io/)（OpenStreetMap 数据）。
- 感谢每一位愿意看到这里、支持一名学生开发者的人。

<div align="center">
  <sub>谢谢你，让轻盈变得更有意义。</sub>
</div>
