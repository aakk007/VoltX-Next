package voltx.next.ui.miuix

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import voltx.next.R
import voltx.next.data.AppConfig
import voltx.next.data.RunType
import voltx.next.data.ViewAppInfo
import voltx.next.util.FileUtil
import voltx.next.util.LanguageUtil
import voltx.next.util.Log
import voltx.next.util.MirrorSync
import voltx.next.util.PermissionUtil
import voltx.next.util.HomeDashboard
import voltx.next.util.Status
import voltx.next.util.Statistics
import voltx.next.util.Statistics.DataType
import voltx.next.util.Statistics.TimeType
import voltx.next.util.ToastUtil
import voltx.next.util.idMap.UserIdMap
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

class MiuixMainActivity : MiuixBaseActivity() {

    var runTypeText by mutableStateOf("")

    /** 可观察的激活状态：HomeTab 等页面订阅它，onServiceBind/广播更新时自动重组刷新 */
    var uiRunType by mutableStateOf<RunType>(RunType.DISABLE)
    var hasPermission by mutableStateOf(false)
    /** 是否持有「所有文件访问」：决定配置写内部存储还是暂存媒体目录 */
    var hasAllFiles by mutableStateOf(false)

    /** 统计分页：首项是「全部账号合计」，其后按账号；由 refreshStatistics() 重新读取 */
    var statisticsPages by mutableStateOf<List<StatisticsPage>>(emptyList())

    /** 统计版本号：load / 广播刷新后自增,首页 StatisticsTable 订阅它来触发重组 */
    var statisticsVersion by mutableStateOf(0)

    private val handler = Handler(Looper.getMainLooper())
    private var isClick = false
    // 标记是否已通过系统设置页请求过权限，用于 onResume 中检测用户是否已授权
    var hasRequestedPermission by mutableStateOf(false)
    // 本次进程内只在启动后自动提示一次文件权限，避免从设置页返回时反复跳转
    private var permissionPrompted = false
    /** 激活探测已重试次数,上限见 MAX_RUN_TYPE_PROBE_TIMES */
    private var runTypeProbeTimes = 0

    private lateinit var titleRunner: Runnable

    init {
        /**
         * 激活探测:仅当真实状态仍为 DISABLE 时才显示未激活,并在超时前周期性重试,
         * 避免覆盖晚到的 onServiceBind 激活信号,也避免 XposedService 绑定较慢时误报未激活
         */
        titleRunner = Runnable {
            if (ViewAppInfo.getRunType() == RunType.DISABLE) {
                runTypeProbeTimes++
                updateSubTitle(RunType.DISABLE)
                if (runTypeProbeTimes < MAX_RUN_TYPE_PROBE_TIMES) {
                    sendQueryBroadcast()
                    handler.postDelayed(titleRunner, 3000)
                }
            } else {
                runTypeProbeTimes = 0
            }
        }
    }

    companion object {
        /** 最多探测次数:每次间隔 3 秒,共约 15 秒,覆盖 XposedService 冷启动绑定晚于 Activity 的情况 */
        private const val MAX_RUN_TYPE_PROBE_TIMES = 5

        /**
         * 设备显示名:优先读市场名(如 Xiaomi 13)。
         * 小米/红米及多数云手机、模拟器的 ro.product.model 只是内部型号编号(如 2211133C),
         * 多设备会显示相同,须用 ro.product.marketname 才有人类可读名称。
         */
        fun getDeviceDisplayName(): String {
            try {
                val clazz = Class.forName("android.os.SystemProperties")
                val get = clazz.getMethod("get", String::class.java)
                val market = get.invoke(null, "ro.product.marketname") as? String
                if (!market.isNullOrBlank()) {
                    return market
                }
            } catch (e: Throwable) {
                // 取不到市场名就退回内部型号：显示会退化（小米/红米尤其明显），异常要留痕
                Log.debug("getDeviceDisplayName: " + e)
            }
            return Build.MODEL ?: Build.DEVICE ?: ""
        }
    }

