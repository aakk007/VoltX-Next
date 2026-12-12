# 更新记录

## 2.0.23（2026-12-12）

验证弹窗出现即自动过，过了立刻恢复任务。

- 去掉三处「等待验证时不再自动过验证」的短路（`CaptchaDialog.show` 前置、`handleDialogShown`、`scheduleDirectSubmit`），滑块/拼图重新接管。
- 视图就绪判定改为看视图本身（已附着、可见、有宽高），不再因 `Dialog.isShowing()` 晚置位而放弃；不可用时转拼图方案，最后才提示手动。
- 验证成功（`ValidateResult` 成功回执或拼图窗口关闭）调用 `ServerGuard.onVerifySolved()`：清验证类接口冷却、解除全局限停、清空限流时间窗，下一轮立即继续。
- 只清验证造成的冷却；1009/102/400000040 的冷却保留，避免验证一过就回撞。

## 2.0.22（2026-12-12）

验证态与限流从「固定冷却」改为「逐级翻倍」，补上 `error 48`。

- 同一接口连续命中 1009：冷却 5 → 10 → 20 → 40 → 80 → 120 分钟封顶（原固定 5 分钟，12 日整夜因此累计 605 次）。
- 验证态：接口与全局 30 → 60 → 120 → 240 分钟封顶，验证没过不再每 30 分钟回来撞一次。
- `error 48 当前网络不可用` 归入 NETWORK：只停该接口 1 分钟，不升级、不触发全局限停。
- 连击计数持久化在 `runtimeInfo.json` 的 `serverGuard.interfaceStreak`，重启仍有效，上限 200 条；接口返回成功即清零。
- 12 日现场：07:30 起验证态，07:50–09:25 仅收 15 次、全天约 5.5K；详见 `docs/2.0.22-验证态与限流升级.md`。

## 2.0.21（2026-12-12）

补齐 3D26「不支持 rpc 调用」形态；2.0.20 的按调用方冷却与应答回放已在实机验证。

- 3D26「不支持 rpc 调用，不可重试」与 400000040 统一归入 UNSUPPORTED：庄园家庭任务不再白试 2 次，也不再刷两条失败 JSON。
- 实机 11:23:18 庄园命中 400000040，写入冷却键 `com.alipay.antiep.finishTask#scope#ANTFARM_ORCHARD|NORMAL`，其余 source 不受影响。

## 2.0.20（2026-12-12）

400000040 的冷却按调用方定位，冷却期回放原始错误应答，不再制造 JSON 异常。

- 400000040 冷却键由「接口名」改为「接口 + source + requestType」：`finishTask` 的 ANTFARM_ORCHARD 可用、antorchard 被拒，按方法名冷却会误封可用场景（实机 11:01 已复现）；解析不到 source 时只记日志不冷却。
- 冷却期桥返回触发冷却的那次应答（`serverGuard.interfaceBody`），不再返回 null：全仓约 600 处 `new JSONObject(...)` 不会因冷却抛栈，调用方按原有 1009/102/400000040/验证分支处理。
- 超 4KB 的应答不缓存，按剩余时长回放同类最小应答；冷却日志 10 分钟去重。
- `AntForestV2.collectEnergy` 增加 `getHasResult()` 兜底，`onResponse` 新增带请求参数的重载。

## 2.0.18（2026-12-12）

接口级冷却：命中过限制的接口在冷却期内直接跳过，不发请求。

- 冷却表持久化到 `runtimeInfo.json` 的 `serverGuard.interfaceCooldown`，上限 200 条，重启仍有效。
- 时长：限流 5 分钟、繁忙 30 分钟、不支持 rpc 12 小时、验证 30 分钟；命中时日志只记一条「⏸接口冷却」。
- 两个 RPC 桥入口（新桥 requestObject/requestRawEnvelope/newAsyncRequest、老桥 requestObject）统一短路；老桥删除「memo 含系统繁忙即置离线并可能重登录」的误判。
- `ThrottleRetry` 只对纯限流退避一次；空应答、繁忙、验证、不支持 rpc 立即返回。

## 2.0.17（2026-12-12）

限流与风控从「逐条重试」改为「分类限停」，运行日志不再刷屏。

- 1009「人气太旺」：单次只重试 1 次（原内部 3 次 × 外层 3 次，最坏 9 次请求）；5 分钟内 3 次即暂停全部任务 10 分钟。
- 102「系统繁忙」：按接口冷却 30 分钟，同一接口期间只记一条日志，不再内部重试。
- 400000040「不支持 rpc 调用」：不做无意义重试，每个接口 12 小时只记一条。
- 风控验证提示：全局限停 30 分钟，验证弹窗留给用户手动完成，冷却期不再自动过验证。
- 限停状态持久化到 `runtimeInfo.json`，进程重启后仍生效；限停期间跳过主任务检查，不再误判登录失效而跳登录页。

## 2.0.14（2026-12-12）

日志可读性、分类中文化与自动清理。

- 分类改中文：日志页的 tag 过滤条和每条日志前缀由 FOREST/FARM/… 改为「森林/庄园/会员/农场…」，未收录的 tag 原样显示。
- 正文可读化：SUCCESS/FAIL/TODO/IN_PROGRESS 等状态词显示为中文；接口调用与厂商请求/响应压成一行摘要（接口名 + 请求/返回大小），点开卡片可展开原文。
- 新增「只看关键」过滤：隐藏服务器时间、能量成熟时间、蹲点、请求头、参数、阶梯动作码等过程噪声。
- 运行日志默认进入「只看关键」；「全部」chip 常显且与关键态互斥，不再两个同时高亮。
- 关键视图继续过滤能量罩保护、炸弹卡、收取耗时、蹲点收取时差等每好友一行的过程记录。
- 多行异常堆栈、单行拼接的 RPC/错误 JSON 折成一行摘要（N 行 / 点开查看）；接口名跳过 v2、query 等泛词，常见接口显示中文。
- 源头降噪：服务器时间校准只在偏移变化 ≥1 秒时记一条（原先每个好友主页一行，单日 2.4 万条）；同一好友多个能量球只记一次成熟时间（原先 8 千条）。
- 抓包日志单文件轮转上限 64MB → 16MB，最多保留 1 份 .bak。
- 清理规则：普通日志保留 3 天、抓包保留 1 天；log 目录超过 96MB 从旧到新删；.bak 超过 24 小时删。触发点为进程启动、每轮执行结束、打开日志页。
- 日志页新增「日志管理」：显示宿主真实 log 目录占用与规则，点按立即清理（经本地 /fs/cleanlogs 通道在宿主侧执行）。

## 2.0.13（2026-12-12）

修复查看运行日志卡死/闪退，统一首页字号，更换桌面图标。

