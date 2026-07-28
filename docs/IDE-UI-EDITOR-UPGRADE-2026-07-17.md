# Pixtridge：IDE UI 与编辑体验升级报告

- 完成日期：2026-07-17
- 应用 ID：`com.pixtridge.studio`
- 测试设备：Pixel 10 AVD，Android 17，1080 × 2424，420 dpi
- 结论：**本次 UI、CodeMirror 和原生通信升级已完成，Debug 构建、Lint、逻辑测试和模拟器核心流程均通过；原有 FAKE-08 运行能力保留。**

## 1. 当前项目架构总结

### Android UI

项目没有使用 Compose，也没有 XML 页面布局，而是使用 Java 代码创建原生 View。此次继续沿用该架构，没有为视觉改造强行迁移 UI 技术。

升级后的职责划分如下：

- Android 原生层：应用结构、Top App Bar、模式导航、文件标签、状态栏、QuickTools、Problems 面板、项目管理、导入导出、保存状态与运行模式切换。
- WebView：CodeMirror 6 文本编辑，以及项目已有的 Sprite、Map、Flags、SFX、Music、Label 资源编辑器。
- 原生运行时：`NativeRuntime` + `RuntimeView` 承载 FAKE-08/libretro；运行游戏不依赖 CodeMirror，也没有改造成网页模拟器。
- 本地存储：`ProjectStore` 继续负责 JSON 项目、原子自动保存、恢复快照、复制和删除保护。

### CodeMirror 与 WebView

- CodeMirror 版本：6.43.6，离线打包进 APK。
- 编辑器只在页面初始化时创建一次 `EditorView`；普通状态更新、模式切换和面板开关不会重建编辑器。
- CodeMirror 主题、语言逻辑、桥接协议和 Android UI 已拆分。
- 软键盘由 Window Insets 驱动布局收缩；CodeMirror 获得实际可视底部 inset，并在选择变化时保持光标可见。

### PICO-8 运行链路

`Run` 仍执行以下链路：

1. WebView 将当前 Cart 结构化内容交给 Android。
2. Android 将 Cart 交给现有 `NativeRuntime`。
3. FAKE-08/libretro 在原生 `RuntimeView` 中运行。
4. `Stop` 返回原编辑器实例和原编辑状态。

本轮模拟器实测 Run/Stop 可达，原生方向、O、X 和暂停控制器正常显示。测试 Cart 使用了 `_drw` 而不是 `_draw`，因此运行画布为空；这属于测试 Cart 内容，不是运行链路或界面黑屏故障。

## 2. 主要改动

### 原生 IDE 框架

- 建立深黑、炭灰和低饱和靛蓝的统一设计 token；颜色、圆角、间距和最小触控尺寸集中定义。
- 新增原生 Top App Bar：返回、Cart 名、Saved/Unsaved/Saving 状态、Run/Stop/进度和更多菜单。
- 新增横向滚动的 Code、Sprite、Map、SFX、Music 胶囊模式导航。
- Code 页面新增真实 `main.lua` 标签和可扩展的加号入口；没有伪造不存在的多文件。
- 新增圆角状态栏、两行 QuickTools 和可拖动/折叠/关闭的 Problems 面板。
- 高度低于 480 dp 时启用紧凑编辑布局：Top App Bar、模式栏和状态栏缩高，Code 页隐藏单文件标签栏，QuickTools 压缩为一行。
- 手机使用底部 Problems Sheet；宽度达到 840 dp 且高度足够时改为右侧浮动面板，不重建 CodeMirror。
- 保留并重新着色现有 Sprite/Map/Flags/SFX/Music/Label 页面；Sprite 仍直接编辑 Cart 资源。

### CodeMirror 6

未使用不可配置的 `basicSetup` 作为最终方案，而是显式组装以下扩展：

- 行号和 fold gutter
- 当前行、当前 gutter 行高亮
- 特殊字符、选择区和 drop cursor 绘制
- history、Undo、Redo
- 括号匹配和自动闭合
- Lua 自动缩进和语法解析
- 自定义 syntax highlighting
- selection match highlighting
- 搜索/替换面板
- autocompletion
- hover tooltip
- diagnostics decoration 和 lint gutter
- 手机与物理键盘 keymap

编辑器主题使用 `#0B0E14` 附近的背景、弱当前行、低透明度靛蓝选区、柔和光标以及红/黄问题标记。补全面板使用至少 44 px 的触控行，限制高度并可滚动。

### PICO-8 本地语言能力