    private val broadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            Log.i("view broadcast action:" + action + " intent:" + intent)
            if (action != null) {
                when (action) {
                    "voltx.xposed.quickenergy.next.STATUS" -> {
                        // 模块已被 LSPosed 启用并注入支付宝，标记为已激活
                        ViewAppInfo.setRunTypeByCode(RunType.MODEL.getCode())
                        runTypeProbeTimes = 0
                        handler.removeCallbacks(titleRunner)
                        updateSubTitle(RunType.MODEL)
                        if (isClick) {
                            ToastUtil.show(context, "VoltX-Next 加载状态正常")
                            isClick = false
                        }
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // runType 被模块置为 MODEL（onModuleLoaded）时立即刷新界面，无需手动加载配置
        ViewAppInfo.setRunTypeListener {
            runOnUiThread {
                handler.removeCallbacks(titleRunner)
                updateSubTitle(ViewAppInfo.getRunType())
            }
        }
        ViewAppInfo.checkRunType()
        updateSubTitle(ViewAppInfo.getRunType())
        val intentFilter = IntentFilter()
        intentFilter.addAction("voltx.xposed.quickenergy.next.STATUS")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(broadcastReceiver, intentFilter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(broadcastReceiver, intentFilter)
        }
        setAppContent {
            MainScreen(this)
        }
    }

    override fun onResume() {
        super.onResume()
        // 激活状态探测独立于存储权限：防止 titleRunner 重复累积，先清空再启动
        if (RunType.DISABLE == ViewAppInfo.getRunType()) {
            handler.removeCallbacks(titleRunner)
            runTypeProbeTimes = 0
            sendQueryBroadcast()
            handler.postDelayed(titleRunner, 3000)
        }
        checkPermissionAndRefresh()
    }

    /**
     * 检查文件权限：已授权则每次都重读统计。
     * <p>权限早已授予时也要刷新——否则从配置页或后台返回首页，统计仍是旧值（只有退出重进才更新）。
     */
    private fun checkPermissionAndRefresh() {
        hasRequestedPermission = false
        // 权限可能刚被授予或刚被系统清掉：先按当前状态重选目录，再决定走哪条路
        FileUtil.refreshDirectories()
        hasAllFiles = FileUtil.hasAllFilesAccess()
        if (FileUtil.isMirrorMode()) {
            // 没有「所有文件访问」：配置/日志先落在模块自己的媒体目录，功能照常，
            // 只是内部存储那份要等授权；不弹设置页、不依赖 root
            hasPermission = true
            refreshStatistics()
            return
        }
        if (PermissionUtil.checkFilePermissions(this)) {
            onFilePermissionGranted()
        } else {
            promptFilePermissionIfNeeded()
        }
    }

    /** 权限可用：置位并刷新首页统计 */
    private fun onFilePermissionGranted() {
        hasPermission = true
        refreshStatistics()
    }

    /** 首次安装或恢复失败时引导一次，本次进程内不重复跳转 */
    private fun promptFilePermissionIfNeeded() {
        if (permissionPrompted) {
            return
        }
        permissionPrompted = true
        hasPermission = false
        try {
            PermissionUtil.checkOrRequestFilePermissions(this)
        } catch (e: Exception) {
            Log.printStackTrace(e)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            hasPermission = granted
            if (granted) refreshStatistics()
        }
    }

    /**
     * 重新从统计文件加载并通知首页表格刷新。
     * 基于可观察的 statisticsVersion 触发 Compose 重组,解决"首次进入首页统计为 0、
     * 必须进入配置返回后才刷新"的问题(此前 StatisticsTable 直接读静态单例,单例变化不会重组)。
     */
    fun refreshStatistics() {
        if (!hasPermission) return
        // 模块 App 与宿主各存一份：先跟宿主对一次再读，避免首页统计停在旧值
        Thread {
            MirrorSync.get().syncNow()
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    return@runOnUiThread
                }
                loadStatistics()
            }
        }.start()
    }

    private fun loadStatistics() {
        try {
            // 统计按账号分文件，界面一次读全部账号：首项是合计（默认显示），其后是各账号。
            // 不再读单例：界面进程没有「当前账号」的概念，读单例只会拿到没有归属的那一份。
            val perAccount = FileUtil.listAccountStatisticsUids().map { uid ->
                StatisticsPage(uid, UserIdMap.getAccountLabel(uid) ?: uid, Statistics.readFrom(uid))
            }
            val total = Statistics.aggregate(perAccount.map { it.statistics })
            statisticsPages = listOf(StatisticsPage(null, "全部账号合计", total)) + perAccount
            statisticsVersion++
        } catch (e: Exception) {
            Log.printStackTrace(e)
        }
    }

    fun updateSubTitle(runType: RunType) {
        uiRunType = runType
        runTypeText = when (runType) {
            RunType.DISABLE -> ViewAppInfo.getAppTitle() + "【" + getString(R.string.disable) + "】"
            RunType.MODEL -> ViewAppInfo.getAppTitle() + "【" + getString(R.string.activated) + "】"
            RunType.PACKAGE -> ViewAppInfo.getAppTitle() + "【" + getString(R.string.loading) + "】"
        }
    }

    fun sendStatus() {
        try {
            isClick = true
            sendBroadcast(Intent("com.eg.android.AlipayGphone.voltxnext.status"))
        } catch (th: Throwable) {
            Log.i("view sendBroadcast status err:")
            Log.printStackTrace(th)
        }
    }

    /** 向支付宝进程查询本模块注入状态（不弹 Toast），由 titleRunner 周期性调用 */
    fun sendQueryBroadcast() {
        try {
            sendBroadcast(Intent("com.eg.android.AlipayGphone.voltxnext.status"))
        } catch (th: Throwable) {
            Log.i("view sendBroadcast status err:")
            Log.printStackTrace(th)
        }
    }

    /** 通知支付宝进程重载共享配置（日志开关等），使开关在注入进程中即时生效 */
    /**
     * 让注入进程整体重启（重新初始化并重挂 hook）。
     * 适用于改完必须重新初始化的开关，比如「使用新接口」要重挂 RPC bridge；
     * 只是重载 AppConfig 的 broadcastReloadConfig() 不够用。
     */
    fun broadcastRestart() {
        try {
            sendBroadcast(Intent("com.eg.android.AlipayGphone.voltxnext.restart"))
        } catch (t: Throwable) {
            Log.printStackTrace(t)
        }
    }

    fun broadcastReloadConfig() {
        try {
            sendBroadcast(Intent("com.eg.android.AlipayGphone.voltxnext.reloadConfig"))
        } catch (th: Throwable) {
            Log.i("view sendBroadcast reloadConfig err:")
            Log.printStackTrace(th)
        }
    }

