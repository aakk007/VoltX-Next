# VoltX-Next

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![libxposed API 102](https://img.shields.io/badge/libxposed-API%20102-informational.svg)](https://github.com/libxposed/api)

支付宝蚂蚁森林、庄园、新村、农场、海洋等玩法的 Xposed 模块，运行在 LSPosed / libxposed API 102 上。代码骨架派生自 `Sesame-Lovesky`，本分支继续维护；**2.0.18–2.0.32 的重点是把「限流、系统繁忙、不支持 RPC、风控验证」四类服务端应答改成接口级冷却并逐级升级，自动过验证、自动探测恢复，修掉模块自身回调代理崩溃造成的请求风暴，让验证只停命中接口、好友按能量成熟时间排期，并把今日能量改成实时口径、按本地累加保住当日数字。**

| 项 | 值 |
| --- | --- |
| 当前版本 | **2.0.32**（2026-12-12） |
| applicationId | `voltx.xposed.quickenergy.next` |
| namespace | `voltx.next` |
| 模块入口 | `voltx.next.module.VoltXNextModule`（`META-INF/xposed/java_init.list`） |
| 作用域 | `com.eg.android.AlipayGphone` |
| 框架 | libxposed API 102（min/target 102、staticScope、exceptionMode=protective） |
| SDK / 工具链 | compileSdk 37、minSdk 26、targetSdk 29；Gradle 9.4.1 / AGP 9.2.1 / Kotlin 2.4.20 / JDK 17 |
| versionCode | 2006（高于原版 VoltX 1.3.3 的 132） |
| 更新记录 | [CHANGELOG.md](CHANGELOG.md) |
| 文档索引 | [docs/README.md](docs/README.md) |

> 与原版 VoltX 1.3.3 **不能互相覆盖**（签名不同），换包必须先卸载；与原版芝麻粒（`io.github.aw1y2z.sesame`）可共存安装，但**不要同时启用**，否则任务会重复执行。

## 2.0.18–2.0.32：限流与风控处置

改造前这些应答都在逐次重试：一次 `1009` 会被新桥内部重试 3 次、外层 `ThrottleRetry` 再试 3 次，单次限流最多放大成 9 次请求，越重试越容易被继续限流，最终升级为验证弹窗。

| 应答 | 分类 | 冷却范围 | 冷却时长 | 重试策略 |
| --- | --- | --- | --- | --- |
| `1009` 人气太旺 / 请稍后再试 | THROTTLE | 该接口 | 5 分钟 | 只退避 1 次；5 分钟内累计 3 次 → 全局暂停 10 分钟 |
| `102` 系统繁忙 / 服务器开小差 | BUSY | 该接口 | 30 分钟 | 不重试 |
| `400000040`、`3D26` 不支持 rpc 调用 | UNSUPPORTED | 接口 + `source` + `requestType` | 12 小时 | 不重试，任务循环命中即跳出 |
| 请进行验证 / 风险 / 访问被拒绝 | VERIFY | 该接口 + 全局 | 30 分钟起逐级翻倍 | **自动过验证**（字段直提 → 拼图手势）；限停期间每 5 分钟自动探测，成功即恢复 |

- 冷却表持久化在 `runtimeInfo.json` 的 `serverGuard.interfaceCooldown`，触发冷却的原始应答存 `serverGuard.interfaceBody`；上限 200 条，进程重启仍生效。
- 冷却期桥**回放触发冷却的那次应答**，不返回 `null`：全仓约 600 处 `new JSONObject(...)` 不会因冷却抛栈，调用方沿用原有失败分支。
- `400000040` 按「接口 + 调用方」冷却而不是按方法名：同一 `finishTask` 的 `ANTFARM_ORCHARD` 可用、`antorchard` / `AST` / `ANTFOCEAN` 被拒，按方法名冷却会误封可用场景（实机 11:01 已复现）。
- 2.0.22 起冷却逐级升级：同一接口连续命中 1009 按 5 → 10 → 20 → 40 → 80 → 120 分钟翻倍；验证态按 30 → 60 → 120 → 240 分钟翻倍；接口成功应答即清零。补上 `error 48 当前网络不可用`（只停该接口 1 分钟）。
- 2.0.23 起验证弹窗自动接管：去掉「等待验证时不再自动过验证」的三处短路，滑块/拼图过了立即解除验证冷却；识别不了的结构才提示手动。
- 2.0.24 起风控拦截全自动恢复：验证限停期间每 5 分钟放行一次探测请求，成功即恢复任务；模块提示不再要求手动关闭。
- 2.0.25 修掉回调代理自身崩溃：`BridgeCallback` 代理补上 `hashCode` / `equals` / `toString`，宿主把代理放进 Map 时不再抛 NPE；回调异常一律在代理内吞掉，不再打断宿主 RPC 链。现场同类 NPE 97 次、每次打断一次请求并触发重试。
- 2.0.26 今日能量改用服务端权威口径且只升不降：主口径 `queryDynamicsIndex.todayEnergySummary.obtainTotal`，明细分页换标准参数做兜底；限流窗口服务端回 0g 不再覆盖本地；`Statistics.save()` 合并同日较大值，修复今日收取被旧副本冲成 0。
- 2.0.28–2.0.32 排期可观测 + 今日能量口径：排期每批记录「服务端可收 / 无记录 / 到期 / 未到点」；校准改 `autoRefresh:true`；定位到组队版 `obtainTotal` 恒为 0 是 13:50 冲账的根因，组队优先开启时直接跳过服务端校准，个人版仍按「只升不降」采用；明细只在冷启动校验一次。
- 现场证据、处置矩阵与未验证项：[docs/2.0.23-验证弹窗自动接管.md](docs/2.0.23-验证弹窗自动接管.md)、[docs/2.0.22-验证态与限流升级.md](docs/2.0.22-验证态与限流升级.md)、[docs/2.0.21-接口级降频与风控处置.md](docs/2.0.21-接口级降频与风控处置.md)；前序版本：[docs/2.0.17-限流与风控处置.md](docs/2.0.17-限流与风控处置.md)。

## 功能作用

配置页按「分组 → 模块」两级组织，下表取自 `ModelGroup` / `ModelOrder`。

| 分组 | 模块 | 主要功能 |
| --- | --- | --- |
| 基础 | 基础 | 执行间隔、定时执行与定时唤醒、只收能量时段、超时重启、新接口开关、RPC 请求列表、气泡提示 |
| 森林 | 森林 | 收取自己与好友能量、一键收取、不收取名单、PK 榜与 1V1 能量挑战、金球、浇水与返水、复活能量、能量雨、道具收集与赠送、自动续用保护罩、合种浇水、森林乐园、寻宝与抽抽乐助力、保护地巡护、每日任务与礼盒 |
| 好友 | 好友清理 | 独立分组：按保护罩剩余时间 / 周偷取能量 / 好友总能量删除好友，支持白名单、仅预演、待删除名单、每日上限与最少保留人数 |
| 好友 | 自动加好友 | 七路来源（AI 摸鱼 / 1v1 / PK 榜 / 群好友 / 其他功能好友 / 手机号搜索 / 通讯录）；固定间隔 0~1440 分钟；打招呼文案多条随机；发送前按头像、实名、保护罩、性别、森林能量逐项判定；通讯录支持导入 TXT、前缀生成、只搜索不加好友；命中 `1009` 按阈值停止，不绕过风控 |
| 保护 | 保护 | 合种、碳中和、保护森林、保护动物、保护地、保护海洋 |
| 保护 | 古树 | 按区划代码列表逐区保护古树，可限定仅一、三、五运行 |
| 物种 | 物种 | 物种任务、道具（抽卡 / 万能卡片 / 图鉴勋章）、帮抽卡片、赠送卡片 |
| 海洋 | 海洋 | 海洋任务、清理海域、万能拼图、潘多拉海域、海洋摸鱼 |
| 庄园 | 庄园 | 饲料与道具（新蛋卡 / 加速卡 / 加饭卡）、投喂与帮喂、召唤 / 雇佣 / 遣返小鸡、每日捐蛋与排位赛（偷榜可设捐献上限）、小鸡乐园 / 厨房 / 日记、收取爱心蛋与道具、收麦子与送麦子、装扮焕新 |
| 新村 | 新村 | 摆摊与收摊、贴罚单、丢肥料与收肥料、请走小摊、新村任务、助力就业岗位、解锁新村新店 |
| 农场 | 农场 | 农场任务、农场施肥（含一键施肥 5 次）、农场抽抽乐、农场乐园、摇钱树、分享助力 |
| 金豆 | 金豆夺宝 | 自动签到、自动挖矿、自动完成任务与领奖、金豆乐园抽奖与游戏奖励、领奖后数据同步 |
| 运动 | 运动 | 行走路线（含全主题路线）、运动任务、收运动币、抢好友、文体中心、同步步数、行走捐、健康岛 |
| 会员 | 会员 | 会员任务与签到、会员积分、芝麻粒与芝麻粒任务、攒芝麻分进度、游戏中心、我的快递、黄金票、福利金 |
| 其他 | 体育游乐记 / 芝麻粒游乐记 | 体育乐游记前进、任务中心自动完成 `BROWSE_PAGE` / `LINK_CLICK` 并领取体力；芝麻粒游乐记解析 `taskPopupInfo` 弹窗任务后继续前进；活动状态不是 `PLAYING` 或路由不匹配时只记录不前进 |
| 其他 | 其他任务 / 动物竞猜 | 好家无忧卡、包裹游历、消费金、视频红包、理财稳当当、小镇、天天赚现金、健康岛等；动物竞猜支持 token 失效提示与限次 |
| 经营 | 经营 | 打卡、收取、捐助 |
| AI答 | AI答 | 自定义 AI 接口答题（自填接口地址、模型名、令牌、输出 Token 上限，可测试连通性） |

模块级开关、默认值与依赖关系见 [1.5.38 模块功能与实现](docs/1.5.38-模块功能与实现.md)；每个设置项的含义与建议值见 [1.5.38 模块功能与设置手册](docs/1.5.38-模块功能与设置手册.md)。

## 安装

### 1. 选包

| 设备 | 选择 |
| --- | --- |
| 近几年的 64 位手机 | `arm64-v8a` |
| 2016 年前后的 32 位旧机 | `armeabi-v7a` |
| 不确定架构 / 刷机包混用 | `universal` |

查看架构：`adb shell getprop ro.product.cpu.abi`。被拆分出的三个包使用同一签名，可互相覆盖安装，升级不清配置。

当前最新版 **2.0.32** 直链（[全部 Release](https://github.com/aakk007/VoltX-Next/releases/latest)）：

| ABI | 直链 |
| --- | --- |
| arm64-v8a | [VoltX-Next-arm64-v8a-2.0.32.apk](https://github.com/aakk007/VoltX-Next/releases/download/v2.0.32/VoltX-Next-arm64-v8a-2.0.32.apk) |
| armeabi-v7a | [VoltX-Next-armeabi-v7a-2.0.32.apk](https://github.com/aakk007/VoltX-Next/releases/download/v2.0.32/VoltX-Next-armeabi-v7a-2.0.32.apk) |
| universal | [VoltX-Next-universal-2.0.32.apk](https://github.com/aakk007/VoltX-Next/releases/download/v2.0.32/VoltX-Next-universal-2.0.32.apk) |
| 校验 | [SHA256SUMS-2.0.32.txt](https://github.com/aakk007/VoltX-Next/releases/download/v2.0.32/SHA256SUMS-2.0.32.txt) |

FPA 3.8 自身要求 Android 11（API 30）及以上，模块本身最低 Android 8.0（API 26）；Android 8.x 设备请用 LSPatch / NPatch。详见 [FPA 与 ABI 适配说明](docs/1.5.37-FPA与ABI适配说明.md)。

### 2. 安装步骤

1. 从 [Releases](https://github.com/aakk007/VoltX-Next/releases/latest) 下载对应 ABI 的 APK；也可按「构建」一节自行出包。
2. 安装后打开 LSPosed → 模块 → 启用「VoltX-Next」→ **作用域勾选支付宝** → 保存。
3. 强制停止支付宝（`adb shell am force-stop com.eg.android.AlipayGphone`，或在系统应用信息里停止），再打开支付宝。
4. 打开 VoltX-Next 应用，在设置页授予「所有文件访问」。未授予时功能仍可用，只是配置与日志落在媒体目录。
5. 手工改过内部存储里的配置文件后，打开一次模块应用才会同步给支付宝。

## 使用教程

### 第一次配置

- 基础：执行间隔建议 10–30 分钟，别低于 5 分钟；「只收能量时段」默认错开 7:00–7:30 高峰。
- 森林：先开「收取好友能量」+「一键收取」，再配「不收取名单」，避免误收同事/家人的能量。
- 好友：先只开「自动加好友」，间隔 ≥30 分钟；好友清理务必先跑「仅预演」，看清待删除名单再执行。
- 庄园：饲料任务先跑，改分/做面包等消耗类放在后面，模块本身已按「先饲料、满料才改分」编排。

### 日志位置与清理

- 目录：`/sdcard/voltx.xposed.quickenergy.next/log`；未授予「所有文件访问」时退回 `Android/media/voltx.xposed.quickenergy.next/mirror/log`。
- 文件：`runtime`（流程）、`forest` / `farm` / `other` / `goldenbeans`（按模块分类的结果）、`error`、`debug`、`total`。
- 清理：设置页「日志管理」按 3 天 / 96 MB 自动清理，也可直接删目录内文件。

### 遇到这些日志怎么办

| 日志 | 含义 | 处理 |
| --- | --- | --- |
| `1009 人气太旺` | 设备/账号级限流 | 等冷却：单接口 5 分钟，5 分钟内 3 次会全局暂停 10 分钟；不要手动反复点 |
| `102 系统繁忙` | 服务端繁忙 | 该接口冷却 30 分钟，期间不再发请求 |
| `400000040` / `3D26 不支持 rpc 调用` | 该接口只能由活动页内调用 | 已按调用方冷却 12 小时，不再刷失败 JSON；未完成的任务需手动进活动页 |
| `请进行验证` / 风险提示 | 服务端要求验证 | 弹窗出现即自动过（滑块/拼图）；限停期间每 5 分钟自动探测，服务端一放行就恢复，不用手动关模块 |
| 日志里出现「⏸接口冷却」 | 命中冷却，本次不发请求 | 正常降频行为，不是故障 |

## 构建

需要 JDK 17、Android SDK（platform-37 / build-tools 37.x）与 Gradle 9.4.1：

```powershell
$env:JAVA_HOME="C:\\Program Files\\Eclipse Adoptium\\jdk-17.0.20.8-hotspot"
$env:ANDROID_HOME="D:\\Android\\Sdk"
$env:PATH="D:\\Android\\gradle-9.4.1\\bin;$env:JAVA_HOME\\bin;$env:PATH"
cd "D:\\DeepSeek Workspace\\Agent Project\\VoltX\\rebuild\\VoltX-Next"

gradle.bat --no-daemon assembleNormalRelease -Pversion=2.0.32 "-PversionCode=2006"
```

- 产物：`app/build/outputs/apk/normal/release/VoltX-Next-<abi>-2.0.32.apk`。
- `scripts/build-release.ps1` 会串起构建、签名、复制到 `dist/` 并写 `SHA256SUMS-<version>.txt`。
- 签名：仅当 `keystore/keystore.properties` 存在时启用 release 签名，否则产出未签名包。仓库不含任何密钥、证书或口令；`keystore/`、`dist/`、`*.apk`、`local.properties`、日志目录都在 `.gitignore` 里。
- Gradle Wrapper 的 `distributionUrl` 指向华为云镜像；要用官方源自行改 `gradle/wrapper/gradle-wrapper.properties`。

## 来源与致谢

本工程是「芝麻粒（Sesame）生态」的个人维护分支，来源逐项写在 [PROVENANCE.md](PROVENANCE.md)。简要：

| 来源 | 用途 | 许可证 |
| --- | --- | --- |
| [Loveskyfullmoon/Sesame-Lovesky](https://github.com/Loveskyfullmoon/Sesame-Lovesky)（快照 `e373aec`） | **代码骨架**，本工程主体由其派生 | GPL-3.0 |
| [Dragon813/Sesame-GR](https://github.com/Dragon813/Sesame-GR) | 功能移植：小程序全通道抓包、跳转任务引擎、金豆回访、高级饲料 | GPL-3.0 |
| [SenOffical/Sesame-TK](https://github.com/SenOffical/Sesame-TK)（TKaxv-7S） | 功能与 RPC 语义对照 | GPL-3.0 |
| [constanline/XQuickEnergy](https://github.com/constanline/XQuickEnergy) | RPC 语义对照 | Apache-2.0 |
| [pansong291/XQuickEnergy](https://github.com/pansong291/XQuickEnergy)（快照 `7de3134`） | 仅 API 语义参照，不参与编译 | Apache-2.0 |
| VoltX 1.3.3 APK（闭源、`np.protect` 加固） | 仅作功能需求表：提取 494 条 `strings.xml` 文案；反编译产物没有任何片段进入本仓库 | 无 |

早期同源分支（交接记录中记为 Xu、Sesame-AG、XRadiant）只做过功能与行为对照，未直接引入代码，仓库地址未在交接记录中保留。

### 框架与依赖

| 组件 | 版本 | 用途 |
| --- | --- | --- |
| [libxposed/api](https://github.com/libxposed/api) | 102.0.0（`compileOnly`） | 模块 API |
| libxposed/service | 102.0.0 | 模块服务与新桥入口 |
| [LSPosed](https://github.com/LSPosed/LSPosed) | — | 运行时框架 |
| [Miuix](https://github.com/compose-miuix-ui/miuix)（miuix-ui / miuix-preference） | 0.9.4 | Compose 界面（HyperOS 风格） |
| androidx appcompat / activity-compose / material-icons-extended | 1.8.0 / 1.13.0 / 1.7.8 | AndroidX 基础 |
| OkHttp | 4.12.0 | 网络 |
| NanoHTTPD | 2.3.1 | 本地 HTTP 桥 |
| Jackson（core、databind / annotations） | 2.22.3 / 2.22 | JSON |
| XLog | 1.11.1 | 本地日志 |
| Lombok | 1.18.48 | 编译期注解 |

## 许可证

本仓库采用 **GPL-3.0**，全文见 [LICENSE](LICENSE)。第三方许可证原文在 [licenses/](licenses/)：

| 组件 / 项目 | 许可证 | 文件 |
| --- | --- | --- |
| 本项目自身 | GPL-3.0 | [LICENSE](LICENSE) |
| Dragon813/Sesame-GR | GPL-3.0 | [licenses/LICENSE-dragon813-sesame-gr.txt](licenses/LICENSE-dragon813-sesame-gr.txt) |
| LSPosed/LSPosed | GPL-3.0 | [licenses/LICENSE-lsposed.txt](licenses/LICENSE-lsposed.txt) |
| constanline/XQuickEnergy | Apache-2.0 | [licenses/LICENSE-xquickenergy-constanline.txt](licenses/LICENSE-xquickenergy-constanline.txt) |
| pansong291/XQuickEnergy | Apache-2.0 | [licenses/LICENSE-xquickenergy-pansong291.txt](licenses/LICENSE-xquickenergy-pansong291.txt) |
| compose-miuix-ui/miuix | Apache-2.0 | [licenses/LICENSE-miuix.txt](licenses/LICENSE-miuix.txt) |
| libxposed/api | Apache-2.0 | [licenses/LICENSE-libxposed-api.txt](licenses/LICENSE-libxposed-api.txt) |

再分发须保留版权声明与许可证、提供对应源码（GPL-3.0）；作者不接受闭源二次发布。

## 文档

| 文档 | 内容 |
| --- | --- |
| [2.0.32 组队版口径与今日能量归零](docs/2.0.32-组队版口径.md) | 组队版 obtainTotal 恒 0g、13:50 覆盖 5524g 的时间线、三处开关回读、组队优先跳过校准 |
| [2.0.31 今日能量口径与请求面](docs/2.0.31-今日能量口径与请求面.md) | 5.5K 的定量核对、服务端 0g 与明细均不可信的证据、只升不降与冷启动校验、四类报错处置 |
| [2.0.27 限停范围与好友排期](docs/2.0.27-限停范围与好友排期.md) | 1009 连坐全局停 25 分钟的证据、接口级降频、好友按成熟时间排期、三轮耗时对照 |
| [2.0.25 回调代理崩溃与请求风暴](docs/2.0.25-回调代理崩溃与请求风暴.md) | logcat 证据、代理 Object 方法缺失、断链与重试风暴修复 |
| [2.0.26 今日能量口径与统计覆盖](docs/2.0.26-今日能量口径与统计覆盖.md) | 服务端 0g 冲账证据、只升不降、同日合并、启动校准 |
| [2.0.24 风控拦截全自动恢复](docs/2.0.24-风控拦截全自动恢复.md) | 验证限停 5 分钟自动探测、成功即恢复、模块提示不再要求手动 |
| [2.0.23 验证弹窗自动接管](docs/2.0.23-验证弹窗自动接管.md) | 验证弹窗自动过滑块、成功后立即解除冷却、视图就绪判定修正 |
| [2.0.22 验证态与限流升级](docs/2.0.22-验证态与限流升级.md) | 07:30 验证态现场证据、冷却逐级升级、error 48 归类、连击计数持久化 |
| [2.0.21 接口级降频与风控处置](docs/2.0.21-接口级降频与风控处置.md) | 日志证据、四类应答的处置矩阵、冷却期应答回放、按调用方冷却、实机验证 |
| [2.0.17 限流与风控处置](docs/2.0.17-限流与风控处置.md) | 分类统计、全局限停、重试次数收敛、限停期跳过检查不重登录 |
| [2.0.14 日志可读性与清理](docs/2.0.14-日志可读性与清理.md) | 日志分类中文化、状态词可读化、3 天 / 96 MB 清理规则 |
| [1.5.39 模块功能与实现](docs/1.5.39-模块功能与实现.md) | 自动加好友七路来源、判定链、手机号与通讯录、日志分流 |
| [1.5.39 模块功能与设置手册](docs/1.5.39-模块功能与设置手册.md) | 面向第一次使用的人：每项设置的含义、怎么设、建议值 |
| [1.5.38 模块功能与实现](docs/1.5.38-模块功能与实现.md) | 全模块代码地图、关键代码块含义、设置与操作 |
| [1.5.38 模块功能与设置手册](docs/1.5.38-模块功能与设置手册.md) | 每个模块常用设置的含义、建议值与首次推荐配置 |
| [1.5.38 真机验证记录](docs/1.5.38-真机验证记录.md) | Mi 10 安装、芝麻粒任务、体育 5 个任务、自动加好友 1009 风控 |
| [1.5.37 FPA 与 ABI 适配说明](docs/1.5.37-FPA与ABI适配说明.md) | 三个 ABI 包的选择与 FPA / Android 8.0 兼容矩阵 |
| [历史版本文档索引](docs/README.md) | 1.4.0–2.0.32 各版本说明与专题文档 |

文档由源码、构建日志与真机日志整理；与实现不一致时**以源码为准**。

## 安全与发布边界

签名、口令、账号、设备标识、本机路径与真实日志只保留在本地，不进入仓库。详见 [SECURITY.md](SECURITY.md)。

## 免责声明

完整条款见 [DISCLAIMER.md](DISCLAIMER.md)。核心要点：

1. 本项目仅供学习研究，不得转发、售卖、商业使用或二次修改后闭源发布。
2. 使用第三方框架修改支付宝存在账号风控、封禁、资产损失、设备与数据风险，全部由使用者自行承担。
3. 本项目不主动收集、上传、出售个人信息；本地日志与抓包可能含敏感数据，请自行脱敏保管。
4. 本项目按「现状」提供，不保证任务成功、奖励到账、账号安全或版本兼容。
5. 禁止用于诈骗、洗钱、赌博、传销、侵犯隐私、攻击系统、批量注册或其他违法活动。

## 特别说明

- 本模块完全免费开源，没有任何收费，请勿二次贩卖。
- 本项目**不支持**合并任何通过修改数据而**实际获利**的功能 PR。
- 鉴于项目的特殊性，本项目可能在任何时间停止更新或删除。