新增 `Pico8LanguageService`，接口包含：

- `getCompletions`
- `getDiagnostics`
- `getHoverInfo`
- `getFunctionSignature`
- `indexDocumentSymbols`

当前补全来源包括：

- 常用 PICO-8 API，例如 `spr`、`sspr`、`map`、`btn`、`cls`、`pal`、`print`、`sfx`、`music`、`rnd`、`flr`、`add`、`del`、`all` 和 `foreach`。
- `_init`、`_update`、`_update60`、`_draw` 生命周期函数。
- 当前文档的函数和 `local` 变量。
- 常用代码片段。

API 项包含类型、签名、简短说明、参数信息和带括号的插入文本。模拟器输入 `spr` 后实测出现补全与文档提示；按 Enter 后插入 `spr(n, x, y)` 并选中参数区。

### Diagnostics 与 Problems

基础 diagnostics 当前覆盖：

- 未闭合字符串
- 不匹配或缺失的括号
- 未闭合的 `function`、`if`、`for`、`while` 和 `do` block
- 同一作用域中明显的重复 `local` 声明
- 保守的无法识别变量警告
- PICO-8 token 使用预警

规则优先避免误报，不把无法可靠判定的风格问题当成错误。问题会同时显示为编辑器 decoration、lint gutter 标记、状态栏计数和 Problems 项。点击问题项会调用 `scrollToLine(line, column)`；实测未闭合括号问题从面板跳转到 `Ln 3, Col 1`，随后撤销恢复到 0 problems 空状态。

### QuickTools

QuickTools 支持：

- Tab/缩进
- Undo/Redo，并与 CodeMirror history 深度同步
- `()`、`[]`、`{}` 包裹选择；无选择时插入成对字符并把光标放在中间
- `=`、`,`、`.`、`:`
- `_init`、`_update`、`_draw` 和 `end` 片段
- Problems 快捷入口和横屏 Find

按钮不可获得编辑焦点；点击后显式恢复 CodeMirror 焦点。模拟器实测点击 `()` 后字符插入正确，Gboard 保持打开，Undo 可恢复。

## 3. Android 与 CodeMirror 通信

Android 不再到处拼接零散 JavaScript 字符串。`EditorWebView` 统一发送结构化请求，Web 端通过 `window.pixtridgeIde.receive(request)` 分发并校验命令。

Android → CodeMirror/资源编辑器：

- `setDocument(text)`
- `getDocument()`
- `insertText(text)`
- `insertSnippet(text, cursorOffset)`
- `wrapSelection(prefix, suffix)`
- `indent()`
- `undo()` / `redo()`
- `focusEditor()`
- `scrollToLine(line, column)`
- `setDiagnostics(items)`
- `requestEditorState()`
- `setViewportInset(bottom)`
- `setMode(mode)`

CodeMirror/Web → Android：

- `documentChanged`
- `selectionChanged`
- `focusChanged`
- `diagnosticsChanged`
- `tokenStatsChanged`
- `completionVisibilityChanged`
- `editorReady`
- `saveStateChanged`
- `runRequested`

消息是带 `type`、`requestId` 和 `payload` 的 JSON。Android 对允许的事件类型、消息长度和 JSON 类型做检查；Web 端对未知命令返回结构化错误。文档变更高频事件经 debounce 后通知原生层，普通光标变化不会传输完整 Cart。

## 4. 状态、键盘和响应式处理

- Manifest 使用 `adjustResize`，根布局再使用 `WindowInsets.Type.ime()` 与 system bars 处理 Android edge-to-edge 行为。
- 软键盘打开时 QuickTools 自动压缩为一行，并保持在键盘上方。
- `EditorWebView.onCreateInputConnection()` 关闭自动纠错、自动大写和全屏提取模式；Gboard 实测不再显示单词建议栏。
- 页面模式切换保留同一个 CodeMirror 实例。实测光标从 `Ln 12, Col 8` 切到 Sprite 再回 Code 后位置不变。
- 竖屏、横屏和 Window Insets 改变不会清空文档。
- Sprite 竖屏使用 2 列颜色面板，并按剩余宽度计算像素画布，避免最右列越界；Sprite bank 有意保留横向滚动。
- token 数是本地近似计数，因此 UI 用 `~` 标记；当前没有可靠 compressed percentage 时不显示假数据。

## 5. 修改和新增的主要文件

### Android