    fun openUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            ToastUtil.show(this, "无法打开链接")
        }
    }

    fun toggleLanguage() {
        val appConfig = AppConfig.INSTANCE
        appConfig.languageSimplifiedChinese = !appConfig.languageSimplifiedChinese
        if (AppConfig.save()) {
            LanguageUtil.setLocal(this)
            recreate()
        }
    }

    fun isIconHidden(): Boolean {
        val alias = ComponentName(this, "voltx.next.ui.MainActivityAlias")
        return packageManager.getComponentEnabledSetting(alias) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    fun toggleHideIcon() {
        val alias = ComponentName(this, "voltx.next.ui.MainActivityAlias")
        val state = packageManager.getComponentEnabledSetting(alias)
        val newState = if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
        packageManager.setComponentEnabledSetting(alias, newState, PackageManager.DONT_KILL_APP)
    }

    override fun onPause() {
        super.onPause()
        // 离开前台即停止状态轮询，避免后台无谓广播与泄漏
        handler.removeCallbacks(titleRunner)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(titleRunner)
        try {
            unregisterReceiver(broadcastReceiver)
        } catch (e: Exception) {
            // 未注册成功时注销会抛，属正常路径，留痕即可
            Log.debug("unregisterReceiver: " + e)
        }
    }
}

@Composable
fun MainScreen(activity: MiuixMainActivity) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    // 切回首页时刷新数据统计，避免停留在旧值
                    onClick = {
                        selectedTab = 0
                        activity.refreshStatistics()
                    },
                    icon = Icons.Filled.Home,
                    label = "首页"
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = Icons.Filled.Description,
                    label = "日志"
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = Icons.Filled.Tune,
                    label = "配置"
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = Icons.Filled.Settings,
                    label = "设置"
                )
            }
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            when (selectedTab) {
                0 -> HomeTab(activity)
                1 -> LogsTab(activity)
                2 -> ConfigTab(activity)
                3 -> SettingsTab(activity)
            }
        }
    }
}

@Composable
fun HomeTab(activity: MiuixMainActivity) {
    val context = LocalContext.current
    // 订阅 Compose state：onServiceBind / 状态广播到达时会自动重组刷新首页状态
    val activated = activity.uiRunType == RunType.MODEL
    val appTitle = ViewAppInfo.getAppTitle()
    val version = ViewAppInfo.getAppVersion()

    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "VoltX-Next",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = MiuixTheme.colorScheme.onBackground
        )
        // 首页右上角：图标按钮，确认后强停并拉起支付宝，避免误触打断正在执行的任务
        IconButton(onClick = {
            android.app.AlertDialog.Builder(context)
                .setTitle("重启支付宝")
                .setMessage(
                    "功能：强制停止支付宝进程并重新打开，用于模块更新、配置重载或界面/任务异常时恢复。\n\n" +
                        "风险：正在执行的任务会被中断，未领取的奖励可能需要下一轮重新执行；" +
                        "频繁重启可能触发支付宝风控或导致登录态异常。请确认当前没有重要操作后再继续。"
                )
                .setPositiveButton("确认重启") { _, _ ->
                    try {
                        context.sendBroadcast(
                            Intent("com.eg.android.AlipayGphone.voltxnext.restart").putExtra("exec", true)
                        )
                        val launch = context.packageManager.getLaunchIntentForPackage("com.eg.android.AlipayGphone")
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(launch)
                        } else {
                            ToastUtil.show(context, "未安装支付宝")
                        }
                    } catch (t: Throwable) {
                        ToastUtil.show(context, "重启失败：" + t.message)
                    }
                }
                .setNegativeButton("取消", null)
                .show()
        }) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "重启支付宝",
                tint = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier.size(24.dp)
            )
        }
    }
    Spacer(Modifier.height(16.dp))

    Box(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFFE8F5E9), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (activated) "已激活" else "已关闭",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF2E7D32)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$version (${voltx.next.BuildConfig.VERSION_CODE})",
                    style = MiuixTheme.textStyles.body2,
                    color = Color(0xFF2E7D32)
                )
                Text(
                    text = "API 102",
                    style = MiuixTheme.textStyles.body2,
                    color = Color(0xFF2E7D32)
                )
            }
            if (activated) {
                Image(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    alignment = Alignment.Center,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFF2E7D32))
                )
            }
        }
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "运行环境")
    CardColumn {
        // 不再放「模块状态」「版本」两行：顶部绿色 banner 已经显示激活状态与版本，重复
        StatusRow("SDK API", Build.VERSION.SDK_INT.toString())
        StatusRow("设备", MiuixMainActivity.getDeviceDisplayName())
        StatusRow("系统架构", Build.SUPPORTED_ABIS?.firstOrNull() ?: "")
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "首页仪表盘")
    CardColumn {
        DashboardCards(activity)
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "数据统计")
    CardColumn {
        StatisticsSummary(activity)
    }
    Spacer(Modifier.height(16.dp))
}

