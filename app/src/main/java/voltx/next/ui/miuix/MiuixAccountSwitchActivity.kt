package voltx.next.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import voltx.next.data.AccountSwitchConfig
import voltx.next.util.FileUtil
import voltx.next.util.ToastUtil
import voltx.next.util.idMap.UserIdMap
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 账号切换设置页。
 *
 * <p>上半部分与「配置」页同款账号列表：勾选的账号才参与自动切号；
 * 下半部分把等待/轮次/免打扰/定时/最终保持等设置折叠进「切号设置」按钮，避免一级页面被拉得太长。
 */
class MiuixAccountSwitchActivity : MiuixBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent { AccountSwitchScreen(this) }
    }
}

/** 账号显示名：优先取已同步昵称，其次 friend.json，最后回退 loginId/uid。 */
private fun accountLabel(uid: String, fallbackName: String, loginId: String): String {
    val live = try { UserIdMap.getShowName(uid) } catch (_: Throwable) { "" }
    if (live.isNotEmpty() && live != uid && live != "未知用户") return live
    try {
        val body = FileUtil.readFromFile(FileUtil.getFriendIdMapFile(uid))
        if (body.isNotEmpty()) {
            val user = org.json.JSONObject(body).optJSONObject(uid)
            if (user != null) {
                for (key in listOf("showName", "nickName", "remarkName", "realName")) {
                    val name = user.optString(key, "").trim()
                    if (name.isNotEmpty() && name != "null") return name
                }
            }
        }
    } catch (_: Throwable) {
    }
    return fallbackName.ifEmpty { loginId.ifEmpty { uid } }
}

/** 一行账号：uid、显示名、登录标识、是否参与切号。 */
private data class AccountRow(
    val uid: String,
    val name: String,
    val loginId: String,
    val checked: Boolean
)

