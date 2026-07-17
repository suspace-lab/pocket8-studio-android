# Pocket-8 Studio Android 测试报告

> 后续的 IDE UI/CodeMirror 升级已经修复了本文记录的横屏不可用、`.p8.txt`、Gradle 无单测、触控尺寸和多项编辑体验问题。最新结果见 [`IDE-UI-EDITOR-UPGRADE-2026-07-17.md`](IDE-UI-EDITOR-UPGRADE-2026-07-17.md)。本文保留为升级前基线。

- 测试日期：2026-07-17
- 测试版本：`0.1.0`（versionCode 1）
- 应用 ID：`com.pocket8.studio`
- 结论：**核心闭环适合继续内部 Alpha；不建议按当前状态判定为可发布版本。**

## 1. 摘要

本轮同时进行了构建、静态检查、数据转换测试、真机界面等价的模拟器手工测试，以及易用性和可访问性检查。

代码编辑、自动保存、运行、方向键输入、停止/重启、项目新建/复制、精灵绘制与撤销、Flags 修改、HTML 导出等主要路径可以工作。Debug APK 和 Release AAB 均成功生成，Lint 为 0 error。

发布前优先处理以下问题：

1. **横屏时代码编辑区几乎完全消失，无法正常编辑。**
2. **源码导出被 Android 保存为 `*.p8.txt`，而不是 `*.p8`。** 导出内容本身完整。
3. **Android 的 Gradle 单元测试为 `NO-SOURCE`，也没有 instrumentation/UI 测试。** 当前回归保障主要依赖手工测试和少量独立脚本。
4. **SFX 和 Music 编辑器没有试听/播放入口。** 数据可编辑，但音频创作无法形成即时反馈闭环。
5. **部分控件的可访问性状态不正确。** 例如 Flag 0 打开后，界面树仍报告 `checkable=false`、`checked=false`；运行界面的方向键、O/X 和暂停键也不是独立的可访问性节点。

## 2. 测试范围与环境

### 环境

- 模拟器：Pixel 10 AVD，Android 17，arm64，16 KB page size
- 屏幕：1080 × 2424，420 dpi；同时测试竖屏与横屏
- JDK：OpenJDK 17.0.19
- Gradle：8.13
- Node.js：26.4.0
- npm：11.17.0
- 应用配置：minSdk 26，targetSdk/compileSdk 36

模拟器以无窗口、无音频模式运行，因此本轮不能评价声音质量、延迟、音量焦点、蓝牙耳机或实体设备触感。为避免删除已有测试数据，没有执行 `pm clear`；测试了冷启动，但不等同于首次安装后的完全空白启动。

### 方法

- 自动化：Node/Java 数据往返测试、WASM 运行时验证、编辑器构建一致性验证、Gradle build/lint
- 手工功能：通过 ADB 安装、启动、点击、输入、旋转、截屏和读取 Android 可访问性界面树
- 易用性：检查信息架构、可发现性、反馈、触控尺寸、横竖屏适配、危险操作确认和编辑效率
- 可访问性：检查控件名称、选中/勾选状态、焦点和自绘运行控件的语义暴露情况；本轮未完整运行 TalkBack 手势流程

## 3. 自动化、构建与静态检查

| 项目 | 结果 | 证据/说明 |
| --- | --- | --- |
| Cart 核心数据往返 | 通过 | `node tests/cart-core.test.js`；Lua、Label、Flags、SFX、Music round-trip 全部通过 |
| `.p8.png` 资源解析 | 通过 | `P8ResourceSourceTest` 全部断言通过 |
| HTML/WASM 运行时 | 通过 | `node tools/html-export/verify-runtime.js`；真实 cart 加载并渲染 16384 个彩色像素 |
| CodeMirror 资源可复现 | 通过 | 重新打包 `editor-src` 后与 APK 内资源逐字节一致 |
| Android 构建 | 通过 | `testDebugUnitTest lintDebug assembleDebug bundleRelease`，109 tasks，BUILD SUCCESSFUL |
| Gradle 单元测试 | **缺失** | `testDebugUnitTest NO-SOURCE`；不是“测试通过”，而是没有可执行的 Gradle 单测 |
| Android instrumentation/UI 测试 | **缺失** | 未发现 `app/src/androidTest` 测试 |
| Lint | 通过但有警告 | 0 errors，2 warnings |
| Debug APK | 通过 | 约 9.0 MB，安装到模拟器成功 |
| Release AAB | 通过 | 约 5.7 MB |

