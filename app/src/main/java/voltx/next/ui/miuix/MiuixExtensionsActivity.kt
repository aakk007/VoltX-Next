package voltx.next.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import voltx.next.data.AccountSwitchConfig
import voltx.next.data.AppConfig
import voltx.next.data.TokenConfig
import voltx.next.util.idMap.UserIdMap
import voltx.next.util.FileUtil
import voltx.next.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme


/** 账号切换顺序里尽量显示昵称；UI 进程没有注入侧 userMap 时从该账号 friend.json 读取。 */
private fun switchAccountLabel(uid: String, fallbackName: String, loginId: String): String {
    val live = UserIdMap.getShowName(uid)
    if (live.isNotEmpty() && live != uid && live != "未知用户") {
        return live
    }
    try {
        val body = FileUtil.readFromFile(FileUtil.getFriendIdMapFile(uid))
        if (body.isNotEmpty()) {
            val user = org.json.JSONObject(body).optJSONObject(uid)
            if (user != null) {
                for (key in listOf("showName", "nickName", "remarkName", "realName")) {
                    val name = user.optString(key, "").trim()
                    if (name.isNotEmpty() && name != "null") {
                        return name
                    }
                }
            }
        }
    } catch (_: Throwable) {
    }
    return fallbackName.ifEmpty { loginId.ifEmpty { uid } }
}

class MiuixExtensionsActivity : MiuixBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent {
            ExtensionsScreen(this)
        }
    }

    fun sendItemsBroadcast(type: String, method: String, data: String?) {
        val intent = Intent("com.eg.android.AlipayGphone.voltxnext.rpctest")
        intent.putExtra("type", type)
        intent.putExtra("method", method)
        intent.putExtra("data", data)
        sendBroadcast(intent)
    }
}

