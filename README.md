<div align="center">

<h1>BetterZUIKey</h1>
<img src="img/icon.png" width="120" alt="BetterZUIKey">
<p></p>
<p>
   简体中文 丨 <b><a href="README_en.md">English</a></b>
</p>

[![Android](https://img.shields.io/badge/Android-15--17-green)](https://developer.android.com/about/versions/15) [![Xposed](https://img.shields.io/badge/libxposed-API%20102-blue)](https://github.com/libxposed/api) [![Version](https://img.shields.io/github/v/release/CommandPrompt-Wang/BetterZUIKey?display_name=tag&label=Version)](https://github.com/CommandPrompt-Wang/BetterZUIKey/releases) [![License](https://img.shields.io/badge/License-GPL--3.0-orange)](LICENSE)

<p>面向联想 ZUXOS 设备的 LSPosed 键盘快捷键覆写模块</p>

</div>

> 君ノ声ヲ　私ガ届ケル
>
> 你的声音，我会为你送达。

**声明**：本仓库中部分代码由 AI 生成，可能存在不准确、不完整甚至有缺陷的地方，如果发现任何问题欢迎提交 [Issues](https://github.com/CommandPrompt-Wang/BetterZUIKey/issues) 或 [Pull Request](https://github.com/CommandPrompt-Wang/BetterZUIKey/pulls)。

<p><sub>应用图标来源未知，如有侵权请联系删除</sub></p>

---

## 为啥做这个？

联想平板的 ZUXOS 中有大量内置键盘快捷键——Win+D 回桌面、Win+Tab 最近任务、Win+P 切换 PC 模式……极大方便了键盘用户的操作习惯，甚至在没有鼠标的情况下也能高效使用平板。

但不少快捷键根本没有方法被禁用，即使禁用了，系统依旧会吞掉它们。有些快捷键你希望应用接管，有的你想换成 AOSP 原生的、没有埋点检测的行为，有些你只是想彻底禁用。特别是在远程应用中，这一点尤为重要——你希望 `Alt+Tab` 透传给远程桌面，而不是被本地系统拦截。

![这扯不扯](img/conflict-hotkeys.png)

此外，ZUXOS 的快捷键提示也是自相矛盾的，一边在“系统”快捷键里面写着 `Ctrl+Shift+T` 可以禁用触摸板，一边在 Edge 快捷键里又写着同样的 `Ctrl+Shift+T` 撤销关闭标签页——它做了 Edge 的适配，但不多 :D

更别提它还将快捷键提示窗在 AOSP 的 `Meta+/` 基础上又加了 `Ctrl+/` ~~敲代码的应该知道这个快捷键被占的意义~~；以及不少私有键无法被市面上的按键映射工具正确识别和映射。

BetterZUIKey 是一个 [LSPosed](https://github.com/LSPosed/LSPosed) 模块，通过接管 ZUXOS 的键盘快捷键处理链，允许你在每条快捷键 ~~的屎山分支~~ 上独立选择行为。

## 功能特性

- **50+ 快捷键独立控制** — Win+字母、Win+功能键、Ctrl/Alt/Shift 组合、ZUXOS 物理键、AOSP 辅助键
- **5 种覆写模式** — 保持默认 / 启用 ZUX 实现 / 启用 AOSP 实现 / 关闭（放行） / 忽略（彻底吞掉）
  - 部分快捷键使用独立选项标签（如 Ctrl+Enter 四档：跟随系统 / 插入换行 / 透传 / 忽略）
- **内置更新检查** — 启动时自动检查 / 长按卡片立即检查，四通道可选（自动 / GitHub / GitHub 镜像 / 个人镜像）；发现新版本可在弹窗内查看更新日志
- **应用模板** — 不同 app 前台时自动切换快捷键配置
- **Win 单按与组合键** — 支持单按放行、映射到其他按键，以及将未被接管的 Win 组合键完整透传给前台应用
- **虚拟 Fn 键** — 用顶部多媒体键模拟 F1~F12，支持键盘 profile 自动编辑、导入导出
  - 内置 scanCode 探测器，帮你映射物理键盘的 Fn 区
  - FnLock 切换快捷键默认为 ``Win + ` ``，可自定义或禁用
- **隐藏功能启用** — 无视 ROW/CN/KR 区域差异行为，强制启用 Meta 长按→语音助手 等功能
- **更强的智能键** — 增加「执行命令」功能，内置脚本模板；可与 Termux 集成
- **输入法增强** — 自定义输入法切换 / 输入法语言切换快捷键
  - 切换键可选 Ctrl+Shift / Ctrl+Space / Alt+Shift / 右Alt / 长按 Meta
  - **使用系统框架**：由系统输入法框架接管语言，并**按自定义的语言轮转顺序点名切换**（长按条目进入拖动排序页，每个输入法各自排序）
  - **重映射快捷键**：把按键重映射为该输入法原本的切换键
  - 输入法**内部**行为（标点、配对、提交等）交给各输入法的[组件模块](#组件模块)处理
- **国际化** — 应用内语言切换，配置变更即时生效

## 组件模块

自 v1.7.0 起，BZK 不再自己 hook 输入法进程（原 DexKit 策略已移除），输入法**内部**的适配拆成各自独立的 LSPosed 模块，便于按各自的节奏适配与更新。

当前已有的模块：

| 模块 | 适用输入法 | 主要内容 |
|------|-----------|----------|
| [Gboard 增强](https://github.com/CommandPrompt-Wang/BetterZUIKey-GboardExt) | Gboard | 内部语言**暴露为 subtype**, 严格模式（语言切换只由框架决定）、标点管线、引号 / 括号自动补全、中文态 Enter 不提交 |
| [搜狗输入法联想版增强](https://github.com/CommandPrompt-Wang/BetterZUIKey-SougouOEMExt) | 联想 OEM 版搜狗输入法 | subtype 暴露、严格模式、标点管线、中文态大写字母、引号 / 括号自动补全 |
| [微信输入法增强](https://github.com/CommandPrompt-Wang/BetterZUIKey-WeTypeExt) | 微信输入法 | subtype 暴露、严格模式、标点管线、引号 / 括号自动补全 |

用法：在「输入法增强 → 输入法适配管理 → 使用系统框架」里勾上对应输入法，由框架接管语言切换；需要适配的内部行为则由组件模块负责。

> **如果要新增输入法插件，请提交 [issue](https://github.com/CommandPrompt-Wang/BetterZUIKey/issues/new?template=new-ime-plugin.yml)**（选择「🧩 新增输入法插件」模板）。

## 工作方式

BetterZUIKey 在系统服务中接管键盘事件和快捷键处理，并根据全局设置或当前应用的模板决定行为。不同 Android 版本的系统输入链有所不同，模块会选择对应的兼容路径。

如果没有特殊说明，用户界面中的左侧开关对应系统开关（如果有），右侧下拉框控制实际触发行为。

![举例](img/gui-example.jpg)

- 为了保证拦截生效，建议保持系统开关处于打开状态，在模块内自定义触发行为（在模块中修改触发行为时，会自动同步打开对应的系统开关）
- ZUXOS 的部分系统开关关闭后等效于“忽略”（系统直接吞掉按键，前台应用同样收不到）——这也是本模块存在的意义：保持系统开关打开，由 BetterZUIKey 精细控制按键是放行、覆写还是映射


## 模块安装

0. **前置条件**：ZUXOS 设备，以及支持 [libxposed API 102](https://github.com/libxposed/api) 的 LSPosed 框架
    - BetterZUIKey 不必（直接）获得 Root 权限即可修改系统设置；部分功能（如拉起 Termux）需要额外授权
    - 系统服务适配范围为 Android 15–17（SDK 35–37）；Android 16 和 ZUXOS 2.5 / Android 17 已实机验证，Android 15 已完成系统镜像适配核查，但未进行实机验证。其他版本不在当前适配范围内
    - Android 16 及更低版本此后不再额外适配或开发新功能，如有严重问题请在 v2.3.0 之前报告
    - 欢迎提交 [Issue](https://github.com/CommandPrompt-Wang/BetterZUIKey/issues) 和 [Pull Request](https://github.com/CommandPrompt-Wang/BetterZUIKey/pulls)
1. 在 [Releases](https://github.com/CommandPrompt-Wang/BetterZUIKey/releases) 下载最新 APK
2. 安装后在 LSPosed Manager 中激活模块，并确认「系统框架」作用域已启用
3. 重启 system_server（您的 Root 管理器内提供软重启，无需重启设备）
   - 由于 libxposed API 102 带来了热重载功能，此后更新模块后无需再次重启 system_server
   - 若遇到偶发异常，可尝试软重启或冷重启 system_server；无论问题是否借此恢复，都欢迎在 [Issue](https://github.com/CommandPrompt-Wang/BetterZUIKey/issues) 中反馈详情与机型日志，帮助我们持续完善兼容性
4. 打开应用，主页显示 `✅ 已激活` 即成功
   - 你可以忽略缺少 Root 权限的提示
   - 更新后若遇到作用域错误提示，除未勾选作用域外，也可能是偶发的 IPC 延迟，建议先重启一次 system_server；若仍不可用，请 [提出issue](https://github.com/CommandPrompt-Wang/BetterZUIKey/issues)

## 开发构建

```bash
git clone --recurse-submodules https://github.com/CommandPrompt-Wang/BetterZUIKey.git
cd BetterZUIKey
bash ./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/BetterZUIKey-v<版本>.apk
```

已有仓库可使用 `git submodule update --init --recursive` 拉取子模块；子模块地址使用了 GitHub SSH，需要配置相应访问权限。

构建需要 Android SDK 37；项目的 Gradle daemon 工具链为 JDK 21，Java 源码兼容级别为 17。Android Studio 可用于开发，但命令行构建不要求安装它。
- 需要 [libxposed](https://github.com/libxposed/api) API 102
- API 102 支持模块代码热重载；更新模块后由框架自动重载，旧代 Hook 与后台任务会先清理

> **致开发者**：`dev` 分支提交信息以 `[Nightly]` 开头时，CI 会自动触发 Debug 构建并上传 artifact。

## 使用方法

1. **快捷键** — 每条快捷键有一张卡片
   - 左侧开关：系统开关的投射（如果有）
   - 右侧下拉框：覆写模式
   - 点击展开下拉菜单
2. **模板** — 创建针对特定应用的快捷键模板；多个启用的模板匹配同一应用时，列表中的第一个生效，未覆写的选项继承全局设置
3. **设置** — 总开关、虚拟 Fn、输入法增强、Termux、外观、日志级别、语言
4. **求投喂** — 每个版本首次启动时提示一次；点「此版本不再提示」即跳过该版本，升级到新版本号会再提示一次

其余请阅读内置帮助文档，它位于主页的“帮助”卡片中。

### 覆写模式速查

对于一般的按键：

| 模式 | 效果 |
|------|------|
| **保持默认** | 跟随 ZUXOS 原有行为和系统开关；部分系统开关关闭后仍可能吞掉按键 |
| **启用 ZUX 实现** | 强制执行 ZUXOS 快捷键行为 |
| **启用 AOSP 实现** | 拦截 ZUXOS，交由 AOSP 原生实现 |
| **关闭** | 禁用对应快捷键的系统拦截，直接放行给前台应用 |
| **忽略** | 吞掉按键，系统和 app 都收不到 |

对于两个「智能键」（507/508）：

| 模式 | 短按 | 长按 |
|------|------|------|
| **跟随系统** | 透传 ZUI | 透传 ZUI（系统快捷键设置） |
| **忽略** | 无动作 | 无动作 |
| **执行命令…** | 运行脚本 | 打开命令编辑器 |

长按**卡片**可跳转系统快捷键设置。

- 「Meta 长按」也增加了「执行命令」的功能

对于「Ctrl + Enter」：

| 模式 | 效果 |
|------|------|
| **跟随系统** | 透传，由 ZUI 系统决定 |
| **插入换行** | 拦截 Ctrl+Enter，向应用提交 `\n` 换行符 |
| **透传** | 无条件放行给前台应用 |
| **忽略** | 消费事件，系统和应用都收不到 |

### Win 透传与远程桌面

- 将 **Win 单按**设为「关闭」（也就是放行）后，单独短按会向前台应用发送完整的 Win 按下和抬起；未被其他快捷键或 Fn 功能接管的 `Win + X` 也可完整透传，这适用于 Termux-X11 等需要接收 Win 的应用。这里的 `X` 代表其他按键，不限于字母 X。
- 将 Win 单按设为「映射到…」，可以录制单键或组合键，并选择是否区分左右修饰键。已启用的 Win 组合键仍可优先于单键映射；模板可以为不同应用设置不同的映射目标。这一点对于无法处理 Win 的远程桌面客户端特别有用。你可以在本机将这类应用的 `Win` 映射为 ``Ctrl+Alt+` ``，并在远程主机将该组合映射为 `Win`，以实现透传。
- Win 单按映射在松键时触发；与其他键组合时，在首个伴随键按下后输出映射前缀，伴随键使用相同的修饰状态重放。只按住 Win 再点击鼠标不会提前激活映射前缀。
- 已配置且不处于「关闭」状态的 Win 组合键、Fn 功能以及其他各类快捷键仍会按照相应规则处理。比如如果没有为 `Win+E` 配置模板，且全局设置为「保持默认」，那么在本机按下 `Win+E` 会触发 ZUXOS 的文件管理器；设为「忽略」则会完全吞掉该组合键。
- 如欲将某个组合键交给特定的一个或一类应用，推荐使用应用模板批量覆盖默认设置。

ZUXOS 2.5 为部分国产远程桌面应用提供了全屏快捷键直通白名单（ToDesk、UU 远程、向日葵），但它不覆盖所有应用，也不能解决客户端本身不响应 Win 的情况。BetterZUIKey 的处理优先于系统路径，且覆盖面相对较广，仍可通过应用模板精确配置透传或映射，与系统白名单互不冲突。

### 语言轮转顺序

用于「使用系统框架」接管语言的输入法：

1. 在「设置 → 输入法增强 → 输入法适配管理 → 使用系统框架」里勾上该输入法
2. **长按**该条目进入「语言轮转顺序」页，拖动排出想要的切换顺序
   - 顺序**按输入法分别保存**；多个 subtype 共用同一语言标签（如搜狗拼音 / 五笔都是 `zh-CN`）也各自独立
   - 「恢复框架顺序」可回到系统原本的顺序
3. 若要轮转多于两门语言，打开页面上的「覆盖默认轮转顺序」
   - 系统框架默认只在**最近使用的 2 门语言**之间轮转，这就是需要该开关的原因

## ⚠️ 免责声明

这是一个 LSPosed 模块，直接 hook 系统键盘输入处理链。使用前请：
- **完整阅读 Help 文档**
- 理解每个选项的含义再操作
- 不当配置可能导致部分快捷键行为异常

开发者不承担因使用本模块造成的系统故障、数据丢失或设备异常的任何责任。

## 项目结构

```
app/src/main/java/moe/lovefirefly/betterzuikey/
├── Hook/                        # Xposed 拦截层 (system_server)
│   ├── MainHook.java              # 入口 + 版本兼容路径与 Hook 安装
│   ├── PlatformHookProfile.java   # Android 版本兼容路径
│   ├── L0Interceptor.java         # ZUI 按键入队前拦截
│   ├── L1Interceptor.java         # ZUI 按键分发前拦截
│   ├── L3Interceptor.java         # AOSP gesture (PhoneWindowManager)
│   ├── L4Interceptor.java         # ZUI gesture (handleKeyGestureEvent)
│   ├── MetaKeyRouter.java         # Win 单按、长按和映射路由
│   ├── MetaPassthroughState.java  # Win 组合键透传状态
│   ├── ZUIKeyHook.java            # 智能键映射参考；实际拦截在 L0
│   ├── FnKeyManager.java          # 虚拟 Fn + FnLock
│   ├── HookContext.java           # 共享状态 + 配置热重载 + 智能键命令
│   ├── KeyInjector.java           # 按键注入 + 修饰键匹配
│   ├── ConfigIPCManager.java      # Hook ↔ App IPC
│   ├── ForegroundTracker.java     # 前台 App 跟踪（模板匹配）
│   ├── MetaTrace.java             # 诊断：Meta 键路径 DEBUG 日志
│   ├── PassthroughTrace.java      # 诊断：透传路径追踪（默认关）
│   └── HookCompat.java            # libxposed API 兼容封装
├── Config/
│   ├── Config.java                # 主配置 + Gson 持久化
│   ├── ConfigResolver.java        # 全局/模板覆写解析
│   ├── KeyTemplate.java           # 应用模板
│   └── PerKeyOverride.java
├── Region/
│   ├── FeatureHook.java           # AI 代理 / 文件管理器跳转
│   └── RegionProfile.java         # 区域枚举（Config 遗留字段）
├── ime/
│   ├── IMEDispatcher.kt           # IME 切换策略分发（框架 / 重映射）
│   ├── IMEProfile.kt              # Profile 数据结构 + 内置条目
│   ├── IMEProfileManager.kt       # Profile 加载/匹配/持久化
│   └── SubtypeRotation.kt         # 语言轮转顺序（按输入法分别保存）
├── TabsFragments.kt               # 主页 / 快捷键 / 模板 / 设置
├── ShortcutMeta.kt                # 快捷键卡片元数据 DSL
├── IMEAdapterActivity.kt          # 输入法适配管理（两段式）
├── IMESettingsActivity.kt         # 输入法增强设置
├── SubtypeOrderActivity.kt        # 语言轮转顺序拖动排序页
├── UpdateChecker.kt               # 更新检查（GitHub / 个人镜像）+ 更新日志
├── SupportDialog.kt               # 求投喂（每版本一次）
├── ModalDialogGate.kt             # 启动期弹窗串行闸门
├── ConfigSyncProvider.kt          # ContentProvider IPC（App 侧）
├── AppKeyCommand*.kt              # 507/508 / Win 长按 命令执行与编辑
├── TermuxPermission*.kt           # Termux 权限授予
├── ModuleStatus.kt                # 模块自检探针
└── ...                            # Activities、LocaleHelper、Utils 等
```

## 关于 BetterZUIKey 的转载与衍生分发

BetterZUIKey 以 GNU GPLv3 发布。欢迎依 GPLv3 转载、镜像、修改和再分发，包括商业分发。请遵守 GPLv3，尤其注意：

1. 分发目标代码时，按 GPLv3 提供对应完整源码，或提供 GPLv3 认可的源码获取方式，如从**同一网络位置**提供源码（而不是仅仅提供软件安装包/给出模糊的用户名）；

2. 保留版权声明、许可证文本和免责声明；

3. 修改版须显著标明修改内容与日期；可以添加修改者署名，但不得删除或篡改原作者信息，不得冒充原创；

4. 不得附加 GPLv3 之外的额外限制。

以上仅为提醒，完整条款以仓库 LICENSE 为准，此处不构成额外许可条件。

我注意到部分第三方转载或改版未附源码、未保留许可证/版权声明，甚至删除原作者信息。这些做法不符合 GPLv3。仅未注明出处而保留版权与许可证的，未必单独违反 GPLv3，但亦不符合开源社区之惯例。不论动机如何，请尊重作者的付出，以正确科学的方式支持你所关注的项目。

如果你计划长期或短期镜像、分发，或对项目有新的请求（如本地化翻译、bug 反馈、功能请求等），或要基于本项目继续开发，欢迎通过 Issue、PR 或 [B 站私信](https://space.bilibili.com/437547189)（Command_Prompt）告诉我。联系不是许可条件，不联系也不影响你依 GPLv3 享有的权利；但你的参与会让我更有动力。B 站私信不一定能及时回复，正式事项建议优先通过 Issue。

最近学业繁忙，更新可能延迟，AIGC 比重亦会增大。即便如此，设计、审查、测试和维护亦有投入，token 也并非零开销。欢迎提交 [Issue](https://github.com/CommandPrompt-Wang/BetterZUIKey/issues)、[PR](https://github.com/CommandPrompt-Wang/BetterZUIKey/pulls)，或给仓库加星、[赞助](https://afdian.com/a/CommandPrompt)支持。

以下是我的爱发电二维码：

<p align="center"><img src="https://raw.githubusercontent.com/CommandPrompt-Wang/BetterZUIKey/main/app/src/main/res/drawable/ic_aifadian.png" width="80" alt="爱发电 / Afdian"></p>

## 📄 许可证

GPL-3.0 © 2025–2026 [CommandPrompt-Wang](https://github.com/CommandPrompt-Wang)