Lint 的两个警告：

- Gradle 8.13 可升级到 8.14.5。
- minSdk 已为 26，`mipmap-anydpi-v26` 资源目录限定冗余。

构建过程中还出现大量 NDK `overriding recipe` / `ignoring old recipe` 警告，以及 Gradle 9 不兼容的 deprecated feature 提示。它们没有阻止本次产物生成，但会降低构建日志信噪比，并增加未来升级风险。

## 4. 手工功能测试

状态含义：通过表示本轮实际完成了结果验证；部分通过表示只覆盖了入口、保护流程或其中一种结果；未测表示受环境或风险限制没有完成。

| 场景 | 结果 | 本轮观察 |
| --- | --- | --- |
| 安装与冷启动 | 通过 | `installDebug` 成功；一次 `am start -W` 冷启动 TotalTime 为 883 ms，仅作单次参考 |
| 项目新建 | 通过 | 新建 `QA_Test_20260717` 成功，默认模板正常载入 |
| 项目重命名/自动保存 | 通过 | 编辑 Lua 后约 700 ms 回到 `saved`；强制停止再启动后项目和 `--qa` 修改仍存在 |
| 项目复制 | 通过 | 生成 `QA_Test_20260717 copy`，代码内容保留 |
| 项目删除 | 部分通过 | 删除前有二次确认并说明保留 recovery snapshot；本轮在确认框取消，未执行实际删除 |
| 恢复快照 | 部分通过 | 菜单和确认文案存在；未覆盖真正替换和恢复后的内容核对 |
| Code 编辑 | 竖屏通过 / 横屏失败 | 竖屏键盘弹出后当前行仍可见；横屏时代码区被压成约 5 px 高，只剩边框 |
| Run / Stop | 通过 | 默认 cart 能运行；Stop 可返回编辑器 |
| 方向键输入 | 通过 | 长按左键后运行中的圆形按预期向左移动 |
| Restart | 通过但反馈可改进 | 状态会回到初始位置；重启时短暂出现全黑帧，之后才恢复画面 |
| Sprite | 通过 | 选择颜色、绘制单像素、Undo 均正常 |
| Map | 部分通过 | 编辑器可打开，内存共享警告清晰；本轮未手工验证非空 tile 的绘制结果 |
| Flags | 通过 | Flag 0 可在 `0x00` 与 `0x01` 间切换；发现可访问性状态问题 |
| SFX | 部分通过 | 64 个 SFX 入口及 32 note 参数表可打开；未做声音验证，界面无试听入口 |
| Music | 部分通过 | Pattern、loop/stop、4 channel 配置可打开；未做声音验证，界面无试听入口 |
| Label | 部分通过 | 128 × 128 画布、工具和 32 色板可打开；本轮未进行落笔保存验证 |
| Import | 部分通过 | 能进入 Android DocumentsUI，支持文本、二进制和 PNG；本轮未重新选择文件完成一次新导入 |
| 已有资源型 PNG 项目运行 | 通过 | 已存在的资源型项目可运行并显示 `RESOURCE-ONLY PNG IMPORT` |
| PICO-8 source 导出 | **部分失败** | 内容完整并包含最新 `--qa` 修改，但系统实际保存为 `QA_Test_20260717-copy.p8.txt`（1202 bytes） |
| Playable HTML 导出 | 通过 | 实际生成 `QA_Test_20260717-copy.html`（964950 bytes），doctype/HTML 文件头正确；独立 WASM 验证脚本也通过 |
| Pocket-8 Pro 购买 | 部分通过 | 一次性购买说明与跳转确认框正常；本轮取消，未进行真实 Play 交易 |
| About & licenses | 通过 | 非官方/无关联声明清楚，第三方许可可查看，支持清理当前项目运行时数据 |

## 5. 易用性与可访问性问题

### P1：发布前应处理

#### P1-1 横屏代码编辑器不可用

横屏 2424 × 1080 时，顶部原生栏、项目栏、编辑器 tabs、代码 actions、quick keys 和底部导航同时占用高度，最终 `.code-wrap` 只剩约 5 px。横屏截图中代码完全不可见。