- 「查看运行日志」按轮展开时原把整轮上千条日志拼成一个 Text，主线程排版/绘制卡死触发 ANR（实测进程 RSS 1.9GB、ANR 堆栈停在 drawText）；改为单卡最多渲染最近 400 条，并显示「共 N 条」。
- 日志读取收紧：单类日志最多读尾部 8MB、最多保留 4000 条、单条正文 2000 字；首次加载与轮次锚点解析移到 IO 线程，打开日志页不再阻塞首帧。
- 修复 LogTailReader 初始加载与每秒轮询并发访问同一 ArrayDeque 导致的偶发 NPE（LogEntry 空引用，12-11 两次崩溃同签名）；poll/reload 加锁串行化。
- 首页「数据统计」的数值改用 body2，与「首页仪表盘」蓝色数值同字号（原先 headline1 偏大）。
- 桌面图标换成蚂蚁森林风格：绿色渐变底 + 支付宝官方树图标（含三颗能量球），新增自适应图标与 mdpi–xxxhdpi mipmap。

## 2.0.11（2026-12-11）

活力值浇水任务归入「需真人」，不再重复浇水与拉黑。

- 实测：普通 transferEnergy、带 chInfo_forestWater/from=feeds 的浇水、takeLookEnd 三种调用全部 SUCCESS，任务状态仍停在 TODO；该任务按「养绿植赢免单」活动页入口计数，脚本浇水不计入。
- isManualOnlyVitalityTask 改为所有 zhrw_ 前缀任务一律「需真人完成，已跳过」，避免启用浇水后每天被「兜底未生效」拉黑。

## 2.0.10（2026-12-11）

修复「活力值 → 今日累计奖励」大量任务被判失败并自动拉黑的问题。

- `AntForestV2.forestVitalityForge`判定顺序改为 浇水 → 能量雨 → 看一眼；原来看一眼优先，浇水任务永远走不到浇水分支。
- `isTakeLookVitalityTask`去掉 zhrw_ 前缀与「免费拿/绿植」标题兜底，只认 taskAccEffectiveType=EFFECTIVE_TASK 或非空 taskJumpUrl，避免把浇水、支付、投保、回收当外跳上报。
- `doForsetTaskList`的 TODO 分支新增两道前置：categorizationThirdLevel=Un_Effective（组件/邀请/连续天数）静默跳过；zhrw_ 且非可浇水任务每天只提示一次「需真人完成」，不再自动拉黑。
- `MiniGameVendorReporter.learnMode`加每日一次门限，消除 405/201001/404 探测噪音。

## 2.0.9（2026-12-11）

修复版本升级后「配置全开但模块仍跳过」的问题。

- UpdateMigrator.onVersionChanged 原用 model.getFields() 取字段，会新建一份默认字段并覆盖模型实例，导致运行时子开关全部退回默认值（金豆夺宝、小鸡睡觉等被判定未开启），而配置文件仍是用户设置。
- 改为清理 ConfigV2.INSTANCE.getModelFieldsMap() 里已加载的字段；验证：升级后金豆夺宝恢复执行、庄园正常写入定时睡觉/起床。

## 2.0.7（2026-12-11）

首页「数据统计」改成原版 VoltX 的三行摘要。

- 去掉「今日/本月/今年」表格和左右滑动分页，改为「2026年 / 12月 / 11日」三行「收、帮、浇」，与原版排版一致。
- 多账号不再靠滑动切换：点「切换账号」弹窗选择，默认仍为全部账号合计。
- 被水次数压成一行灰字，保留原有统计项。

## 2.0.6（2026-12-11）

legacy 存储按「可写内部存储根」放行，配置直接落在手机内部存储。

- `FileUtil.hasAllFilesAccess()`、`FileUtil.shouldUseMirrorMode()`、`PermissionUtil.checkFilePermissions()`增加 legacy 分流：targetSdk ≤ 29 且持有`READ/WRITE_EXTERNAL_STORAGE`即视为可写内部存储根，不再只认`Environment.isExternalStorageManager()`。
- 新增`FileUtil.canWriteInternalStorageRoot()`：在内部存储根真实写一个`.write_probe`再删除来判定可写（目录已存在时`mkdir`/`canWrite()`会按权限位误判），结果缓存，权限变化时由`refreshDirectories()`重置，不依赖被限制的隐藏 API。
- `PermissionUtil.checkFilePermissions()`的 legacy 分支要求真实写入通过，避免清单声明了 legacy 但系统没放行时误判为已授权。
- 首次启动不再跳「所有文件访问」专用页：targetSdk 29 直接申请普通存储权限，配置与日志写入`/voltx.xposed.quickenergy.next`，无需开关、无需 root。

## 2.0.4（2026-12-11）

`targetSdk`34 → 29，权限页恢复「文件和文档」行。

- 构建改为 targetSdk 29 并保留清单`requestLegacyExternalStorage="true"`：MIUI/HyperOS 权限页重新渲染「文件和文档」（即「所有文件访问权限」入口），与旧版 voltx 一致，便于排查。
- 实测：versionCode 2004、targetSdk 29、`READ/WRITE_EXTERNAL_STORAGE`已授予、`PRIVATE_FLAG_REQUEST_LEGACY_EXTERNAL_STORAGE`生效，权限页「文件和文档」为绿色对勾。

## 2.0.3（2026-12-11）

模块端不再依赖「所有文件访问」，更新后不会被系统重置。

- 配置与日志目录对齐旧版 voltx：有「所有文件访问」时直接写手机内部存储`/voltx.xposed.quickenergy.next`；未授权时自动退回`Android/media/voltx.xposed.quickenergy.next/mirror`，由`MirrorSync`与宿主对齐，功能照常，切换时按较新文件补齐。
- 新增宿主文件代理`/fs/manifest`、`/fs/read`、`/fs/write`、`/fs/delete`、`/fs/tail`（`hook/FileSyncHandler.java`），路径按 canonical 前缀校验，单次回传上限 4MB。
- 新增`util/MirrorSync.java`：5 秒三方差量同步，本地写入立即回传宿主，日志按偏移增量续传；令牌由宿主有序广播`com.eg.android.AlipayGphone.voltxnext.httpToken`下发，带 uid 白名单。
- 移除 root 恢复文件权限路线：`PermissionUtil.tryRestoreFilePermissionsByRoot`、`FilePermissionRestoreReceiver`、`RECEIVE_BOOT_COMPLETED`全部删除。
- 清单保留`MANAGE_EXTERNAL_STORAGE`声明：系统「所有文件访问」里能正常授予；设置页新增状态行，授权或撤销后自动切换目录，不依赖 root。
- 首页统计与仪表盘先`syncNow`，仪表盘每 3 秒续传`info.`/`farm.`日志；日志查看器进页与每秒轮询按偏移续传，不再显示「待获取」。
- 1v1 挑战：无对战记录时写`NO_BATTLE`状态行，首页显示「本轮无对战」；有记录时用`pvpStatus`兜底。