/** 首页仪表盘：数据来自 info 日志解析，不额外发网络请求 */
@Composable
private fun DashboardCards(activity: MiuixMainActivity) {
    val accountLabel = try {
        voltx.next.util.idMap.UserIdMap.getAccountLabel(
            voltx.next.util.idMap.UserIdMap.getCurrentUid()
        ) ?: ""
    } catch (t: Throwable) {
        ""
    }
    val accountName = try {
        voltx.next.util.idMap.UserIdMap.getShowName(
            voltx.next.util.idMap.UserIdMap.getCurrentUid()
        ) ?: ""
    } catch (t: Throwable) {
        ""
    }
    var dashTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            // 仪表盘数据来自 info/farm 日志：先把这两类日志续过来，
            // 否则首页永远停在「待获取」
            withContext(Dispatchers.IO) {
                MirrorSync.get().pullLogsNow("info.", "farm.")
            }
            delay(3000)
            dashTick++
        }
    }
    val dash = remember(activity.statisticsVersion, accountLabel, dashTick) {
        try { HomeDashboard.load(accountLabel, accountName) } catch (t: Throwable) { null }
    }
    if (dash == null) {
        StatusRow("仪表盘", "待获取")
        return
    }
    StatusRow("PK 榜", if (dash.hasPk()) dash.pkRankName + " LV" + dash.pkLevel + " 第" + dash.pkRank + "名" else "待获取")
    // 开关打开但当轮没有对战记录时，模块会写一条 NO_BATTLE 状态行：显示「本轮无对战」而不是「待获取」
    StatusRow("1v1 挑战", when {
        dash.hasPvp() -> dash.pvpSelfName + " " + dash.pvpSelfEnergy + "g VS " + dash.pvpRivalName + " " + dash.pvpRivalEnergy + "g"
        dash.pvpStatus.isNotEmpty() -> dash.pvpStatus
        else -> "待获取"
    })
    StatusRow("组队合种", if (dash.hasTeam()) "今日 " + dash.teamTodayWater + "g / 队伍 " + (if (dash.teamTotalWater >= 0) dash.teamTotalWater.toString() + "g" else "—") + " / " + dash.teamTreeCount + "棵" else "待获取")
    StatusRow("芭芭农场", if (dash.hasFarm()) dash.farmSeed + " " + dash.farmStage else "待获取")
}

@Composable
fun StatusRow(label: String, value: String) {
    // 左右补 16dp，对齐设置页的行（SwitchPreference/ArrowPreference 自带 insideMargin 的左右留白）；
    // 上下**故意**保持 8dp：首页 5 行的行距拉到 16dp 会多出 ~80dp，首屏又会显示不全
    // 字号字重取 miuix 行样式 token（标题 headline1、摘要 body2），与配置/设置页的 preference 行一致
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.headline1,
            color = MiuixTheme.colorScheme.onBackground
        )
        Text(
            text = value,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.primary
        )
    }
}

/** 首页「数据统计」的一块：标签 + 该账号的数据；列表首项是全部账号合计 */
data class StatisticsPage(val userId: String?, val label: String, val statistics: Statistics)

/**
 * 首页「数据统计」：沿用原版 VoltX 的三行摘要（年/月/日各一行「收、帮、浇」），
 * 不再用「今日/本月/今年」列表格。多账号时点账号名切换，首项是全部账号合计。
 */
@Composable
fun StatisticsSummary(activity: MiuixMainActivity) {
    // 订阅 statisticsVersion：load / 广播刷新后自增,触发本块重组读取最新数据
    activity.statisticsVersion
    val pages = activity.statisticsPages
    if (pages.isEmpty()) {
        return
    }
    var selected by remember(pages.size) { mutableIntStateOf(0) }
    val account = pages[selected.coerceIn(0, pages.lastIndex)]
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            // 左右补 16dp：与卡片内其它行的标签左边界对齐；上下 16dp：卡片本身不带内边距
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = pages.size > 1) {
                    android.app.AlertDialog.Builder(context)
                        .setTitle("选择账号")
                        .setItems(pages.map { it.label }.toTypedArray()) { _, which ->
                            selected = which
                        }
                        .show()
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = account.label,
                style = MiuixTheme.textStyles.headline1,
                color = MiuixTheme.colorScheme.onBackground
            )
            if (pages.size > 1) {
                Spacer(Modifier.weight(1f))
                // 点账号名弹选择框，不再靠左右滑动分页
                Text(
                    text = "切换账号",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        StatisticsLines(account.statistics)
    }
}

/**
 * 单个账号（或合计）的统计：改成统计表——今日/本月/今年三列，收取/帮收/浇水/被水/浇水次数五行。
 * 原先把「年/月/日」各压成一句「收 x，帮 y，浇 z」，数字长短不一时列不对齐，读起来像一段文字。
 */