建议：

- 不要只用 `min-width: 700px` 判断“大屏”；增加高度条件，或为低高度横屏单独提供 compact layout。
- 横屏编辑代码时隐藏重复的底部导航或将项目栏折叠为一行。
- 允许 quick keys 收起，并保证代码区有最小可用高度（建议至少 240 dp）。
- 增加一条横屏 UI 回归测试，断言代码编辑器可见高度和可输入状态。

#### P1-2 `.p8` 导出扩展名错误

应用用 MIME `text/plain` 发起 `ACTION_CREATE_DOCUMENT`。当前 Android 17 DocumentsUI 自动追加 `.txt`，最终文件为 `*.p8.txt`。这会降低与 PICO-8、文件管理器和其他工具的互操作性。

建议：

- 源码导出改用不会追加 `.txt` 的 MIME（例如 `application/octet-stream`），并继续显式提供 `.p8` 文件名。
- 在 API 26、当前 target API 和主流厂商文件选择器上验证最终 display name，而不只验证传入的 `EXTRA_TITLE`。
- 添加导出后重新导入的端到端测试，断言文件名、Lua 和所有资源 section 保持一致。

#### P1-3 Android 自动化测试空缺

当前 Gradle 测试任务是 `NO-SOURCE`，核心路径没有平台级回归保护。独立 Node/Java 测试有价值，但没有覆盖 Activity 生命周期、SAF 文件名、WebView bridge、布局或触控。

建议优先补充：

- JVM：`ProjectStore` 的新建、重命名、复制、snapshot/restore、删除保护；`HtmlExporter` 编码和资源嵌入。
- instrumentation：新建 → 编辑 → 自动保存 → 强杀 → 恢复；Run → 输入 → Restart → Stop。
- SAF：`.p8` 和 `.html` 的文件名、内容、取消流程、错误提示及 4 MB 上限。
- UI：竖屏/横屏、键盘弹出、各资源 tab 可达、关键控件 48 dp、可访问性状态。

#### P1-4 音频编辑缺少试听闭环

SFX/Music 当前只有数值表单，没有 Play/Stop、单音试听、pattern 预听或播放位置。对声音编辑器而言，这是明显的效率和可理解性障碍。

建议先实现低成本版本：

- SFX：Play/Stop、当前 note 试听、循环区可视化、播放中的 note 高亮。
- Music：Play pattern/Stop、当前 channel mute/solo、播放进度高亮。
- 再逐步把密集数字表升级为 piano-roll/step sequencer，同时保留精确数值编辑。

#### P1-5 可访问性状态与运行控件语义不足

- Flag 0 视觉上打开并显示 `0x01` 后，可访问性树仍报告 `checkable=false`、`checked=false`。
- 当前 tab 只改变 CSS class，可访问性树中的 `selected` 仍为 false。
- 运行时方向键、O、X、暂停键全部绘制在同一个自定义 View 中，没有独立 label、role、state 或可聚焦节点。

建议：

- tabs 使用正确的 tab/tablist 语义、`aria-selected` 和可预测的焦点移动。
- 对 checkbox 验证 TalkBack 实际播报；必要时补 `aria-checked`/`role`，或改用原生可访问组件。
- 为 RuntimeView 实现虚拟辅助节点，或提供屏幕外/原生辅助按钮，使方向、O、X、暂停可被 TalkBack、Switch Access 和键盘触发。
- 用 Accessibility Scanner 和 TalkBack 完成一轮真实手势测试。

### P2：下一轮体验优化

#### 导航和信息密度

- 竖屏资源 tabs 需要横向滚动，Label 默认不可见，也没有渐隐、滚动提示或“更多”入口。
- 底部 Code/Sprite/Map/Run 与顶部资源 tabs、顶部 Run 重复，消耗了关键编辑高度。
- quick keys 也依赖横向滚动，后半部分按键完全离屏。

建议将底部导航定义为真正的一级任务，资源编辑器放入清晰的 More/工具网格；或取消重复导航，在横向列表两侧增加滚动提示和当前页状态。

#### 触控尺寸

模拟器 420 dpi 下，多数 Web 控件可访问性边界约 102–107 px，即约 39–41 dp，低于 Android 常用的 48 dp 触控目标。原生顶部按钮约为 48 dp。