## 1.5.39（2026-12-10）

正式版；替代 1.5.39 测试版，GitHub 只保留正式 Release。

- 版本号 1.5.39 / versionCode 2026121001，构建`arm64-v8a`、`armeabi-v7a`、`universal`三个同签名包，最低 Android 8.0（API 26）。
- 自动加好友整体重做（`FriendAddModel`+`FriendAddRunner`）：
  - 来源扩到七路：AI 摸鱼、1v1、PK 榜、群好友（可选具体群）、其他功能好友、手机号/账号搜索、通讯录。
  - 「好友推荐 / 蚂蚁庄园排行榜 / 蚂蚁海洋排行榜 / 摆摊排行榜 / 甜品大战排行榜」五个开关合并为「其他功能好友」，采集仍一起跑，日志合并成一行合计，页面从十个来源开关减到六个。
  - 间隔改为固定值 0~1440 分钟（0 为连续加），不再随机；保留每日上限、失败暂停、当日失败封顶。
  - 新增打招呼文案自定义：多条用`|`分隔，随机取一条，自动拼「我是昵称，」，整条超 40 字截断。
  - 发送前条件：无头像、未实名（群好友不做此判定）、森林保护罩、性别未公开、指定性别（不限/男/女三选一）、对方森林总能量阈值。
  - 好友记录改为单行紧凑卡片（如`02:30:09 [账号1]✅ 用户7322 · AI摸鱼 · 已发送`），抓包原文、请求参数、响应体只写运行日志。
- 新增手机号 / 账号搜索加好友：`MobileRelationManagePBService.searchUser(SearchContactReqPB{searchString, scheme})`，名单文件`friendAddPhones.txt`；`scheme`传空与传`mobile`返回一致，只发一次请求；接口只认登录账号，昵称与 16 位 userId 返回 390「账号不存在」。
- 新增通讯录补充（好友设置页最下面整块）：通讯录好友开关、导入 TXT（自动去重与清洗`+86`/空格/`- `）、前缀生成 1000 个号码（默认`13980853`）、使用生成号码开关、只搜索不加好友、只加常用账号、清空通讯录（备用池保留）。文件`friendContacts.txt`、`friendContactsGen.txt`、`friendPhonePool.json`；常量`CONTACT_SEARCH_MAX_PER_RUN=300`、`CONTACT_SEARCH_GAP_MS=260`、`POOL_REFILL_PER_RUN=30`。
- 蚂蚁森林新版保护地任务：`bizInfo.taskJumpUrl`含`180020010001247580`时先按`projectId`、`source`调`queryTreeForExchange`访问兑换页，再走完成流程，覆盖「去保护玉树东仲保护地」「去了解无斑雨蛙保护」。
- 蚂蚁农场新增自动收果树、自动种果树（`AntOrchardAutoHarvest`），种树依赖收树，未开收树时不生效。
- 金豆新增浮动金豆收取（`com.alipay.goldenbean.collect`）与每日求签夺宝（`com.alipay.goldenbean.fortuneDraw`），按`Status.flagToday`当日幂等；签到/弹窗/任务三开关全关时仍执行一次主页日常（`processDailyEntry`），乐园、矿工等玩法不再漏掉浮动豆与求签。
- 新增`Log.detail`：详细日志只写运行日志，不进模块分类文件与总记录，解决分类页被长文本刷屏。
- 修复「强制执行没反应」：`TimeUtil.sleep`改分段（每 200ms 检查代际）、`stopTask`对执行线程`interrupt()`、`startTask(force)`先`waitForIdle(3000)`等执行槽让出，并清掉加好友间隔门槛（`FriendAddRunner.clearIntervalGate`）。
- 修复关掉「群好友」开关仍加群好友：`FriendAddModel.syncSwitchesFromDisk`执行前按磁盘账号配置校正布尔、整数、字符串字段。
- 修复收好友能量漏收与「手速太快」：限流文案命中后先冷却再重试（高峰 4500+0~3000ms、平峰 2500+0~2000ms）；已删好友返回 302 时`forest::notFriend::<userId>`当日标记跳过；响应缺`now`时放弃本轮该好友，不再抛异常打断整轮。
- 修复好友清理抢占收能量高峰：非强制执行时 7:00–7:30 跳过本轮扫描，不写当日标记。
- 修复服务端异常响应缺字段导致的崩溃与静默失败：森林浇水（无`resultCode`）、阅读任务与宝箱（无`data`/`treasureBoxVo`）、多多种树道具（无`recentExpireTime`）、包裹游历、芭芭农场、小镇签到与收金、消费金、金豆任务列表，统一改`optXxx`并补空值判断。
- 修复包裹游历未报名时先发奖必然失败：按`canAccess`与`needSignUp`决定先报名还是先补发。
- 修复其他任务连续提交被限流：任务之间补 1.5~2.5 秒随机间隔。
- 修复芝麻粒游乐记 / 体育游乐记「假运行」：状态为`INITIALIZE`时明确提示「该账号还没有开始玩，请先在支付宝打开玩一次（走到第一站）再执行」。
- 红米 K60 Pro 真机验证：来源合并与开关生效、固定间隔、强制执行接管、性别三选一、好友记录单行化、手机号搜索命中（`13618905500`→`2088802689541335`，对方返回 363 账号侧限制）、通讯录导入（4 行清洗成 3 条）/ 生成（1000 行 12KB）/ 只搜索入池 / 清空（备用池保留）、森林限流冷却、非好友跳过、保护地任务完成。
- 应用内更新说明、README、免责声明、已知问题、模块功能与实现文档同步到 1.5.39 正式版。
- 公开仓库不包含签名、口令、证书、账号、设备标识、原始抓包、真实日志与本机路径。

## 1.5.38（2026-12-07）

正式版；替代 1.5.38-beta3 / beta4，GitHub 只保留正式 Release。

