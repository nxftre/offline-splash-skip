# 离线跳广告（OfflineSplashSkip）

一个**纯本地运行**的 Android 工程：通过无障碍服务识别应用启动封面广告上的“跳过 / 关闭 / Skip Ad”控件，**发现即点**（不等待读秒结束）。所有规则、日志与设置均保存在应用私有目录；**不声明任何权限，不发起任何联网请求，不含第三方 SDK**。

> 适用范围：仅用于个人设备上提升自己使用应用的效率。请遵守目标应用的服务条款，不要用于绕过付费、篡改应用逻辑或任何自动化牟利场景。

---

## 1. 功能与边界

| 能力 | 实现 |
|---|---|
| 常见应用封面广告识别 | 内置应用规则 + 通用回退规则 + 本机应用规则快照（当前 194 条；可在手机上重新同步），按文本 / 内容描述 / 控件 ID / 类名 / 区域匹配 |
| 发现即点 | 识别到跳过/关闭控件后**立即点击**；倒计时只作为广告的正向信号，不再阻断点击。设置中可关闭该模式回到等待读秒 |
| 误触防护 | 控件尺寸/面积上限、区域约束、排除系统栏、屏蔽词（下载/支付/开通/领取等）、可点击性校验、全局点击间隔、单次会话点击上限 |
| 识别失败回退 | 应用规则 → 通用规则 → 失败选择器降级 → 延迟复检 → 连续失败熔断 45 秒；点击后校验页面是否变化 |
| 规则维护 | 应用内新增/编辑/停用/删除，JSON 本地导入导出，一键恢复内置规则，一键只读同步本机应用 |
| 本地数据 | 资产 `assets/rules/builtin_rules.json` 与 `assets/rules/device_rules.json`；用户规则 `filesDir/rules/user_rules.json`；日志 `filesDir/logs/skip.log` |
| 网络 | Manifest 无 `<uses-permission>`；源码无网络 API；无 WebView；无第三方依赖 |

无障碍服务声明中的 `android.permission.BIND_ACCESSIBILITY_SERVICE` 是系统绑定服务时由系统校验的权限，**不是应用主动申请的权限**，也不会弹出授权对话框；用户需要在系统“无障碍”设置里手动开启本服务。

---

## 2. 工程结构

```
offline-splash-skip/
├── settings.gradle / build.gradle / gradle.properties
├── gradle/wrapper/gradle-wrapper.properties
├── app/
│   ├── build.gradle                     # compileSdk 34 / minSdk 24 / Java 17
│   ├── src/main/AndroidManifest.xml     # 零 uses-permission
│   ├── src/main/assets/rules/builtin_rules.json   # 内置通用特征库（27 条）
│   ├── src/main/assets/rules/device_rules.json    # 本机应用规则快照（当前 194 条）
│   ├── src/main/res/xml/accessibility_service_config.xml
│   ├── src/main/java/com/offlineadskip/app/
│   │   ├── MainActivity.java            # 控制台：状态/设置/规则/日志/同步本机应用
│   │   ├── DeviceAppScanner.java        # 只读扫描用户应用及可启动系统应用，生成 dev_ 规则
│   │   ├── DemoSplashActivity.java      # 本地自检模拟封面广告
│   │   ├── core/
│   │   │   ├── RuleParser.java          # JSON 解析/序列化/规则构造
│   │   │   ├── RuleRepository.java      # 内置 + 用户规则合并与原子写入
│   │   │   ├── RuleEngine.java          # 决策：匹配/门控/打分/回退（纯 Java）
│   │   │   ├── SafetyGuard.java         # 误触防护（纯 Java）
│   │   │   ├── CountdownParser.java     # 倒计时解析（纯 Java）
│   │   │   ├── NodeSnapshot.java        # 节点快照，引擎与 Android 解耦
│   │   │   ├── NodeInspector.java       # AccessibilityNodeInfo → 快照
│   │   │   ├── SessionState.java        # 会话、失败选择器、熔断
│   │   │   ├── EngineOptions.java / AppPreferences.java / LocalLogger.java
│   │   │   └── Globals.java / SkipRule.java / Selector.java / RuleSet.java / Candidate.java / Decision.java
│   │   ├── service/AdSkipAccessibilityService.java
│   │   └── util/StringUtil.java / util/JsonUtil.java
│   └── src/test/java/com/offlineadskip/app/core/  # 5 个 JVM 单元测试类
├── scripts/scan_device_apps.py          # adb 只读扫描用户应用和可启动系统应用，生成 device_rules.json
└── scripts/validate_offline.sh
```