@Composable
fun ExtensionsScreen(activity: MiuixExtensionsActivity) {
    val context = LocalContext.current
    var showDishDialog by remember { mutableStateOf(false) }
    var inputMode by remember { mutableStateOf<String?>(null) }
    var inputText by remember { mutableStateOf("") }
    var switchEnabled by remember { mutableStateOf(AccountSwitchConfig.isAccountSwitchEnabled()) }
    var switchMode by remember { mutableStateOf<String?>(null) }
    var switchText by remember { mutableStateOf("") }
    var stayAwakeEnabled by remember { mutableStateOf(AppConfig.INSTANCE.stayAwake != false) }
    var unlockAccountLimit by remember { mutableStateOf(AccountSwitchConfig.isUnlockAccountLimitEnabled()) }

    Scaffold(
        topBar = {
            LogTopBar(
                title = "扩展功能",
                onBack = { activity.finish() }
            )
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SmallTitle(text = "森林查询")
            CardColumn {
                val forestButtons = listOf(
                    "查询浇水列表" to ("antForest" to "getWateredItems"),
                    "查询被浇列表" to ("antForest" to "getWateringItems"),
                    "查询古树列表" to ("antForest" to "getTreeItems"),
                    "查询新古树" to ("antForest" to "getNewTreeItems"),
                    "查询区域古树" to ("antForest" to "queryAreaTrees"),
                    "查询可解锁古树" to ("antForest" to "getUnlockTreeItems"),
                    "填入浇水好友" to ("antForest" to "fillWateredFriendList")
                )
                forestButtons.forEach { (label, pair) ->
                    ArrowPreference(
                        title = label,
                        onClick = {
                            activity.sendItemsBroadcast(pair.first, pair.second, null)
                            ToastUtil.show(context, "已发送查询请求，请在森林日志查看结果！")
                        }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            SmallTitle(text = "自定义走路路径")
            CardColumn {
                ArrowPreference(
                    title = "设置自定义走路路径(list)",
                    onClick = { inputMode = "list"; inputText = "" }
                )
                ArrowPreference(
                    title = "设置自定义走路路径(queue)",
                    onClick = { inputMode = "queue"; inputText = "" }
                )
            }
            Spacer(Modifier.height(12.dp))

            SmallTitle(text = "AI")
            CardColumn {
                ArrowPreference(
                    title = "AI 对话",
                    onClick = {
                        context.startActivity(
                            Intent(context, MiuixAIChatActivity::class.java)
                        )
                    }
                )
            }
            Spacer(Modifier.height(12.dp))

            SmallTitle(text = "账号切换")
            CardColumn {
                ArrowPreference(
                    title = "账号切换设置",
                    summary = if (AccountSwitchConfig.isAccountSwitchEnabled())
                        "已开启 · " + AccountSwitchConfig.getAccountSwitchAccountUids().size + " 个账号参与"
                    else "已关闭",
                    onClick = {
                        context.startActivity(Intent(context, MiuixAccountSwitchActivity::class.java))
                    }
                )
            }
            Spacer(Modifier.height(12.dp))

            SmallTitle(text = "全局开关")
            CardColumn {
                SwitchPreference(
                    title = "保持唤醒",
                    summary = "模块级生效：运行期间保持屏幕/CPU 唤醒，不再按账号保存",
                    checked = stayAwakeEnabled,
                    onCheckedChange = {
                        stayAwakeEnabled = it
                        AppConfig.INSTANCE.stayAwake = it
                        AppConfig.save()
                    }
                )
                SwitchPreference(
                    title = "解除登录账号数限制",
                    summary = "模块级生效：允许支付宝登录更多账号，不再按账号保存",
                    checked = unlockAccountLimit,
                    onCheckedChange = {
                        unlockAccountLimit = it
                        AccountSwitchConfig.setUnlockAccountLimitEnabled(it)
                    }
                )
            }
            Spacer(Modifier.height(12.dp))

            SmallTitle(text = "其他")
            CardColumn {
                ArrowPreference(
                    title = "好友能力探测",
                    summary = "只枚举支付宝加好友相关类的方法，不发起请求；结果写入 sesame/friend_probe.json",
                    onClick = {
                        activity.sendItemsBroadcast("friend", "probe", null)
                        ToastUtil.show(context, "已发送探测请求，请稍后查看日志/文件")
                    }
                )
                ArrowPreference(
                    title = "清空光盘行动图片",
                    onClick = { showDishDialog = true }
                )
            }

            if (showDishDialog) {
                ConfirmDialog(
                    title = "清空光盘行动图片",
                    text = "确认清空 ${TokenConfig.getDishImageCount()} 组光盘行动图片？",
                    onConfirm = {
                        showDishDialog = false
                        if (TokenConfig.clearDishImage()) {
                            ToastUtil.show(context, "光盘行动图片清空成功")
                        } else {
                            ToastUtil.show(context, "光盘行动图片清空失败")
                        }
                    },
                    onDismiss = { showDishDialog = false }
                )
            }

            if (switchMode != null) {
                Dialog(onDismissRequest = { switchMode = null }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(MiuixTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        Column {
                            Text(
                                when (switchMode) {
                                    "order" -> "切号顺序(UID逗号分隔)"
                                    "interval" -> "切号等待间隔(分钟)"
                                    "round" -> "切号轮次间隔(分钟)"
                                    "quietStart" -> "不切号开始时间(HH:mm/HHmm)"
                                    "quietEnd" -> "不切号结束时间(HH:mm/HHmm)"
                                    "schedule" -> "定时执行(HHmm,逗号分隔)"
                                    else -> "最终保持账号UID"
                                },
                                color = MiuixTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(8.dp))
                            TextField(
                                value = switchText,
                                onValueChange = { switchText = it },
                                label = "值",
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(text = "取消", onClick = { switchMode = null })
                                Spacer(Modifier.width(8.dp))
                                TextButton(text = "保存", onClick = {
                                    when (switchMode) {
                                        "order" -> AccountSwitchConfig.setAccountSwitchOrderCsv(switchText)
                                        "interval" -> AccountSwitchConfig.setAccountSwitchIntervalMinutes(
                                            switchText.trim().toIntOrNull() ?: 5
                                        )
                                        "round" -> AccountSwitchConfig.setAccountSwitchRoundIntervalMinutes(
                                            switchText.trim().toIntOrNull() ?: 30
                                        )
                                        "quietStart" -> AccountSwitchConfig.setAccountSwitchQuietStart(switchText.trim())
                                        "quietEnd" -> AccountSwitchConfig.setAccountSwitchQuietEnd(switchText.trim())
                                        "schedule" -> AccountSwitchConfig.setAccountSwitchScheduleTimes(
                                            switchText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                        )
                                        "final" -> AccountSwitchConfig.setAccountSwitchFinalAccountUid(switchText.trim())
                                    }
                                    switchMode = null
                                    ToastUtil.show(context, "已保存")
                                })
                            }
                        }
                    }
                }
            }

            if (inputMode != null) {
                Dialog(onDismissRequest = { inputMode = null }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(MiuixTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        Column {
                            Text(
                                if (inputMode == "list") "设置自定义走路路径(list)" else "设置自定义走路路径(queue)",
                                color = MiuixTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(8.dp))
                            TextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                label = "路径ID",
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                if (inputMode == "queue") {
                                    TextButton(text = "清空队列", onClick = {
                                        activity.sendItemsBroadcast("setCustomWalkPathIdQueue", "clearCustomWalkPathIdQueue", null)
                                        inputMode = null
                                    })
                                    Spacer(Modifier.width(8.dp))
                                }
                                TextButton(text = "添加", onClick = {
                                    val text = inputText.trim()
                                    if (inputMode == "list") {
                                        activity.sendItemsBroadcast("setCustomWalkPathIdList", "addCustomWalkPathId", text)
                                    } else {
                                        activity.sendItemsBroadcast("setCustomWalkPathIdQueue", "addCustomWalkPathIdQueue", text)
                                    }
                                    inputMode = null
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}