- 版本号 1.5.38 / versionCode 2026120701，构建`arm64-v8a`、`armeabi-v7a`、`universal`三个同签名包，最低 Android 8.0（API 26）。
- 芝麻粒游乐记：`SesameDog`前进返回`showTaskPopup=true`时，解析`taskPopupInfo`，按标题里的秒数（如「浏览商品5秒」）调用`preDone → 停留 → done`，完成后继续前进，不再被「前方道路需要通行证」卡住。
- 新增`SesameDog.autoDoTask`开关（默认开）：自动完成活动任务弹窗；`eventInfo`关卡事件只记录，不再误当成任务上报。
- 体育游乐记：新增`SesameSports.autoDoTasks`开关（默认开）与`maxTaskPerRun`保护（默认 20，1–40）。
- 体育任务中心自动完成`BROWSE_PAGE`（浏览商品 5/15 秒）与`LINK_CLICK`（点击类）任务；按`taskData.browseTime`停留后上报`done`，完成后刷新任务中心并领取新完成任务的体力。
- 任务完成沿用抓包确认的接口：`mtop.alisports.messi.taskcenter.preDone`+`mtop.alisports.activity.taskcenter.done`，请求体只有`taskId`。
- `BROWSE_EXTERNAL_PAGE`（外部页面/浏览广告）、`MINI_APP_INDEX_VISIT`（从支付宝首页回来）、`GOODS_AD_ITEM_ORDER_TASK`（下单）、`CLAM_PLAY`/`MINING_PLAY`（连续多日游玩）不自动硬做；前两类直接调`done`会返回`NOT_SUPPORT_CURRENT_REQUEST`，需要目标页面自己上报，模块只在日志中提示手动完成。
- 新增「好友 / 自动加好友」：从 PK 榜、1v1、AI 摸鱼三个来源递归抓取支付宝 userId，排除自己、已有好友和当日已添加用户后逐个发起好友申请。
- 三个滑杆控制阀：每天从几点开始加（0–23，默认 0）、失败后暂停（1–5 分钟，默认 2）、当日失败达到几次停止（1–10 次，默认 5）。
- 好友失败后按设定分钟数暂停并重试同一目标；达到当日失败阈值立即停止；成功一个后随机间隔约 3–8 秒；候选与状态分别写入`friendAddCandidates.json`、`friendAddState.json`。
- 修复`ConfigV2`新字段没有 baseline 时永不写入；修复`IntegerModelField`滑杆标记与`MiuixSettingsActivity`的`SliderPreference`分支；修复`FriendAddRunner`只识别`userId`、漏掉 1v1`defenderId`/`attackerId`的问题。
- 修复「芝麻粒游乐记」`SesameDog`未注册到`ModelOrder`；修复「体育游乐记」`SesameSports`只接受`DOG_HOME`；修复`MtopSender`对 alisports 裸字符串`data`的解析。
- Mi 10 真机验证：
  - 芝麻粒游乐记任务`38973`（浏览商品5秒）`preDone`/`done`均成功，随后前进到站点进度 35，再按服务端当日上限暂停。
  - 体育游乐记自动完成`38270`（9,000体力）、`34080`（3,000体力）、`37059`（2,000体力，浏览15秒）三个`BROWSE_PAGE`任务，`LINK_CLICK`的`39890`、`38132`也进入已完成；共领取 5 个任务 16,000 体力，活动体力从约 7,300 回到 23,300。
  - 自动加好友抓到 1v1 对手 1 个、AI 摸鱼 50+ 个 ID；`addFriendRequest`仍返回`1009 您的设备可能存在风险`，按控制阀停止，不绕过风控。
- 应用内更新说明、README、免责声明、已知问题、模块功能与实现文档同步到 1.5.38 正式版。
- 公开仓库不包含签名、口令、证书、账号、设备标识、原始抓包、真实日志与本机路径。

## 1.5.38-beta4（2026-12-07）

测试版，已被 1.5.38 正式版替代，GitHub Pre-release 与 tag 已删除。

- 版本号 1.5.38-beta4 / versionCode 2026120610，构建`arm64-v8a`、`armeabi-v7a`、`universal`三个同签名包。
- 芝麻粒游乐记：`SesameDog`前进返回`showTaskPopup=true`时，解析`taskPopupInfo`，按标题里的秒数（如「浏览商品5秒」）调用`preDone → 停留 → done`，完成后继续前进，不再被「前方道路需要通行证」卡住。
- 新增`SesameDog.autoDoTask`开关（默认开）：自动完成活动任务弹窗；`eventInfo`关卡事件只记录，不再误当成任务上报。
- 体育游乐记：新增`SesameSports.autoDoTasks`开关（默认开）与`maxTaskPerRun`保护（默认 20，1–40）。
- 体育任务中心自动完成`BROWSE_PAGE`（浏览商品 5/15 秒）与`LINK_CLICK`（点击类）任务；按`taskData.browseTime`停留后上报`done`，完成后刷新任务中心并领取新完成任务的体力。
- 任务完成沿用抓包确认的接口：`mtop.alisports.messi.taskcenter.preDone`+`mtop.alisports.activity.taskcenter.done`，请求体只有`taskId`。
- `BROWSE_EXTERNAL_PAGE`（外部页面/浏览广告）、`MINI_APP_INDEX_VISIT`（从支付宝首页回来）、`GOODS_AD_ITEM_ORDER_TASK`（下单）、`CLAM_PLAY`/`MINING_PLAY`（连续多日游玩）不自动硬做；前两类直接调`done`会返回`NOT_SUPPORT_CURRENT_REQUEST`，需要目标页面自己上报，模块只在日志中提示手动完成。
- Mi 10 真机验证：
  - 芝麻粒游乐记任务`38973`（浏览商品5秒）`preDone`/`done`均成功，随后前进到站点进度 35，再按服务端当日上限暂停。
  - 体育游乐记自动完成`38270`（9,000体力）、`34080`（3,000体力）、`37059`（2,000体力，浏览15秒）三个`BROWSE_PAGE`任务，`LINK_CLICK`的`39890`、`38132`也进入已完成；共领取 5 个任务 16,000 体力，活动体力从约 7,300 回到 23,300。
- 测试版说明：本版只用于验证任务自动完成与两个游乐记，不替代 1.5.37 稳定版；确认稳定后再转正式版。

## 1.5.38-beta3（2026-12-07）

测试版，尚未转为正式版；发布为 GitHub Pre-release。

- 版本号 1.5.38-beta3 / versionCode 2026120609，构建`arm64-v8a`、`armeabi-v7a`、`universal`三个同签名包。
- 新增「好友 / 自动加好友」：从 PK 榜、1v1、AI 摸鱼三个来源递归抓取支付宝 userId，排除自己、已有好友和当日已添加用户后逐个发起好友申请。
- 新增三个滑杆控制阀：
  - 每天从几点开始加：0–23 点，默认 0（不限制）；
  - 失败后暂停：1–5 分钟，默认 2；
  - 当日失败达到几次停止：1–10 次，默认 5。