---

## 3. 编译与安装

环境：Android Studio（或命令行 Gradle 8.7）、Android SDK Platform 34、JDK 17。

1. 用 Android Studio 打开 `offline-splash-skip/` 目录，等待 Gradle 同步。
2. 首次命令行构建需要先生成 wrapper（工程已包含 `gradle-wrapper.properties`）：
   ```bash
   gradle wrapper --gradle-version 8.7
   ./gradlew assembleDebug
   ```
3. 输出：`app/build/outputs/apk/debug/app-debug.apk`。
4. 安装到设备：`adb install -r app-debug.apk`。
5. 打开应用 → 点击“前往无障碍设置” → 找到“离线封面广告跳过服务”并开启。
6. 回到应用，确认“无障碍服务：已开启”。

> 构建阶段 Gradle/AGP 依赖下载属于开发机行为；**安装后的应用运行时不联网**。

---

## 4. 本地数据格式（`schemaVersion: 1`）

```json
{
  "schemaVersion": 1,
  "globals": {
    "blockTextPatterns": ["支付", "立即下载", "开通"],
    "maxWidthRatio": 0.55,
    "maxHeightRatio": 0.30,
    "maxAreaRatio": 0.10,
    "minIntervalMs": 700
  },
  "rules": [
    {
      "id": "my_app",
      "name": "我的应用",
      "enabled": true,
      "priority": 120,
      "packages": ["com.example.myapp"],
      "activities": [],
      "minDwellMs": 0,
      "maxClicks": 2,
      "generic": false,
      "selectors": [
        {
          "id": "skip-text",
          "textPatterns": ["^\\s*跳过(\\s*\\d+\\s*[sS秒])?\\s*$"],
          "descPatterns": ["跳过", "skip"],
          "resourceIdPatterns": ["btn_skip"],
          "classPatterns": ["android.widget.TextView"],
          "regions": ["TOP_RIGHT"],
          "maxWidthRatio": 0.45,
          "maxHeightRatio": 0.22,
          "score": 100
        }
      ]
    }
  ]
}
```

要点：

- 正则为 Java `Pattern` 语法，统一忽略大小写；文本 / 内容描述 / 控件 ID 三类特征为 OR（任一命中即可，适配只有文本没有描述或资源 ID 的按钮），类名是附加过滤条件（AND）；只配置类名时按类名匹配。空数组表示不参与判断。`packages` 支持 `*` 通配符；`generic: true` 的规则受“启用通用回退”开关控制。
- `regions` 可取 `ANY / TOP_RIGHT / TOP_LEFT / BOTTOM_RIGHT / BOTTOM_LEFT / CENTER`，按控件中心点归一化坐标判定。
- `globals` 是安全底线，**用户规则不能放宽**；导入 JSON 时只导入 `rules`，安全参数仍取内置值。
- 同 `id` 的用户规则完整覆盖内置规则，因此停用内置规则会生成一条 `enabled:false` 的覆盖项，点“恢复内置”即可还原。
- `device_rules.json` 由 `scripts/scan_device_apps.py` 通过 adb 只读扫描生成，覆盖用户安装应用及可启动系统应用；规则只按包名匹配，不限制 Activity，避免启动广告由独立 Splash Activity 展示时漏跳。应用内“同步本机应用”会刷新可见应用并覆盖旧 `dev_` 规则，不触碰手工规则。
- 导出文件包含合并后的全部规则，导入后在应用内可见、可继续编辑。