- `app/src/main/java/com/pixtridge/studio/MainActivity.java`
- `app/src/main/java/com/pixtridge/studio/IdeTheme.java`
- `app/src/main/java/com/pixtridge/studio/ModeTabBar.java`
- `app/src/main/java/com/pixtridge/studio/EditorChromeLayout.java`
- `app/src/main/java/com/pixtridge/studio/EditorWebView.java`
- `app/src/main/java/com/pixtridge/studio/EditorMessage.java`
- `app/src/main/java/com/pixtridge/studio/EditorProblem.java`
- `app/src/main/java/com/pixtridge/studio/EditorSessionState.java`
- `app/src/main/java/com/pixtridge/studio/EditorStatusBar.java`
- `app/src/main/java/com/pixtridge/studio/QuickToolsBar.java`
- `app/src/main/java/com/pixtridge/studio/QuickToolEdit.java`
- `app/src/main/java/com/pixtridge/studio/ProblemsPanel.java`
- `app/src/main/java/com/pixtridge/studio/RuntimeView.java`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/res/values/styles.xml`
- `app/src/main/res/values/strings.xml`
- `app/build.gradle`
- `gradle/wrapper/gradle-wrapper.properties`

### 编辑器与资源页面

- `editor-src/index.js`
- `editor-src/editor-logic.mjs`
- `editor-src/pico8-language-service.mjs`
- `app/src/main/assets/editor/index.html`
- `app/src/main/assets/editor/app.js`
- `app/src/main/assets/editor/styles.css`
- `app/src/main/assets/editor/codemirror.js`
- `package.json`
- `package-lock.json`

### 测试

- `tests/editor-logic.test.mjs`
- `app/src/test/java/com/pixtridge/studio/QuickToolEditTest.java`
- `app/src/test/java/com/pixtridge/studio/EditorSessionStateTest.java`
- `app/src/test/java/com/pixtridge/studio/EditorProblemTest.java`
- `app/src/test/java/com/pixtridge/studio/EditorChromeLayoutTest.java`
- `app/src/androidTest/java/com/pixtridge/studio/MainActivitySmokeTest.java`

## 6. 自动化测试结果

最终回归命令和结果：

| 命令 | 结果 | 覆盖内容 |
| --- | --- | --- |
| `npm run build:editor` | 通过 | CodeMirror 离线 bundle，约 410 KB |
| `npm run test:editor` | 通过 | API 补全、文档符号、包裹、diagnostics、位置、token 和 JS bridge |
| `node tests/cart-core.test.js` | 通过 | Lua、Label、Flags、SFX、Music round-trip |
| `./gradlew testDebugUnitTest` | 通过，15/15 | QuickTools、页面状态、Problem JSON/位置转换、紧凑布局断点 |
| `./gradlew assembleDebug` | 通过 | Debug APK 和两种 ABI 的 FAKE-08 native 库 |
| `./gradlew lintDebug` | 通过 | 0 error，0 warning；原有 32 条 Lint 问题已清零 |
| `./gradlew connectedDebugAndroidTest` | 通过，1/1 | Activity 启动、Code→Sprite→Code 切换、Problems 入口 |
| `android run --device=emulator-5554 --apks=…` | 通过 | 安装并启动到 Pixel 10 Android 17 模拟器 |

需求中的纯逻辑测试对应关系：

- PICO-8 API 补全匹配：已覆盖。
- 当前文档函数和变量提取：已覆盖。
- 括号包裹选区：JS 和 Java 两侧均覆盖。
- QuickTools 插入文本：已覆盖并手工验证。
- diagnostics 到编辑器位置：已覆盖。
- token 统计：已覆盖。
- 页面状态恢复：`EditorSessionStateTest` + 横竖屏/模式切换手工验证。
- bridge 消息解析：JS 和 Java 两侧均覆盖。
- 未保存状态：模拟器输入、自动保存并恢复 Saved 已验证。
- Problem 跳转：位置转换单测 + 模拟器点击跳转已验证。

## 7. 模拟器功能与易用性测试

### 通过项

- 深色主题、原生安全区、圆角控件和低饱和靛蓝强调色。
- 竖屏 Code 编辑、滚动、光标、保存状态、软键盘避让。
- 软键盘打开时状态栏与 QuickTools 可见，且不会因点击工具丢失编辑焦点。
- PICO-8 API 自动补全、触控列表、Enter 接受和参数插入。
- 错误 gutter、状态计数、Problems 展开/折叠/关闭、空状态和点击跳转。
- Code/Sprite 往返后光标与滚动状态保留。
- Sprite 真实资源编辑页面、PICO-8 调色板、工具区和横向 Sprite bank。
- 手机横屏布局可编辑；状态、QuickTools 和 CodeMirror 均可见。
- 横屏 CodeMirror 实测 bounds 从 `[0,584][2424,759]`（175 px）增至 `[0,410][2424,791]`（381 px），由约 3 行提升到 6 行完整并露出第 7 行。
- Run/Stop 进入和退出原生 FAKE-08 运行时。
- 主要原生图标按钮有 content description；关键触控目标不低于约 44 dp。
- `adb logcat -b crash -d` 为空，本轮未发现崩溃。

### 测试中发现并已修复

1. Android 15+ edge-to-edge 下只依赖 `adjustResize` 时 QuickTools 会落到 Gboard 后方：改为同时处理 IME Insets。
2. Gboard 默认建议栏减少代码区高度并给代码输入不相关建议：EditorInfo 改为代码输入配置。
3. Sprite 竖屏 4 列调色板导致最右列超出可视区：改为 2 列，并限制画布宽度。
4. `.p8` 用 `text/plain` 导出会被部分 DocumentsUI 追加 `.txt`：改为 `application/octet-stream`。
5. 旧版横屏整个 Web IDE 多层导航会把 Code 区压到近乎不可见：低高度下压缩原生导航、状态栏和 QuickTools，并隐藏单文件标签栏；当前可见 6 行完整代码并露出第 7 行。
6. 首次 instrumentation 测试会在 WebView 初始化完成前点击模式栏，造成异步竞态：新增明确的编辑器 ready 状态，同步后设备测试稳定通过。

## 8. 仍未完成或受限的部分

- 没有接入完整 LSP；本次是确定性的本地语言服务，接口已为后续 `pico8-ls`/WASM 服务预留。
- diagnostics 不是完整 PICO-8 Lua 编译器。未知变量规则故意保守，避免大量误报。
- 当前 Cart 是单一 Lua section；文件标签结构可扩展，但 `+` 不会创建与 Cart 不同步的假文件。
- compressed percentage 没有可靠计算源，因此按要求隐藏；token 数标为近似值。
- Problems 在平板宽度上已支持右侧面板，但本轮没有实体平板或折叠屏结果。
- 本轮没有真实连接物理键盘；横屏键盘 keymap 和布局已检查，仍需实体设备补测快捷键、输入法和焦点。
- 没有完成完整 TalkBack 手势测试。原生 IDE 控件有语义，但自绘 `RuntimeView` 目前仍是一个整体可访问节点，方向、O、X 和暂停尚未暴露为独立虚拟节点。
- 横屏 411 dp 高度下已显示约 6 行完整代码；若需要长时间外接键盘编辑，仍可继续加入可折叠 Top App Bar 或“专注编辑”模式。
- SFX/Music 仍缺少试听和播放位置反馈；这是原项目功能范围限制，不在本次 Code 优先改造中虚构实现。
- NDK 构建仍输出 FAKE-08/z8lua 重复 recipe 警告，Gradle 也提示未来 9.0 兼容性问题；均未阻止本次构建。
- 已有启动与原生模式切换的 Espresso 基线；Run/输入控制、IME 避让、SAF 文件名和 Activity 重建仍缺少 instrumentation 覆盖。

## 9. 构建和运行命令

```sh
cd android-app
npm install
npm run build:editor
npm run test:editor
node tests/cart-core.test.js
./gradlew testDebugUnitTest assembleDebug lintDebug connectedDebugAndroidTest
android run --device=emulator-5554 --apks=app/build/outputs/apk/debug/app-debug.apk
```

Debug APK：

`app/build/outputs/apk/debug/app-debug.apk`

## 10. 下一步建议

按价值和风险排序：

1. 增加横屏“专注编辑”模式：折叠 Top App Bar，并在检测到物理键盘时默认收起 QuickTools。
2. 扩展 Android instrumentation 回归：IME 避让、旋转、Run/输入控制、Problem 跳转和 SAF `.p8` 文件名。
3. 为 RuntimeView 实现 AccessibilityNodeProvider，把方向、O、X、暂停变成独立 TalkBack/Switch Access 控件。
4. 将本地语言服务替换点接到稳定的 PICO-8 Lua parser 或 WASM language server，增加精确语法错误和签名帮助。
5. 为 SFX/Music 增加 Play/Stop、播放位置高亮和 mute/solo，完成声音创作反馈闭环。
6. 清理 NDK 重复编译规则和 Gradle deprecated feature，降低构建日志噪声与升级风险。