- 失败后按设定分钟数暂停并重试同一目标；达到当日失败阈值立即停止；成功一个后随机间隔约 3–8 秒。
- 好友候选写入`friendAddCandidates.json`，当日失败/成功/已添加状态写入`friendAddState.json`，跨进程和跨天可恢复。
- 修复`ConfigV2`新字段没有 baseline 时永不写入的问题；设置页开关和三个滑杆保存后已真机确认写入`config_v2.json`。
- 修复`IntegerModelField`滑杆标记与`MiuixSettingsActivity`的`SliderPreference`分支；三个好友阈值使用滑杆而不是文本输入。
- 修复`FriendAddRunner`只识别`userId`字段的问题：1v1 的`defenderId`、`attackerId`等对手字段现在也能抓到；同时兼容 JSON 数字类型的 userId。
- 修复`XHelpers.callMethod`外层包装导致好友 RPC 失败原因不可见的问题；日志现在会输出真实`RpcException`。
- 修复「芝麻粒游乐记」`SesameDog`未注册到`ModelOrder`；真机已能加载并前进。
- 修复「体育游乐记」`SesameSports`只接受`DOG_HOME`的问题；现在同时接受`DOG_HOME`和`APPLET_HOME`。
- 修复`MtopSender`对 alisports 裸字符串`data`的处理：`obtainPlayState`返回`"PLAYING"`等字符串时不再解析成 null。
- Mi 10 真机验证：芝麻粒游乐记前进成功、体育游乐记体力刷新与前进成功；自动加好友抓到 1v1 对手 1 个、AI 摸鱼 50+ 个 ID；`addFriendRequest`仍返回`1009 您的设备可能存在风险`，按控制阀停止，不绕过风控。
- 测试版说明：本版只用于验证好友功能与两个游乐记，不替代 1.5.37 稳定版；确认稳定后再转正式版。

## 1.5.37（2026-12-06）

- 版本号升级到 1.5.37 / versionCode 2026120606；关于页更新说明同步为本版 10 条。
- **修复体育游乐记（乐游记）未注册**：`SesameSports`加入`ModelOrder`；修复前源码存在但运行时不实例化，OTHER 分组无任何日志。
- 三个 ABI 包重新签名：`arm64-v8a`、`armeabi-v7a`、`universal`，同一签名可覆盖升级。
- 新增 1.5.37 模块功能与实现、FPA/ABI 适配、真机验证、优化与修复说明。
- 新增“手动加好友抓包”流程说明：只由用户手动添加一次测试好友，模块抓取请求/响应，不自动发起请求；真机被支付宝`1009`风控拦截，未发出成功申请。
- 真机确认体育游乐记授权换 token 成功，`pageroute`返回`APPLET_HOME`，按保护逻辑暂停；游戏中心 180 秒试玩任务请求已抓到，未执行真实游玩或伪造进度。
- README、Release、SECURITY 与公开文档移除本地归档路径；源码、APK、日志只在本机按版本归档。
- 公开仓库继续排除签名、口令、证书、账号、设备标识、原始抓包与真实日志。

## 1.5.36（2026-12-06）

- 按 ABI 拆分为`arm64-v8a`、`armeabi-v7a`、`universal`三个签名包，统一由`scripts/build-release.ps1`构建、zipalign、签名、verify。
- 默认版本号改为 1.5.36 / versionCode 2026120605；关于页更新说明同步为本版 10 条。
- 保留`minSdk 26`（Android 8.0），targetSdk 34，compileSdk 37。
- 核查 FPA 3.8：`fun.fpa`、versionCode 38、minSdk 30、targetSdk 36；模块`module.prop`API 102、单 Java 入口、scope 仅支付宝，可被 FPA 3.8 读取，但 FPA 3.8 不能安装到 Android 8.0。
- Android 8.0 未 root 设备继续使用 LSPatch / NPatch；Android 11+ 可用 FPA 3.8。
- 好友能力探测保留：确认`SocialSdkContactService.addFriend(Bundle)`、`addFriendBatch`、`addFriendDialogBatch`、`acceptFriendRequest`存在；底层`MobileRelationManagePBService.addFriendRequest`，`bizType=9`。
- 好友自动添加仍未接入：没有目标名单、频率限制和风控策略，本版不发起任何好友请求。
- 新增 1.5.36 模块功能与实现、FPA/ABI 适配、真机验证、优化与修复说明、免责声明与安全边界文档。
- 归档三个 ABI 包、SHA256、源码 zip、patch 与真机日志到本机，不进入公开仓库。
- 公开仓库排除签名、口令、账号、设备标识、本机路径与真实日志。

## 1.5.35（2026-12-06）

- 适配 LSPatch / NPatch 本地模式与内嵌模式：保持 libxposed API 102、单 Java 入口，未 root 环境可用。
- 移植 GR 2.0.4 跳转/游戏任务引擎，支持约 0.3 元档游戏中心任务与真实行为上报。
- 金豆夺宝新增“常用来访”：首页入口重访触发服务端自动发豆，当日去重。
- 蚂蚁庄园爱心捐赠任务支持领取高级饲料奖励，不再把`HEART_DONAT`一律跳过。
- 满饲料判定改为可开关：关闭时默认余量 90g 并折叠设置；开启可调余量，`0`表示不限制领取。
- 开启自定义满饲料阈值时弹窗警告“超仓损失”，需二次确认后才生效。
- 新增“小鸡乐园｜三毛/跳转任务增强(GR)”开关，可单独关闭跳转任务引擎。
- “解除登录账号数限制”“保持唤醒”从账号配置迁移到扩展功能，改为模块级全局生效。
- 新增好友能力探测：只枚举支付宝好友相关类方法，不发起任何好友请求，为后续适配留接口。
- 版本号 1.5.35 / versionCode 2026120604。

## 1.5.34（2026-12-06）

- 小程序全通道抓包整包移植 GR`MiniProgramCaptureHook`：OkHttp HTTP/WebSocket、Ariver WebSocket/JSAPI/RPC、H5 传输层、宿主`HttpManager`/`HttpWorker`、RV/XRiver、`HttpURLConnectionImpl`、Android/UC WebView。
- 新增`XposedHelpers`兼容层，扩展`XposedBridge.hookAllMethods`/`hookAllConstructors`与`XC_MethodHook.MethodHookParam.method`。
- 抓包记录改用`Log.capture`，游戏自动抓包不再要求同时打开调试日志；`ApplicationHook`不再安装旧`MiniGameWsHook`/`MiniHttpBridgeHook`。
- 庄园顺序改为：饲料任务列表 → 满料游戏改分 → 好友/召回/喂鸡/厨房 → 做面包；游戏改分前移到 AI 厨房之前，避免厨房先消耗饲料。
- 新增`processFeedTaskLists()`：先做/领饲料任务；槽满时不再重复拉 FINISHED 列表。
- 新增`isFoodStockFull()`：按`foodStockLimit - 90g`判定满料，兼容 1750/1800、1770/1800。
- 新增`ensureFarmGameCompletedBeforeConsume()`：改分最多 3 次，每次失败间隔 1500ms；三次失败本轮停止做面包/厨房消耗。
- `recordFarmGame(GameType)`改为返回`boolean`，失败可重试；做面包前再次复核改分。
- 饲料不足只跳过改分与做面包/厨房消耗，不影响其他能获取饲料的任务。
- 公开仓库从 Git 历史清除本地签名材料与口令说明；签名口令只从本地环境变量读取。
- `BUILDING.md`、`scripts/README.md`、`CHANGELOG.md`移除密钥文件名、alias 与明文口令。
- 从`4679287^`恢复 42 个旧 docs，账号昵称脱敏为「账号A/账号B/账号C」。
- 1.5.33 Release 删除 Windows/Linux 校验命令块；1.5.34 Release 参照 GR/M 排版，增加`.apk.sha256`资产。
- 版本号 1.5.34 / versionCode 2026120603。