---

## 5. 验证方式

### 5.1 静态校验（不需要 Android 设备）

```bash
bash scripts/validate_offline.sh
```

检查项：内置 JSON 可解析且含通用规则；Manifest 无 `uses-permission`；主源码无 `java.net` / `HttpURLConnection` / `OkHttp` / `Socket` / `URL` / `WebView` / 网络与硬件管理器 API；无硬编码 URL。若本机有 Java 和 gradlew，还会执行 JVM 单元测试。

### 5.2 JVM 单元测试

```bash
./gradlew test
```

覆盖：倒计时解析（中文/英文/时钟格式）、通配符与正则、尺寸/区域/屏蔽词防护、**倒计时未结束时也立即点击**、关闭发现即点后的驻留门控、失败选择器回退、通用规则开关、失败熔断、JSON 解析与序列化往返。核心引擎不依赖 Android 类，测试在普通 JVM 上运行。

### 5.3 应用内自检（无需第三方 App）

1. 开启无障碍服务后，在主界面点“运行离线自检演示”。
2. 页面显示 8 秒倒计时，右上角按钮依次为“跳过 8s → 跳过 7s → … → 跳过广告”。
3. 预期：倒计时**仍在走动时**（例如剩余 6s）服务就自动点击，弹出“已收到跳过点击”并返回，证明“发现即点”生效。
4. 底部“立即下载”按钮含屏蔽词，预期服务**不会**自动点击它。

### 5.4 实机验证

1. 打开任一内置规则中的应用（如抖音、微博、腾讯视频），停留在启动封面。
2. 观察应用内“本地运行日志”：应出现 `已点击跳过 pkg=... rule=... selector=...`，随后出现 `跳过成功：页面已切换` 或 `跳过控件已消失`。
3. 若出现“点击后控件仍在，判定本次识别失败并尝试回退”，引擎会尝试同规则的其它选择器或通用规则；连续失败会进入 45 秒安全暂停。
4. 日志文件：`/data/data/com.offlineadskip.app/files/logs/skip.log`（仅调试日志开关打开时记录详细决策）。

可用 adb 导出界面层级辅助维护规则（不涉及网络）：

```bash
adb shell uiautomator dump /sdcard/window.xml
adb pull /sdcard/window.xml .
```

从 `resource-id` / `text` / `content-desc` / `bounds` 中取值，在应用内“新增规则”中填入即可。

### 5.5 离线确认

```bash
adb shell dumpsys package com.offlineadskip.app | grep -A5 "requested permissions"
# 预期：没有 requested permissions 条目（BIND_ACCESSIBILITY_SERVICE 由系统绑定侧校验）

adb shell cmd package list packages | grep offlineadskip
```

---

## 6. 实机验证结果（2026-12-11）