建议把资源 tabs、quick keys、色板和 note 表单的最小点击区域统一到 48 dp；视觉元素可更小，但点击热区不要缩小。

#### 项目管理与弹窗

- 顶部项目名在原生栏中会被截断；WebView 中又同时显示项目下拉框和可编辑项目名，信息重复。
- 新建项目弹窗不会自动选中 `Untitled`，用户必须手动点入并删除。
- Web 原生弹窗使用亮色主题，与应用暗色界面割裂。
- 删除/购买确认按钮只显示 `OK`；Delete 也没有危险色。
- Project 菜单把 `Project…` 作为一个已选中的 radio 项显示；Restore 没有展示 snapshot 时间或摘要。

建议使用应用内 Material dialog：新建时自动聚焦并全选默认名；确认按钮写成明确动作（Delete、Continue to Google Play、Restore），危险动作使用红色；恢复项显示 snapshot 时间。

#### 编辑器滚动和遮挡

Sprite 向下滚动后，内容会滑到固定项目栏/tabs 下方；底部导航也会遮住色板或 Music 第四个 channel。测试中发生过一次原本想点 Undo、实际命中下方 sprite slot 的误触风险。

建议给滚动容器加入与 sticky header/bottom bar 匹配的安全 padding，并做触控坐标回归；让关键工具栏固定在编辑器内部，而不是让内容从其下方穿过。

#### 运行反馈

Run/Restart 有短暂黑屏，但没有 loading、disabled 或进度状态。建议保留上一帧并显示轻量 “Starting…”/“Restarting…”；运行按钮在启动阶段暂时禁用，避免重复触发。

#### Import/Export 说明

Import 直接进入系统文件选择器，用户在进入前看不到支持的 `.p8`、`.p8.png` 和大小限制。建议按钮文案或过渡页明确格式，错误提示给出文件名、原因和恢复建议。

### P3：可排入后续

- About 页面第三方 notices 是很长的等宽文本和嵌套滚动；建议改为依赖列表、可折叠条目和可点击链接。
- 当前只有英文资源目录。若计划面向中文用户，建议补 `values-zh-rCN`，至少覆盖项目操作、导入导出、错误和购买文案。
- 清理 Gradle/NDK 警告，避免真正的 native 构建问题被重复日志淹没。

## 6. 建议的修复顺序与验收标准

### 第一批：阻断项

1. 修复横屏布局；横屏下代码区可见高度至少 240 dp，可输入、滚动，键盘弹出后仍能看到光标。
2. 修复 `.p8.txt`；在 Android 26、一个当前系统版本和至少一个厂商系统上，最终文件名严格以 `.p8` 结尾。
3. 建立最小 Android 测试基线，确保 Gradle 测试不再是 `NO-SOURCE`。

### 第二批：核心创作体验

1. SFX/Music 增加试听、停止和播放位置反馈。
2. 修复 checkbox/tab/runtime controls 的可访问性语义，并通过 TalkBack 核查。
3. 统一 48 dp 触控区域，处理 sticky header/bottom nav 的遮挡和误触。

### 第三批：完成度

1. 精简重复导航和项目栏，改善长项目名。
2. 统一暗色 Material dialog 和明确动作文案。
3. 补齐首次安装、多设备、API 26–36、实体设备音频、后台/进程回收、购买成功/失败/恢复购买测试。

## 7. 本轮未覆盖与风险

- 没有实体手机、平板或折叠屏结果。
- 没有音频输出环境，因此未验证声音正确性、延迟、AudioFocus 和后台行为。
- 没有执行真实 Google Play 购买、退款、恢复购买或离线授权。
- 没有完整 TalkBack 操作，只做了界面树和语义抽查。
- 没有执行实际项目删除，也没有验证 snapshot 真正恢复后的内容。
- Import 只验证到系统选择器；没有在本轮重新选取文件完成一次新的导入。
- 导出的 HTML 已验证文件生成和运行时工具链，但没有在外部移动浏览器中打开本轮导出的具体文件。
- 性能数据只有一次冷启动样本，不构成性能基准。

因此，当前结论适用于“核心功能可继续 Alpha 迭代”，不应解读为兼容性、无障碍、支付或商店发布验收完成。