## 1.5.33（2026-12-06）

- 首页「重启支付宝」改为图标按钮，点击先弹窗说明功能与风险，确认后才强停并拉起支付宝。
- 切号账号列表支持长按右侧三横杠上下拖动排序，勾选账号按列表从上到下顺序执行，松手即保存。
- 关于页新增「VoltX-Next」公开仓库链接；「上游分支源码」改为「上游分支」。
- 森林背包道具改为`pageQuery + hasMore/nextCursor`翻页拉全，修复能量雨卡、翻倍卡、双击卡排在第二页之后不被使用。
- 庄园抽抽乐兑换列表按`hasMore/hasNext`+`nextStartIndex`最多翻 10 页，合并后再按价格排序兑换。
- 饲料领取奖励量优先取`canReceiveAwardCount`，修复部分任务实领奖励却记录 0g 的问题。
- 庄园新增「消耗饲料做面包」：剩余饲料默认 900g、可配 0–1800g，≥1710g 关闭；支持最早制作时间；放在所有消耗饲料任务之后，只做一批不补领饲料。
- 家庭任务新增「任务完成(含请客3次)」：按`rightsTimes/rightsTimesLimit`循环申报并领取亲密度，不消耗美食、不真实请客。
- 请客和喂食过滤小鸡大厨`AIKitchen`菜品，避免「食谱未配置」错误提交触发访问被拒绝。
- 步数同步兼容 10.8.x/12.12.x：静态工厂失效时从`healthcommon.obfuscated.c.a`取 RpcManager 单例；10.6.x 原逻辑保留。
- 海洋摸鱼自动收取心动小鱼被点赞能量，并清理红点；解救日志注明从哪位好友手上解救。
- 森林抽抽乐活动最后一天，未开启自动抽奖也强制抽完剩余次数。
- 小鸡大厨新增精通度兜底：新组合做尽后，按风味手帐最高分从第 50 名往第 1 名倒序选可做且未满分的菜，避免只按库存最多三种空耗食材。
- 拼图验证移植 GR 2.0.4 方案：完整图与缺口图对比、成功位置统计、样本归档。
- 版本号 1.5.33 / versionCode 2026120602。

## 1.5.32（2026-12-06）

- 新增「翻倍卡 | 智能使用」：按 Notatat 规则替换/接续倍率卡，每日最多 10 次，可配置各倍率接替前上限、2 倍终点与使用方案。
- 原「连续兑换使用道具卡片」拆分为独立开关：双击卡、隐身卡、翻倍卡、保护罩；保护罩剩余小时数改为 0–168，0 表示不使用。
- 移植游戏中心赚现金（P2E）任务、平台任务与乐豆/抽金币，分时段执行；新增「我的快递 | 包裹游历裹粒橙」。
- 切号账号列表增加复选框，只有勾选账号参与切号；取消勾选写入排除列表，不再被模块自动补回。
- 切号设置独立成页，账号显示名称、输入仍为 UID；等待间隔/轮次/免打扰/定时/最终保持折叠收纳。
- 配置页支持长按删除账号；无法登录或已不存在的账号标红，二次确认后支持强制删除。
- 首页右上角新增「重启支付宝」按钮。
- 修复好友已有成熟能量但服务端`canCollectEnergy=false`且无未来解锁时间时被跳过导致的漏收。
- 修复庄园自营项目（SOLDBY）捐蛋未带`batchId/projectId/targetId`导致的「没有指定标的物」失败。
- 修复会员任务接口缺少`taskModuleList`时抛`JSONException`中断整轮任务。
- 版本号 1.5.32 / versionCode 2026120601。

## 1.5.12（2026-11-14）

- 抓包日志上限 64MB 滚动。
- 首页组队/芭芭农场信息与进度补齐。
- 森林乐园自动领取游戏奖励。
- 替换应用/关于页图标。
- versionName 1.5.12 / versionCode 2026111210。

## 1.5.11（2026-11-13）

- 扩展功能新增 AI 对话聊天界面。
- 支持 AI 聊天与控制指令。
- versionName 1.5.11 / versionCode 2026111209。

## 1.5.10（2026-11-13）

- 分类日志按模块严格分流，森林/庄园/好友/保护/物种/海洋互不混写。
- 总记录置顶，其他记录移到最后。
- versionName 1.5.10 / versionCode 2026111208。

## 1.5.9（2026-11-13）

- 好友清理新增日均收取过低阈值（统计满7天）。
- 待删除名单长按加入白名单/跳转好友统计。
- 日志其他记录移到模块记录最后。
- versionName 1.5.9 / versionCode 2026111207。

## 1.5.8（2026-11-12）

- 删除数据统计重复组队今日统计。
- 首页组队改为森林任务后按需切换组队模式读取。
- 关于页支持滚动。
- 日志页其他记录移到运动记录下。
- 抓包记录 256MB 滚动覆盖。
- 补齐 Xu 种花/青春特权/其他任务等模块。
- versionName 1.5.8 / versionCode 2026111206。

## 1.5.7（2026-11-12）

- 修复好友统计周收被误清零，总收=历史周+本周。
- 好友统计支持按账号/全部账号查看。
- 修复控制台进程读错好友统计文件。
- 补齐首页 PK 榜/芭芭农场/组队合种，移除保护罩好友。
- 无纸阅读同步 1.6.0 优化。
- 抓包同步 Xu 3.4.0 完整小程序 hook。
- 关于页新增授权说明/特别说明/免责声明。
- versionName 1.5.7 / versionCode 2026111205。

## 1.5.6（2026-11-11）

- MTOP capture hook 增加 ClassLoader 动态监听。
- 真机验证 hook 已安装，但模板 Builder 仍未捕获，MTOPCONTEXT_INIT_ERROR 仍存在。
- versionName 1.5.6 / versionCode 2026111204。

## 1.5.5（2026-11-11）

- 补宿主 MtopBuilder 捕获 hook，修复芝麻粒游乐记/体育游乐记 MTOP 初始化失败。
- 兜底 hook 静态 Mtop.build。
- versionName 1.5.5 / versionCode 2026111203。