- 设备：小米 2210132C（MIUI，Android 14）。
- 应用扫描：通过 adb 只读枚举出 **194 个第三方应用**（排除本应用），为每个应用生成一条 `dev_` 规则并内置到 `device_rules.json`；与 27 条内置规则合并后共 **221 条本地规则**。重复扫描运行 `python scripts/scan_device_apps.py` 即可。
- 编译：JDK 17 + Gradle 8.7 + Android SDK 34；`assembleDebug` 与 `test` 均成功，24 项 JVM 单元测试（debug/release 两套变体共 48 个用例）全部通过，0 失败。
- 安装：MIUI 拦截 `adb install`，最终通过 `Download/offline-splash-skip-v9.apk` 手动确认安装；已安装 APK 的 MD5 与构建产物一致（`aece6c9e81a7c2a938cac2a6b2f9ca7d`）。
- 无障碍服务：已开启并成功绑定。
- **发现即点验证**：启动 8 秒倒计时演示页后，服务在启动数秒内（倒计时仍在走动）即记录 `决策 CLICK：命中 generic/generic-skip-text` → `已点击跳过` → `跳过成功：页面已切换`，演示页自动关闭；不再等待读秒结束。误触按钮“立即下载”未被点击。
- **微博启动广告验证（v10）**：冷启动微博后日志出现 `进入应用 pkg=com.sina.weibo` → `决策 CLICK：命中 weibo/skip-text` → `已点击跳过 pkg=com.sina.weibo` → `跳过成功：跳过控件已消失`。根因：微博跳过按钮仅为文本“跳过”（无数字/秒、无 content-desc、无 resource-id），旧规则要求“跳过 + 数字 + 秒”故不匹配；v10 扩展了文本形态并放宽区域后修复。
- **微博二次回归（v11）**：用户反馈“微博还是未跳过”。用 `uiautomator dump` 抓取真实开屏层级发现：微博新广告的“跳过”是 `android.widget.TextView`，`clickable=false`，且自身到根节点的整条祖先链均不可点击、无 resource-id/desc。默认严格模式的安全检查把不可点击控件拦下，`ACTION_CLICK` 也不被接受。v11 两处修复：① `SafetyGuard.isClickableEnough` 对“跳过/跳过广告/关闭广告/skip”等强文本（或 id 含 skip/jump/close_ad）放宽可点击性要求，保留尺寸/区域/屏蔽词等其余防护；② `AdSkipAccessibilityService.performSkip` 在节点自身与祖先的 `ACTION_CLICK` 都不被接受时，用 `dispatchGesture` 在跳过按钮中心坐标点击（API 24+，无需额外权限）。修复后两次独立冷启动微博均记录 `决策 CLICK：命中 weibo/skip-text` → `ACTION_CLICK 未接受，已改用坐标点击` → `已点击跳过` → `跳过成功：跳过控件已消失`。当前 APK MD5 前缀 `438c193ff21bdf4`。注：抓取界面层级时 `uiautomator` 会短暂占用无障碍通道，可能让服务重连、干扰点击后校验，验证时不要在冷启动后立刻 dump。
- **滑动流畅度优化（v10）**：`TYPE_WINDOW_CONTENT_CHANGED` 节流提升至 450ms；无疑似跳过控件时不进入规则引擎、不写日志；设置改为 10 秒缓存读取；节点采集仅对疑似跳过控件遍历父子层级；规则按包名预过滤后再排序；系统/桌面包直接忽略。
- 为便于 adb 自检，`DemoSplashActivity` 设为 `android:exported="true"`；可用 `adb shell am start -n com.offlineadskip.app/.DemoSplashActivity` 直接触发。它只是本地模拟页面，不接收外部数据。

## 7. 已知限制

- 应用版本更新会改动包名、控件 ID 或文案，内置规则可能失效；此时用自检页或 UI 层级定位后编辑规则即可，无需联网更新。
- 部分应用使用自绘画布 / Flutter / WebView 渲染广告，无障碍树中没有可识别的跳过控件，本方案不会盲点坐标。
- 规则按“宁可漏跳、不可误触”设计：屏蔽词命中、尺寸过大、区域不符时一律不点击；“发现即点”只取消等待，不取消这些防护。
- Android 11+ 的包可见性限制会影响应用内扫描。Manifest 仅声明查询有启动入口的应用，不申请 `QUERY_ALL_PACKAGES`；adb 扫描仍可生成当前设备的完整规则快照。设备规则以包名匹配，不把启动 Activity 当成广告 Activity。
- 部分启动广告（如微博）的跳过控件只有纯文本、没有描述和资源 ID，且自身不可点击；本方案通过文本正则 + 可点击祖先链匹配，若目标应用完全用自绘画布渲染则仍无法识别。
- 本工程不包含任何自动更新、统计上报、远程配置或广告 SDK。