@Composable
private fun StatisticsLines(statistics: Statistics) {
    val columns = listOf(
        "今日" to TimeType.DAY,
        "本月" to TimeType.MONTH,
        "今年" to TimeType.YEAR
    )
    val rows = listOf(
        "收取" to DataType.COLLECTED,
        "帮收" to DataType.HELPED,
        "浇水" to DataType.WATERED,
        "被水次数" to DataType.WATEREDCOUNT,
        "浇水次数" to DataType.WATERINGCOUNT
    )
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1.15f))
            columns.forEach { (label, _) ->
                Text(
                    text = label,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        rows.forEach { (label, type) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MiuixTheme.textStyles.headline1,
                    color = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1.15f)
                )
                columns.forEach { (_, timeType) ->
                    Text(
                        text = HomeDashboard.compact(statistics.dataOf(timeType, type)),
                        // 与「首页仪表盘」的蓝色数值同字号（body2），不再比标签更大
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun LogsTab(activity: MiuixMainActivity) {
    Text(
        text = "日志",
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        color = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
    )

    SmallTitle(text = "记录")
    CardColumn {
        ModuleLogSwitch(activity, "TOTAL", "总记录", "所有模块汇总", LogType.TOTAL)
        var forest by remember { mutableStateOf(AppConfig.INSTANCE.enableForestLog ?: true) }
        LogSwitchRow("森林记录", forest, onClick = { openLog(activity, LogType.FOREST) }) {
            forest = it
            AppConfig.INSTANCE.enableForestLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("forest")
        }
        var farm by remember { mutableStateOf(AppConfig.INSTANCE.enableFarmLog ?: true) }
        LogSwitchRow("庄园记录", farm, onClick = { openLog(activity, LogType.FARM) }) {
            farm = it
            AppConfig.INSTANCE.enableFarmLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("farm")
        }
        var goldenBeans by remember { mutableStateOf(AppConfig.INSTANCE.enableGoldenBeansLog ?: true) }
        LogSwitchRow("金豆记录", goldenBeans, onClick = { openLog(activity, LogType.GOLDENBEANS) }) {
            goldenBeans = it
            AppConfig.INSTANCE.enableGoldenBeansLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("goldenbeans")
        }
        ModuleLogSwitch(activity, "FRIEND", "好友记录", "好友清理 / 单向好友", LogType.MODULE_FRIEND)
        ModuleLogSwitch(activity, "PROTECT", "保护记录", "保护地 / 古树等", LogType.MODULE_PROTECT)
        ModuleLogSwitch(activity, "SPECIES", "物种记录", "神奇物种", LogType.MODULE_SPECIES)
        ModuleLogSwitch(activity, "OCEAN", "海洋记录", "神奇海洋", LogType.MODULE_OCEAN)
        ModuleLogSwitch(activity, "MEMBER", "会员记录", "会员任务 / 商家服务", LogType.MODULE_MEMBER)
        ModuleLogSwitch(activity, "ORCHARD", "农场记录", "芭芭农场", LogType.MODULE_ORCHARD)
        ModuleLogSwitch(activity, "STALL", "新村记录", "蚂蚁新村", LogType.MODULE_STALL)
        ModuleLogSwitch(activity, "SPORTS", "运动记录", "运动 / 健康岛", LogType.MODULE_SPORTS)
        var other by remember { mutableStateOf(AppConfig.INSTANCE.enableOtherLog ?: true) }
        LogSwitchRow("其他记录", other, onClick = { openLog(activity, LogType.OTHER) }) {
            other = it
            AppConfig.INSTANCE.enableOtherLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("other")
        }
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "系统记录")
    CardColumn {
        var debug by remember { mutableStateOf(AppConfig.INSTANCE.enableDebugLog ?: false) }
        LogSwitchRow("抓包记录", debug, onClick = { openLog(activity, LogType.DEBUG) }) {
            debug = it
            AppConfig.INSTANCE.enableDebugLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            // 关闭时**不清空** debug 日志：抓到的包是排查证据，要清空请到日志页点「删除」
        }
        var error by remember { mutableStateOf(AppConfig.INSTANCE.enableViewErrorLog ?: true) }
        LogSwitchRow("查看异常日志", error, onClick = { openLog(activity, LogType.ERROR) }) {
            error = it
            AppConfig.INSTANCE.enableViewErrorLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("error")
        }
        var runtime by remember { mutableStateOf(AppConfig.INSTANCE.enableViewRuntimeLog ?: true) }
        LogSwitchRow("查看运行日志", runtime, onClick = { openLog(activity, LogType.RUNTIME) }) {
            runtime = it
            AppConfig.INSTANCE.enableViewRuntimeLog = it
            AppConfig.save()
            activity.broadcastReloadConfig()
            if (!it) FileUtil.clearLog("runtime")
        }
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "日志管理")
    CardColumn {
        LogStorageRow(activity)
    }
    Spacer(Modifier.height(16.dp))
}

/**
 * 日志占用与清理：显示 log 目录大小和保留规则，点按立即按规则清一次。
 */
@Composable
fun LogStorageRow(activity: MiuixMainActivity) {
    var sizeMb by remember { mutableStateOf(0.0) }
    LaunchedEffect(Unit) {
        sizeMb = withContext(Dispatchers.IO) {
            // 优先取宿主真实 log/ 目录大小；拿不到再退回本地镜像
            val remote = MirrorSync.get().fetchRemoteLogSize()
            (if (remote >= 0) remote else FileUtil.getLogDirectorySize()) / 1048576.0
        }
    }
    ArrowPreference(
        title = "日志占用 " + String.format(java.util.Locale.CHINA, "%.1f", sizeMb) + " MB",
        summary = "普通日志保留 " + FileUtil.LOG_KEEP_DAYS + " 天，抓包保留 " +
                FileUtil.DEBUG_LOG_KEEP_DAYS + " 天；总量上限 " +
                (FileUtil.LOG_DIR_MAX_BYTES / 1048576L) + " MB，点按立即清理",
        onClick = {
            Thread {
                // 优先让宿主按保留规则清，查到的是宿主真实占用；失败再清本地镜像
                var bytes = MirrorSync.get().cleanRemoteLogs()
                if (bytes < 0) {
                    FileUtil.cleanOldLogs()
                    bytes = FileUtil.getLogDirectorySize()
                }
                val mb = bytes / 1048576.0
                activity.runOnUiThread {
                    sizeMb = mb
                    ToastUtil.show(activity, "已清理旧日志，当前占用 " +
                            String.format(java.util.Locale.CHINA, "%.1f", mb) + " MB")
                }
            }.start()
        }
    )
}

/**
 * 模块记录行：左侧点按查看该模块日志，右侧开关控制是否写入。
 */
@Composable
fun ModuleLogSwitch(
    activity: MiuixMainActivity,
    code: String,
    title: String,
    summary: String,
    logType: LogType
) {
    var enabled by remember(code) { mutableStateOf(AppConfig.INSTANCE.isModuleLogEnabled(code)) }
    LogSwitchRow(title, enabled, onClick = { openLog(activity, logType) }) {
        enabled = it
        AppConfig.INSTANCE.setModuleLogEnabled(code, it)
        AppConfig.save()
        activity.broadcastReloadConfig()
        if (!it) {
            val fileName = if (code == "TOTAL") "total" else "module-$code"
            FileUtil.clearLog(fileName)
        }
    }
}

/**
 * 日志条目行：**点按整行**进入对应日志详情，右侧开关控制是否记录。
 * 用库的 SwitchPreference 渲染，字体（样式/字重/颜色）与设置页的行由同一组件保证一致；
 * 它的 insideMargin 覆写为上下 8dp（库默认 16dp）以尽量贴近日志页原来的行距；
 * 它没有 onClick 参数，所以外层再套一层可点区域实现"点整行"。
 */
@Composable
fun LogSwitchRow(title: String, checked: Boolean, onClick: () -> Unit, onCheckedChange: (Boolean) -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        SwitchPreference(
            title = title,
            checked = checked,
            onCheckedChange = onCheckedChange,
            // 覆写库默认的 16dp 上下内边距，尽量贴近日志页原来的行距（左右仍是 16dp，与设置页一致）
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        )
        // 库的 preference 行自带 clickable/ripple，会把触摸吞掉（实测套在外层的 clickable 收不到事件），
        // 所以压在它**上层**盖一层透明可点区域：只盖标题侧，右侧给开关留出 72dp，
        // 这样"点标题进日志、点开关只切开关"
        Box(
            Modifier
                .matchParentSize()
                .padding(end = 72.dp)
                .clickable(onClick = onClick)
                // 这层盖在库的 SwitchPreference 之上，miuix 0.9.4 的 semantics 合并会把下层的行标题吞掉
                // （无障碍树里读不到「森林记录」等标题），这里把标题补回语义
                .semantics { contentDescription = title }
        )
    }
}

/** 打开日志查看器(显示指定日志类型的全部条目) */
fun openLog(activity: MiuixMainActivity, logType: LogType) {
    try {
        activity.startActivity(
            Intent(activity, MiuixLogViewerActivity::class.java)
                .putExtra(LogType.EXTRA_LOG_TYPE, logType.name)
        )
    } catch (t: Throwable) {
        Log.printStackTrace(t)
    }
}

/** 配置页的一行账号：userId=null 表示默认配置，"global" 表示全局配置。 */
private data class AccountConfigItem(
    val userId: String?,
    val title: String,
    val summary: String?,
    val invalid: Boolean
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConfigTab(activity: MiuixMainActivity) {
    val context = LocalContext.current
    val items = remember {
        // (userId, 标题, 副标题)：标题固定为「账号N」保证单行不换行，昵称/账号放副标题
        val list = ArrayList<AccountConfigItem>()
        list.add(AccountConfigItem(null, "默认", null, false))
        list.add(AccountConfigItem("global", "全局配置", "所有模块共用一份，账号切到全局模式时生效", false))
        try {
            val dir = FileUtil.CONFIG_DIRECTORY_FILE
            dir.listFiles()?.forEach { configDir ->
                if (configDir.isDirectory) {
                    val userId = configDir.name
                    UserIdMap.loadSelf(userId)
                    val userEntity = UserIdMap.get(userId)
                    val label = UserIdMap.getAccountLabel(userId) ?: userId
                    // 副标题优先显示「昵称:账号」；昵称缺失时只显示账号，不再出现字面 "null"
                    val summary = userEntity?.let { ue ->
                        ue.showName?.let { name -> "$name: ${ue.account}" } ?: (ue.account ?: userId)
                    } ?: userId
                    // 账号已退出/被支付宝删除：没有 self.json 或没有账号资料，标红提示删除
                    val invalid = userEntity == null
                            || userEntity.account.isNullOrEmpty()
                            || !FileUtil.getSelfIdFile(userId).exists()
                    list.add(AccountConfigItem(userId, label, summary, invalid))
                }
            }
        } catch (e: Exception) {
            Log.printStackTrace(e)
        }
        list
    }

    Text(
        text = "配置",
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        color = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
    )

    SmallTitle(text = "配置管理")
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var deleteStage by remember { mutableStateOf(0) }
    CardColumn {
        items.forEach { item ->
            val userId = item.userId
            val rowColor = if (item.invalid) Color(0xFFD32F2F) else MiuixTheme.colorScheme.onBackground
            val subColor = if (item.invalid) Color(0xFFE57373) else MiuixTheme.colorScheme.onSurfaceVariantSummary
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            if (userId == "global") {
                                AppConfig.setGlobalConfigMode("global", true)
                                AppConfig.save()
                            }
                            val intent = Intent(context, MiuixSettingsActivity::class.java)
                            if (userId != null) intent.putExtra("userId", userId)
                            context.startActivity(intent)
                        },
                        onLongClick = {
                            // 长按账号行删除配置（短按仍进入配置）
                            if (userId != null && userId != "global") {
                                deleteTarget = userId
                                deleteStage = 1
                            }
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = rowColor
                    )
                    item.summary?.let {
                        Text(
                            text = it,
                            style = MiuixTheme.textStyles.body2,
                            color = subColor
                        )
                    }
                    if (item.invalid) {
                        Text(
                            text = "账号可能已退出或不存在，长按可强制删除",
                            style = MiuixTheme.textStyles.body2,
                            color = subColor
                        )
                    }
                }
                Text(text = "›", fontSize = 20.sp, color = subColor)
            }
        }
    }
    if (deleteTarget != null && deleteStage == 1) {
        val target = deleteTarget!!
        android.app.AlertDialog.Builder(context)
            .setTitle("删除账号")
            .setMessage("删除该账号的配置、状态和备份？\n\n账号：$target\n\n请先强制停止支付宝；删除后下次登录会重新出现，并从默认配置开始。")
            .setPositiveButton("继续") { _, _ -> deleteStage = 2 }
            .setNegativeButton("取消") { _, _ -> deleteTarget = null; deleteStage = 0 }
            .show()
    }
    if (deleteTarget != null && deleteStage == 2) {
        val target = deleteTarget!!
        val invalid = items.firstOrNull { it.userId == target }?.invalid == true
        android.app.AlertDialog.Builder(context)
            .setTitle("再次确认")
            .setMessage(
                if (invalid)
                    "该账号已无法登录或已不存在，确认强制删除？\n\n账号：$target\n\n此操作不可撤销。"
                else
                    "确认删除账号「$target」的配置？\n\n此操作不可撤销；若支付宝仍在运行，建议先强制停止。"
            )
            .setPositiveButton("强制删除") { _, _ ->
                try {
                    // 强制删除：不再因支付宝在运行而拒绝，交由用户二次确认
                    if (FileUtil.deleteAccount(target)) {
                        ToastUtil.show(context, "已删除账号配置")
                        deleteTarget = null
                        deleteStage = 0
                        activity.recreate()
                    } else {
                        ToastUtil.show(context, "删除失败")
                    }
                } catch (t: Throwable) {
                    ToastUtil.show(context, "删除失败：" + t.message)
                }
            }
            .setNegativeButton("取消") { _, _ -> deleteTarget = null; deleteStage = 0 }
            .show()
    }
    Spacer(Modifier.height(16.dp))

    // 模块功能：全局配置（不分账号），与上面的「按账号配置」并列放在配置页更合理
    SmallTitle(text = "模块功能")
    CardColumn {
        // 这几项原先是「按账号」存在账号配置里，现改为全局配置 AppConfig（模块级，不分账号）
        var newRpc by remember { mutableStateOf(AppConfig.INSTANCE.newRpc ?: true) }
        BooleanSwitch("使用新接口", newRpc, summary = "最低支持 v10.3.96.8100") {
            AppConfig.INSTANCE.newRpc = it
            AppConfig.save()
            newRpc = it
            // 换接口要重挂 RPC bridge，必须让注入进程整体重启（只重载配置不够）
            activity.broadcastRestart()
        }
        var showToast by remember { mutableStateOf(AppConfig.INSTANCE.showToast ?: true) }
        BooleanSwitch("气泡提示", showToast) {
            AppConfig.INSTANCE.showToast = it
            AppConfig.save()
            showToast = it
            activity.broadcastReloadConfig()
        }
        // 气泡纵向偏移：一级界面没有整数控件，用 ArrowPreference 展开输入框，输入即保存
        var toastOffsetY by remember { mutableStateOf((AppConfig.INSTANCE.toastOffsetY ?: 0).toString()) }
        var offsetExpanded by remember { mutableStateOf(false) }
        ArrowPreference(
            title = "气泡纵向偏移",
            summary = if (toastOffsetY.isEmpty()) "0 px（正数向下）" else "$toastOffsetY px（正数向下）",
            onClick = { offsetExpanded = !offsetExpanded }
        )
        if (offsetExpanded) {
            top.yukonga.miuix.kmp.basic.TextField(
                value = toastOffsetY,
                onValueChange = { text ->
                    // 只接受整数（允许开头一个负号），改完立刻写回并让注入进程重载
                    val filtered = text.filterIndexed { index, c -> c.isDigit() || (c == '-' && index == 0) }
                    toastOffsetY = filtered
                    filtered.toIntOrNull()?.let { value ->
                        AppConfig.INSTANCE.toastOffsetY = value
                        AppConfig.save()
                        activity.broadcastReloadConfig()
                    }
                },
                // 不要 label：它会作为浮动小标题显示在输入框内部（与上方行标题重复）；单位说明放到上面的 summary 里
                label = "",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        // 任务线程数：0=自动；超过 2 提示易异常
        var taskThreadCount by remember { mutableStateOf((AppConfig.INSTANCE.getTaskThreadCount() ?: 0).toString()) }
        var threadExpanded by remember { mutableStateOf(false) }
        ArrowPreference(
            title = "任务线程数",
            summary = when {
                taskThreadCount.toIntOrNull() == null || taskThreadCount.toInt() <= 0 -> "自动（按模型数）"
                taskThreadCount.toInt() > 2 -> "核心 $taskThreadCount，最大 ${taskThreadCount.toInt() * 3}；设置过多容易异常哟~"
                else -> "核心 $taskThreadCount，最大 ${taskThreadCount.toInt() * 3}"
            },
            onClick = { threadExpanded = !threadExpanded }
        )
        if (threadExpanded) {
            top.yukonga.miuix.kmp.basic.TextField(
                value = taskThreadCount,
                onValueChange = { text ->
                    val filtered = text.filter { it.isDigit() }.take(2)
                    taskThreadCount = filtered
                    filtered.toIntOrNull()?.let { value ->
                        if (value in 1..16) {
                            AppConfig.INSTANCE.setTaskThreadCount(value)
                            AppConfig.save()
                            activity.broadcastReloadConfig()
                        }
                    }
                },
                label = "",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        var enableOnGoing by remember { mutableStateOf(AppConfig.INSTANCE.enableOnGoing ?: false) }
        BooleanSwitch("开启状态栏禁删", enableOnGoing) {
            AppConfig.INSTANCE.enableOnGoing = it
            AppConfig.save()
            enableOnGoing = it
            activity.broadcastReloadConfig()
        }
        var closeCaptchaDialog by remember { mutableStateOf(AppConfig.INSTANCE.closeCaptchaDialog ?: true) }
        BooleanSwitch("屏蔽部分弹窗", closeCaptchaDialog) {
            AppConfig.INSTANCE.closeCaptchaDialog = it
            AppConfig.save()
            closeCaptchaDialog = it
            activity.broadcastReloadConfig()
        }
        var gameAutoCapture by remember { mutableStateOf(AppConfig.INSTANCE.gameAutoCapture ?: true) }
        BooleanSwitch("开启抓包（含小程序数据）", gameAutoCapture, summary = "抓取支付宝小程序/小游戏网络请求与响应；关闭后不安装抓包 hook") {
            AppConfig.INSTANCE.gameAutoCapture = it
            if (!it) AppConfig.INSTANCE.gameCaptureActive = false
            AppConfig.save()
            gameAutoCapture = it
            activity.broadcastReloadConfig()
        }
        var gameCaptureActive by remember { mutableStateOf(AppConfig.INSTANCE.gameCaptureActive ?: false) }
        BooleanSwitch("抓包重点监控（手动开始/停止）", gameCaptureActive,
            summary = "开启后去支付宝里重点操作小程序，模块额外记录该时段请求") {
            AppConfig.INSTANCE.gameCaptureActive = it
            AppConfig.save()
            gameCaptureActive = it
            activity.broadcastReloadConfig()
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
fun SettingsTab(activity: MiuixMainActivity) {
    val context = LocalContext.current

    Text(
        text = "设置",
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        color = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
    )

    SmallTitle(text = "功能设置")
    CardColumn {
        ArrowPreference(
            title = "好友统计",
            onClick = { context.startActivity(Intent(context, MiuixFriendStatsActivity::class.java)) }
        )
        ArrowPreference(
            title = "扩展功能",
            onClick = { context.startActivity(Intent(context, MiuixExtensionsActivity::class.java)) }
        )
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "系统设置")
    CardColumn {
        // 「所有文件访问」：授予后配置与日志直接写手机内部存储（与旧版 voltx 相同），
        // 未授予时暂存应用媒体目录并同步给宿主，功能不受影响
        val hasAllFilesAccess = activity.hasAllFiles
        ArrowPreference(
            title = "所有文件访问",
            summary = if (hasAllFilesAccess) {
                "已授予：配置写入内部存储 /" + FileUtil.ROOT_DIRECTORY_NAME
            } else {
                "未授予：暂存应用媒体目录，点击授权后写入内部存储"
            },
            onClick = {
                try {
                    PermissionUtil.checkOrRequestFilePermissions(activity)
                    activity.hasRequestedPermission = true
                } catch (e: Exception) {
                    ToastUtil.show(context, "申请权限失败")
                }
            }
        )
        var iconHidden by remember { mutableStateOf(activity.isIconHidden()) }
        BooleanSwitch("隐藏图标", iconHidden) {
            activity.toggleHideIcon()
            iconHidden = activity.isIconHidden()
        }
        var logViewByRun by remember { mutableStateOf(AppConfig.INSTANCE.logViewByRun ?: false) }
        BooleanSwitch("日志查看方式切换", logViewByRun) {
            AppConfig.INSTANCE.logViewByRun = it
            AppConfig.save()
            logViewByRun = it
        }
        var darkMode by remember { mutableStateOf(AppConfig.INSTANCE.darkMode ?: false) }
        BooleanSwitch("深色模式", darkMode) {
            AppConfig.INSTANCE.darkMode = it
            AppConfig.save()
            darkMode = it
            activity.recreate()
        }
        var followSystem by remember { mutableStateOf(AppConfig.INSTANCE.followSystem ?: true) }
        BooleanSwitch("跟随系统设置", followSystem) {
            AppConfig.INSTANCE.followSystem = it
            AppConfig.save()
            followSystem = it
            activity.recreate()
        }
        var batteryPerm by remember { mutableStateOf(AppConfig.INSTANCE.batteryPerm ?: true) }
        BooleanSwitch("为支付宝申请后台运行权限", batteryPerm) {
            AppConfig.INSTANCE.batteryPerm = it
            AppConfig.save()
            batteryPerm = it
        }
        if (batteryPerm) {
            val hasPerm = try {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                pm?.isIgnoringBatteryOptimizations("com.eg.android.AlipayGphone") == true
            } catch (e: Exception) {
                false
            }
            if (!hasPerm) {
                ArrowPreference(
                    title = "立即申请权限",
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                data = Uri.parse("package:" + "com.eg.android.AlipayGphone")
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            ToastUtil.show(context, "申请权限失败")
                        }
                    }
                )
            }
        }
    }
    Spacer(Modifier.height(16.dp))

    SmallTitle(text = "关于")
    CardColumn {
        ArrowPreference(
            title = "关于应用",
            onClick = { context.startActivity(Intent(context, MiuixAboutActivity::class.java)) }
        )
    }
    Spacer(Modifier.height(16.dp))

}

@Composable
fun BooleanSwitch(title: String, checked: Boolean, summary: String? = null, onCheckedChange: (Boolean) -> Unit) {
    SwitchPreference(
        title = title,
        summary = summary,
        checked = checked,
        onCheckedChange = onCheckedChange
    )
}

@Composable
fun CardColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    // Card 只传 modifier：preference 行直接作为子项，行的左右缩进交给行自身的 insideMargin。
    // 之前给 Card 传 insideMargin 会把所有行整体往里缩，行自带的方形按压高亮就成了"悬在卡片里的方框"；
    // 让行顶满卡片宽度后，高亮是一条通栏色带，圆角由卡片自身裁剪处理。
    Card(modifier = modifier.fillMaxWidth()) {
        content()
    }
}