## 1.5.4（2026-11-11）

- 移植 上游分支 1.5.8 小鸡大厨、厨房任务、自动做美食。
- 优化用美食喂鸡：未配置食谱当天不重复发送。
- 配置页账号左滑删除配置/状态/备份，删除前检查宿主进程锁。
- 更新应用内说明。
- versionName 1.5.4 / versionCode 2026111202。

## 1.5.3（2026-11-11）

- 好友统计日收对齐烟尊版。
- 好友统计周收/总收对齐上游分支 1.5.7。
- 修复收取能量但好友统计为 0。
- 跨周结算/跨天清零，旧数据自动迁移去重。
- versionName 1.5.3 / versionCode 2026111201。

## 1.5.2（2026-11-11）

- 移植动物伙伴跨区域派遣、跨区域地图切换与保护证书。
- 补入 1.5.7/GR 任务细节。
- 更新应用内更新说明。
- versionName 1.5.2 / versionCode 2026111103。

## 1.5.1（2026-11-11）

- 移植庄园雇佣 NPC/预置 NPC（上游分支 1.5.7）。
- 移植芝麻粒游乐记、体育游乐记（Xu 3.4.0）。
- 移植 MTOP 主动请求与 alisports 授权。
- 应用主图标替换为烟尊版 logo。
- versionName 1.5.1 / versionCode 2026111102。

## 1.5.0（2026-11-11）

- 组队优先开启/关闭后保持目标模式，不在任务结束自动切回。
- 好友统计每次收取立即落盘，修复收能量但统计为 0。
- 好友统计增加 ID、日收、被水/浇水次数和排序。
- 1v1 仪表盘按账号过滤。
- 切号重载延迟重试。
- 抓包页只读 4MB，修复 K60 闪退；运行日志降噪。
- AntBookRead 可选字段解析修复。
- 版本号 1.5.0 / 2026111101。

## 1.4.2（2026-11-09）

- 好友删除后清理待删除名单、好友统计和单向好友列表。
- 周偷取过低好友需统计满 7 天才删除。
- 1v1 仪表盘按账号过滤，切号刷新。
- 切号重载未完成时延迟重试，减少必须重启支付宝。
- 抓包页只读 4MB，修复 K60 打开抓包闪退。
- AntBookRead 可选字段解析修复；动物竞猜网络异常降噪。
- 版本号 1.4.2 / 2026110903。

## 1.4.1（2026-11-09）

- 抓包日志页只读尾部 16MB，降低卡顿/OOM。
- 整轮开始新增「本轮启用任务」日志，便于排查任务未执行。
- 首页数据统计去掉重复「浇水」行，只保留收/帮/浇/被水次数。
- 首页移除重复的日志入口，组队合种合并到数据统计。
- 日志页「总记录」移到最上方。
- 关于「应用更新说明」改为弹窗显示更新内容。
- 仪表盘 PK/1v1/农场/保护罩固定显示，无数据时显示待获取。
- 版本号 1.4.1 / 2026110902。

## 1.4.0（2026-11-09）

- 首页去重：移除仪表盘森林数值和「今日数据汇总」，统一看数据统计。
- 日志记录合并：分类记录/模块记录合成一个「记录」区域，每行增加写入开关。
- 全局配置保存只写全局覆盖层，不改账号独立设置。
- 全局配置页好友选项合并所有账号好友；账号配置页只显示当前账号好友。
- 设置页移除「待删除好友」重复入口。
- 关于应用增加 M/GR/Xu/AG/XR/XR频道链接、感谢与免责条款。
- 好友统计长按移除庄园字样。
- 版本号 1.4.0 / 2026110901。

## 1.3.0（2026-11-08）

- 好友统计按账号隔离：`config/<uid>/friendWatch.json`，只显示当前账号好友。
- 好友统计「总收」改为每次收取实时累加，修复一直为 0。
- 好友森林/资料改用烟尊版验证过的`saId=10000007&qrcode=.../www/home.html`与`appId=20000166&actionType=profile`。
- 好友统计移除蚂蚁庄园按钮，新增复制好友 ID。
- 整轮任务结束提示切换账号（日志 + 气泡各一次）。
- 运行/抓包/异常日志查看上限从 500 条提升到 20 万条 / 256MB。
- 版本号 1.3.0 / 2026110805。
- 新增 1.3.0 新增功能与使用说明（历史文档未随仓库保留）。

## 1.2.2（2026-11-08）

- **全局模式改为分层配置**：先加载本账号`config/<uid>/config_v2.json`，再应用`global_config_v2.json`里的“全局覆盖字段”；账号有值、全局未覆盖时保留账号值。
- 账号模式只加载本账号配置，不应用全局覆盖。
- 新增「配置 → 默认 → 全局配置」编辑页：只把修改过的字段写入全局覆盖文件，账号与全局两个文件互不整份覆盖。
- 版本号：1.2.2；versionCode：2026110804。
- 新增 [全局配置模式说明](docs/全局配置模式说明.md)。

## 1.2.1（2026-11-08）

- 版本号更新为 1.2.1（versionCode 2026110803）。
- 好友统计深链改为通用 H5 容器`appId=20000067`+`<appId>.h5app.alipay.com`，好友资料改用`appId=20000289&actionType=profile`。
- 「配置 → 默认」下新增「全局配置」入口，可一次性编辑所有模块。
- 风控提示改为只记录/通知、不主动关闭模块。

## 1.2.0（2026-11-08）

### 新增

- **包名**改为`io.github.lovesky.sesame`，全新安装；配置目录仍为`sesame-VoltX-Next`，可自动读取旧目录配置。
- **全局/账号配置模式**：每个账号可单独选择「使用全局配置」。全局模式共用`global_config_v2.json`，适合多个账号统一设置；关闭则使用账号自己的`config/<uid>/config_v2.json`。
- **任务线程数**：核心线程数可设 1~16，最大为核心×3；默认自动。设置超过 2 会提示容易异常。
- **森林炸弹能量阈值**：`>0`忽略低于阈值的炸弹能量球，`=0`不偷有炸弹卡的好友，`<0`全部收取。
- **启动同步今日能量**：冷启动完成后即查询服务端能量明细，刷新首页「收」数值。
- **旧日志导入**：首次安装把`sesame-M`/`sesame`（GR）/`Sure-Xu`当天日志追加到本模块当天日志。
- **游戏抓包**：总开关开启后自动抓包；手动「游戏抓包监控」用于重点监控。请求、响应、无响应都会写入 debug 日志。
- **开关自动复位**：单向好友删除执行后自动关闭删除开关；好友清理真正执行后自动回到「仅预演」。
- **健康岛自动选礼品**：可自动抓取可兑换礼品的 ID 与名字并写回配置。
- **版本升级清黑名单**：每个版本首次启动清空任务黑名单与自动拉黑记录，并抑制当天预置回填。
- **强制执行**：执行按钮旁新增红色强制按钮，二次确认后清空当日执行标记并重跑当前分组任务（保留计数与黑名单）。
- **风控提示模块**：服务端返回风险/验证提示时只记录并提示用户手动关闭对应模块，不再主动关闭。
- **模块日志分类**：新增总记录 + 好友/保护/物种/海洋/会员/农场/新村/运动模块记录。
- **模块跳转**：分组页顶栏新增「打开支付宝页面」按钮；好友统计深链改为`h5app.alipay.com`，好友资料改用`appId=20000289&actionType=profile`。

