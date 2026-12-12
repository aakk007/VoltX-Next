# TESTING.md

## 设备与工具

```powershell
$adb = "<Android SDK>\platform-tools\adb.exe"
adb devices
adb install -r VoltX-Next-1.5.38-arm64-v8a.apk
```

设备建议：

```text
Android 13 / arm64-v8a 真机
LSPosed 启用模块，作用域支付宝
```

## 启动检查

```powershell
adb shell am force-stop com.eg.android.AlipayGphone
adb shell monkey -p com.eg.android.AlipayGphone -c android.intent.category.LAUNCHER 1
adb shell pidof com.eg.android.AlipayGphone
adb logcat -d -t 400 | Select-String "FATAL EXCEPTION|NoClassDefFoundError"
```

## 日志位置

```text
/sdcard/Android/media/com.eg.android.AlipayGphone/sesame-VoltX-Next/log/
├─ runtime.YYYY-MM-DD.log
├─ debug.YYYY-MM-DD.log
├─ info.YYYY-MM-DD.log
├─ error.YYYY-MM-DD.log
└─ total.YYYY-MM-DD.log
```

常用：

```powershell
adb shell "tail -100 /sdcard/Android/media/com.eg.android.AlipayGphone/sesame-VoltX-Next/log/runtime.2026-11-20.log"
adb shell "grep -a -E '游戏任务|厂商上报|自动拉黑|自动切号|拼图' .../runtime.log | tail -30"
```

## 功能测试清单

### 1. 启动

- 模块已激活
- Alipay 启动不崩
- 首页仪表盘显示账号数据

### 2. 自动切号

准备：

```text
扩展功能 → 账号切换
开启自动切换登录账号
顺序保持默认
等待间隔 1
轮次间隔 0
最终保持账号填当前账号
不切号开始/结束暂时不填
```

观察：

```text
自动切号🔄️ 开始切换
自动切号🔄️ 已切换到...
```

### 3. 不切号时间段

```text
不切号开始时间：当前时间前 1 分钟
不切号结束时间：当前时间后 5 分钟
最终保持账号：当前账号
```

预期：

- 当前不是最终保持账号 → 先切到最终保持账号；
- 之后时间窗内不切走。

测试前备份配置。

### 4. 黑名单显示

```text
配置 → 账号 → 森林 → 活力值 | 黑名单列表
```

应能看到自动拉黑任务。  
如果看不到：

- 看 `AutoBlackList.json` 是否有记录；
- 看 `AntForestVitalityTask.json` 是否同步；
- 看任务是否属于其他列表。

### 5. 小游戏任务

重点：

```text
玩梦幻消除战完成3订单
玩龙迹之城杀30只怪
```

看日志：

```text
游戏任务▶️[...]#进入游戏中心 appId=...
submitUserPlayDurationAction
厂商上报[...]
```

如果只有：

```text
今日已试[...]#跳过
```

说明没有进补做分支，优先检查调用点和黑名单。

### 6. 拼图验证

触发支付宝验证码，观察：

```text
拼图验证✅成功
```

失败时抓 `runtime` + `debug`，保留 `PuzzleCaptchaHook` 日志。

## 发版前

```text
1. 编译通过
2. 安装到真机
3. 启动不崩
4. 至少跑一轮任务
5. 关键功能日志确认
6. 生成 APK/SHA256
7. 归档上一版本
8. commit + tag
9. 更新 About/CHANGELOG/docs
```