@Composable
fun AccountSwitchScreen(activity: MiuixAccountSwitchActivity) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(AccountSwitchConfig.isAccountSwitchEnabled()) }
    var showSettings by remember { mutableStateOf(false) }
    var switchMode by remember { mutableStateOf<String?>(null) }
    var switchText by remember { mutableStateOf("") }
    var version by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 64.dp.toPx() }
    var draggingUid by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }

    // 合并：切号列表 + 配置目录里已存在的账号 + 已排除账号，保证取消勾选后仍能看到并可重新勾选
    val rows = remember(version) {
        val configured = AccountSwitchConfig.getAccountSwitchAccounts()
        val excluded = AccountSwitchConfig.getAccountSwitchExcludedUids().toSet()
        val byUid = LinkedHashMap<String, AccountRow>()
        configured.forEach { account ->
            byUid[account.uid] = AccountRow(
                account.uid,
                accountLabel(account.uid, account.name ?: "", account.loginId ?: ""),
                account.loginId ?: "",
                !excluded.contains(account.uid)
            )
        }
        excluded.forEach { uid ->
            if (!byUid.containsKey(uid)) {
                byUid[uid] = AccountRow(uid, accountLabel(uid, "", ""), "", false)
            }
        }
        try {
            FileUtil.CONFIG_DIRECTORY_FILE.listFiles()?.forEach { dir ->
                if (dir.isDirectory && !byUid.containsKey(dir.name) && dir.name != "global") {
                    byUid[dir.name] = AccountRow(dir.name, accountLabel(dir.name, "", ""), "", false)
                }
            }
        } catch (_: Throwable) {
        }
        byUid.values.toMutableStateList()
    }

    fun persistOrder() {
        val accounts = rows.filter { it.checked }.map {
            AccountSwitchConfig.Account(it.uid, it.loginId.ifEmpty { null }, it.name.ifEmpty { null })
        }
        AccountSwitchConfig.setAccountSwitchAccounts(accounts)
    }

    fun toggle(uid: String, checked: Boolean) {
        val excluded = AccountSwitchConfig.getAccountSwitchExcludedUids().toMutableList()
        val accounts = AccountSwitchConfig.getAccountSwitchAccounts().map { it.copy() }.toMutableList()
        if (checked) {
            excluded.remove(uid)
            if (accounts.none { it.uid == uid }) {
                accounts.add(AccountSwitchConfig.Account(uid, null, null))
            }
        } else {
            if (!excluded.contains(uid)) excluded.add(uid)
            accounts.removeAll { it.uid == uid }
        }
        AccountSwitchConfig.setAccountSwitchExcludedUids(excluded)
        AccountSwitchConfig.setAccountSwitchAccounts(accounts)
        version++
    }

    Scaffold(
        topBar = { LogTopBar(title = "账号切换", onBack = { activity.finish() }) },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(padding).padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            CardColumn {
                SwitchPreference(
                    title = "自动切换登录账号",
                    summary = "当前账号任务结束后，按下方勾选顺序切换",
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        AccountSwitchConfig.setAccountSwitchEnabled(it)
                    }
                )
            }

            SmallTitle(text = "参与切号的账号")
            CardColumn {
                if (rows.isEmpty()) {
                    ArrowPreference(title = "暂无账号", summary = "先在支付宝登录至少一个账号")
                }
                rows.forEach { row ->
                    key(row.uid) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .zIndex(if (draggingUid == row.uid) 1f else 0f)
                                .offset {
                                    if (draggingUid == row.uid) IntOffset(0, dragOffset.roundToInt())
                                    else IntOffset(0, 0)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.weight(1f)) {
                                CheckboxPreference(
                                    title = row.name,
                                    summary = row.uid,
                                    checked = row.checked,
                                    onCheckedChange = { checked -> toggle(row.uid, checked) }
                                )
                            }
                            // 长按三横杠后上下拖动：按拖动方向与相邻账号交换位置，松手即保存切号顺序
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .pointerInput(row.uid, rows.size) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                draggingUid = row.uid
                                                dragOffset = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffset += dragAmount.y
                                                val from = rows.indexOfFirst { it.uid == row.uid }
                                                if (from >= 0 && abs(dragOffset) >= rowHeightPx * 0.75f) {
                                                    val to = if (dragOffset > 0) from + 1 else from - 1
                                                    if (to in rows.indices) {
                                                        val moving = rows.removeAt(from)
                                                        rows.add(to, moving)
                                                        dragOffset = 0f
                                                    } else {
                                                        dragOffset = 0f
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                draggingUid = null
                                                dragOffset = 0f
                                                persistOrder()
                                                ToastUtil.show(context, "切号顺序已保存")
                                            },
                                            onDragCancel = {
                                                draggingUid = null
                                                dragOffset = 0f
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Menu,
                                    contentDescription = "长按拖动调整切号顺序",
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // 折叠入口：点击后才展开下方设置，保持页面简洁
            CardColumn {
                ArrowPreference(
                    title = "切号设置",
                    summary = if (showSettings) "点击收起" else "等待间隔 / 轮次 / 定时 / 最终保持账号",
                    onClick = { showSettings = !showSettings }
                )
            }
            if (showSettings) {
                Spacer(Modifier.height(8.dp))
                CardColumn {
                    ArrowPreference(
                        title = "切号等待间隔(分钟)",
                        summary = AccountSwitchConfig.getAccountSwitchIntervalMinutes().toString(),
                        onClick = {
                            switchMode = "interval"
                            switchText = AccountSwitchConfig.getAccountSwitchIntervalMinutes().toString()
                        }
                    )
                    ArrowPreference(
                        title = "切号轮次间隔(分钟)",
                        summary = AccountSwitchConfig.getAccountSwitchRoundIntervalMinutes().toString(),
                        onClick = {
                            switchMode = "round"
                            switchText = AccountSwitchConfig.getAccountSwitchRoundIntervalMinutes().toString()
                        }
                    )
                    ArrowPreference(
                        title = "不切号开始时间",
                        summary = AccountSwitchConfig.getAccountSwitchQuietStart().ifEmpty { "未设置" },
                        onClick = {
                            switchMode = "quietStart"
                            switchText = AccountSwitchConfig.getAccountSwitchQuietStart()
                        }
                    )
                    ArrowPreference(
                        title = "不切号结束时间",
                        summary = AccountSwitchConfig.getAccountSwitchQuietEnd().ifEmpty { "未设置" },
                        onClick = {
                            switchMode = "quietEnd"
                            switchText = AccountSwitchConfig.getAccountSwitchQuietEnd()
                        }
                    )
                    ArrowPreference(
                        title = "切换账号定时执行",
                        summary = AccountSwitchConfig.getAccountSwitchScheduleTimes()
                            .joinToString(",").ifEmpty { "未设置" },
                        onClick = {
                            switchMode = "schedule"
                            switchText = AccountSwitchConfig.getAccountSwitchScheduleTimes().joinToString(",")
                        }
                    )
                    val finalUid = AccountSwitchConfig.getAccountSwitchFinalAccountUid()
                    ArrowPreference(
                        title = "最终保持账号",
                        // 显示账号名称，输入仍是 UID（与切号顺序的显示方式一致）
                        summary = if (finalUid.isEmpty()) "不设置" else accountLabel(finalUid, "", "") + " (" + finalUid + ")",
                        onClick = {
                            switchMode = "final"
                            switchText = finalUid
                        }
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (switchMode != null) {
        Dialog(onDismissRequest = { switchMode = null }) {
            Box(
                Modifier.fillMaxWidth()
                    .background(MiuixTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Text(
                        when (switchMode) {
                            "interval" -> "切号等待间隔(分钟)"
                            "round" -> "切号轮次间隔(分钟)"
                            "quietStart" -> "不切号开始时间(HH:mm/HHmm)"
                            "quietEnd" -> "不切号结束时间(HH:mm/HHmm)"
                            "schedule" -> "定时执行(HHmm,逗号分隔)"
                            else -> "最终保持账号 UID"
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
                    if (switchMode == "final" && switchText.isNotBlank()) {
                        Text(
                            "显示为：" + accountLabel(switchText.trim(), "", ""),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(text = "取消", onClick = { switchMode = null })
                        Spacer(Modifier.width(8.dp))
                        TextButton(text = "保存", onClick = {
                            when (switchMode) {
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
                            version++
                            ToastUtil.show(context, "已保存")
                        })
                    }
                }
            }
        }
    }
}