### 修复

- 好友统计长按深链森林/庄园`hybrid.alipay-eco.com`导致的`ERR_CONNECTION_FAILED`。
- 好友资料空白页。
- 启动能量同步早于 RPC bridge/模型 boot 导致必失败。
- 强制执行的执行槽时序与清理范围。

## 1.1.0（2026-11-08）

### 修复

- 兼容导入 上游分支 1.5.3 / 上游分支 / 旧版 VoltX-Next 导出的`config_v2.json`：自动识别`modelFieldsMap`、`data.modelFieldsMap`和纯 model 映射三种结构，并把旧版`AntForestV2.deleteFriend*`字段迁移到`FriendCleanupModel`。
- 好友删除失败重试：间隔 1~10 分钟、最多 1~5 次，达到上限后当天不再尝试；间隔/次数可配置。

### 优化

- 游戏抓包改为手动会话：打开「游戏抓包监控」后去玩游戏，后台学习协议；关闭即停止。总开关与监控开关分开。
- 当天日志不设大小上限、不滚动覆盖；只在新的一天第一次调度时清理前一天旧日志。
- 交易/履约类任务不再走“不申报”旁路，统一尝试`doFarmTask`申报；失败仍走自动黑名单/重试生命周期。
- 好友统计长按好友名字：可进入好友森林、蚂蚁庄园、好友资料（`alipays://`深链）。
- 软件名改为 **VoltX-Next**（applicationId、配置目录仍保持`io.github.aw1y2z.sesame.lovesky`/`sesame-VoltX-Next`不变）。
- versionName：`1.1.0`；versionCode：`2026110801`。

### 参考仓库

- 对比 Xu、上游分支、上游分支、XRadiant、上游分支：好友清理、好友统计、金豆/庄园/森林任务等已有功能不重复加入；本版先合入 Xu 的「单向好友管理」「动物竞猜」「消费金」「本地主题替换」「视频红包查询」「理财稳当当」「天天赚现金」「好运卡状态」「实体红包查询」「健康岛碎片兑换」「商家服务」，配置兼容与抓包/日志能力，其余差异功能在后续版本继续评估。

## 1.0.2（2026-11-07）

修复好友清理“开着但不动”的问题。

- 手动在「好友」分组点「执行」时，强制忽略“今日/本周已扫描”标记，立即重新扫描。
- 关闭/开启「仅预演」后，下一次运行会自动重新扫描，不再被当天旧标记挡住。
- 因为已扫描而跳过时，运行日志会明确提示原因，不再静默结束。
- versionName：`1.0.2`；versionCode：`2026110703`。

> 原因：1.0.1 及之前版本用`lastDailyScanDate`/`lastWeekScanKey`去重；02:39 预演扫描过后，当天 14:00/14:05 再执行会被判定“今天已扫描”而直接返回，日志只有 13ms 的“执行开始/结束”，看起来像没生效。

## 1.0.1（2026-11-07）

可与原版 **上游分支 / 上游分支** 共存安装。

### 共存相关

- applicationId 改为`io.github.aw1y2z.sesame.lovesky`，与原版`io.github.aw1y2z.sesame`不同。
- 配置/日志目录改为`sesame-VoltX-Next`，不再读写原版的`sesame-M`目录。
- 广播 action、通知渠道、阅读任务 SharedPreferences、HTTP 调试端口（18080）全部加 VoltX-Next 命名空间，避免与原版互相触发/抢占。
- versionName：`1.0.1`；versionCode：`2026110702`。

> 两个模块可以同时安装；但不要同时启用（否则会同时对支付宝执行任务，可能重复收取/重复操作）。

## 1.0.0（2026-11-07）

更名 **VoltX-Next**，版本号重新从 1.0.0 开始；versionCode 仍用日期递增（`2026110701`），保证可覆盖安装。

### 新增 / 调整

- 软件名称改为 **VoltX-Next**（桌面名、通知栏标题、首页标题、APK 文件名）。
- 好友清理从「森林」配置页拆出，成为独立的 **好友** 分组，与森林 / 庄园 / 金豆等分组并列。
- 「仅预演」现在会保存待删除好友名单，可在好友清理页「查看待删除名单」或设置页「待删除好友」查看。
- 待删除名单中的好友名字统一加 **（待删除）** 后缀，并显示命中原因与预演时间。
- 移除支付/交易类任务的「永久拉黑」特殊处理：改为普通自动黑名单生命周期（可自动解禁重试），并清空相关预置黑名单。
- 新增「游戏任务自动抓包」：开启后学习小程序游戏上报协议（gamesapi2 的 taskReport），对可重放的游戏用模块自己的登录 + 上报流程自动完成；当前用于金豆乐园等能拿到游戏 appId 的场景。

### 构建

- versionName：`1.0.0`
- versionCode：`2026110701`
- 签名：本地签名密钥（不入库）

## 1.5.3-friendcleanup（2026-11-06）

基于 上游分支 1.5.3。

### 新增

- 好友清理总开关，默认关闭。
- 保护罩条件：好友保护罩剩余时间超过设定小时数时删除，每天扫描一次。
- 周偷取条件：周末（周六/周日）按本周从好友处偷到的能量合计判断，每个 ISO 周一次；要求本周执行过收取、当前仍开启收集能量、好友已统计满 7 天。
- 好友总能量条件：按能量榜`energySummation`判断，每天刷新。
- 好友白名单。
- 仅预演、每日删除上限、至少保留好友数。
- 删除成功后同步清理支付宝本地好友缓存（`AliAccountDaoOp.deleteAccountById`）与内存好友表。

### 修改

- `FriendWatch`：新增`totalEnergy`、`weekKey`、`startTimeMillis`、`__lastCollectWeek`；周口径改为 ISO 周隔离，跨周自动滚动。
- 好友统计页显示「ta 的总能量」。
- 森林任务结束、异步收取完成后执行好友清理。

### 构建

- versionName：`1.5.3-friendcleanup`
- versionCode：`2026110601`
- 签名：本地签名密钥（不入库）
