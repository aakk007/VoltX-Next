package voltx.next.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import voltx.next.data.AppConfig
import voltx.next.data.ConfigPreload
import voltx.next.data.ConfigV2
import voltx.next.data.Model
import voltx.next.data.ModelField
import voltx.next.data.ModelGroup
import voltx.next.data.modelFieldExt.ChoiceModelField
import voltx.next.data.modelFieldExt.EmptyModelField
import voltx.next.data.modelFieldExt.IntegerModelField
import voltx.next.data.modelFieldExt.SelectAndCountModelField
import voltx.next.data.modelFieldExt.SelectAndCountOneModelField
import voltx.next.data.modelFieldExt.SelectModelField
import voltx.next.data.modelFieldExt.SelectOneModelField
import voltx.next.entity.IdAndName
import voltx.next.entity.KVNode
import voltx.next.util.FileUtil
import voltx.next.util.JsonUtil
import voltx.next.util.Log
import voltx.next.util.StringUtil
import voltx.next.util.ToastUtil
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MiuixSettingsActivity : MiuixBaseActivity() {

    companion object {
        const val EXTRA_USER_ID = "userId"
    }

    private var userId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = intent.getStringExtra(EXTRA_USER_ID)
        Model.initAllModel()
        ConfigPreload.prepare(userId)
        setAppContent {
            SettingsContent(this, userId)
        }
    }

    override fun onBackPressed() {
        save()
        super.onBackPressed()
    }

    /** 顶部返回按钮与系统返回统一入口：先保存再退出（与三级/四级保持一致）。 */
    fun saveAndFinish() {
        save()
        finish()
    }

    /**
     * 统一落盘入口（二级/三级/四级同款实现）：
     * 先用 hasFieldChanges() 短路「无字段级改动」的情况，确认有改动后走 force=true，
     * 避免 ConfigV2.save() 内部再重复做一次全量序列化比较。
     * <p>写盘失败也要出声：只提示成功会让用户以为存上了，实际改动无声消失。
     */
    fun save() {
        if (!ConfigV2.hasFieldChanges()) return
        if (ConfigV2.save(userId, true)) {
            ToastUtil.show(this, "保存成功！")
            sendRestartIfNeeded()
        } else {
            ToastUtil.show(this, "保存失败，改动未落盘")
        }
    }

    private fun sendRestartIfNeeded() {
        if (!StringUtil.isEmpty(userId)) {
            try {
                val intent = Intent("com.eg.android.AlipayGphone.voltxnext.restart")
                if (!ConfigV2.isGlobalPage(userId)) intent.putExtra("userId", userId)
                sendBroadcast(intent)
            } catch (th: Throwable) {
                Log.printStackTrace(th)
            }
        }
    }

    /**
     * 打开一条搜索命中：选择型字段直接进四级编辑页；
     * 其余类型进三级页，并把字段名当搜索词带过去，进去即只剩该字段。
     */
    internal fun openFieldHit(hit: FieldHit) {
        if (hit.field.type in SELECTION_FIELD_TYPES) {
            startActivity(
                Intent(this, MiuixSelectionEditActivity::class.java).apply {
                    putExtra(MiuixSelectionEditActivity.EXTRA_USER_ID, userId)
                    putExtra(MiuixSelectionEditActivity.EXTRA_GROUP_CODE, hit.groupCode)
                    putExtra(MiuixSelectionEditActivity.EXTRA_FIELD_CODE, hit.field.code)
                    putExtra(MiuixSelectionEditActivity.EXTRA_MODEL_CODE, hit.modelCode)
                }
            )
        } else {
            startActivity(
                Intent(this, MiuixGroupFieldsActivity::class.java).apply {
                    putExtra(MiuixGroupFieldsActivity.EXTRA_USER_ID, userId)
                    putExtra(MiuixGroupFieldsActivity.EXTRA_GROUP_CODE, hit.groupCode)
                    putExtra(MiuixGroupFieldsActivity.EXTRA_SEARCH_QUERY, hit.field.name ?: hit.field.code)
                }
            )
        }
    }
}

@Composable
fun SettingsContent(activity: MiuixSettingsActivity, userId: String?) {
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            val file = ConfigPreload.getConfigFile(userId)
            try {
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    file.inputStream().use { it.copyTo(os) }
                }
                ToastUtil.show(context, "导出成功！")
            } catch (e: Exception) {
                ToastUtil.show(context, "导出失败！")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                if (text.isNullOrBlank()) throw IllegalArgumentException("empty config")
                Model.initAllModel()
                if (!ConfigV2.importFromText(text)) throw IllegalArgumentException("not a config_v2 json")
                // 覆盖前先备份现有配置：全局模式跳过账号备份，避免串配置
                if (!AppConfig.isGlobalConfigMode(userId)) {
                    FileUtil.backupConfigV2BeforeWrite(userId ?: "")
                    FileUtil.backupConfigV2WithRolling(if (StringUtil.isEmpty(userId)) "默认" else userId!!)
                }
                val json = ConfigV2.INSTANCE.toSaveStr()
                val target = ConfigPreload.getConfigFile(userId)
                if (!FileUtil.write2File(json, target)) throw IllegalStateException("write config failed")
                ConfigV2.load(userId)
                if (!StringUtil.isEmpty(userId)) {
                    try {
                        val intent = Intent("com.eg.android.AlipayGphone.voltxnext.restart")
                        intent.putExtra("userId", userId)
                        context.sendBroadcast(intent)
                    } catch (th: Throwable) {
                        Log.printStackTrace(th)
                    }
                }
                ConfigPreload.prepare(userId)
                ToastUtil.show(context, "导入成功！")
            } catch (e: Exception) {
                Log.printStackTrace(e)
                ToastUtil.show(context, "导入失败：" + (e.message ?: ""))
            }
        }
    }

    // ============ 二级:分组目录 ============
    Scaffold(
        topBar = {
            LogTopBar(
                title = "配置设置",
                onBack = { activity.saveAndFinish() },
                onImport = { importLauncher.launch("*/*") },
                onExport = { exportLauncher.launch("[" + (userId ?: "默认") + "]-config_v2.json") },
                onClear = { showDeleteDialog = true }
            )
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        // 全局字段搜索：搜到任意分组下的配置项，直接跳到可编辑处，
        // 免去「进分组→进三级页→再搜一次」的来回切换（如清理各模块黑名单）
        var searchQuery by remember { mutableStateOf("") }
        val query = searchQuery.trim()
        // 命中项连同归属一起攒好，用于结果行显示与跳转
        val hits = remember(query) {
            if (query.isEmpty()) emptyList() else buildFieldHits(query)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            var globalConfigMode by remember { mutableStateOf(AppConfig.isGlobalConfigMode(userId)) }
            BooleanSwitch(
                "使用全局配置",
                globalConfigMode,
                summary = "全局模式：本账号编辑/执行共用 global_config_v2.json；关闭则为账号独立配置"
            ) { enabled ->
                val uid = userId ?: "默认"
                try {
                    // 切换前先落盘当前配置，避免丢改动
                    ConfigV2.save(uid, true)
                    AppConfig.setGlobalConfigMode(uid, enabled)
                    AppConfig.save()
                    ConfigV2.load(userId)
                    ConfigPreload.prepare(userId)
                    globalConfigMode = enabled
                    ToastUtil.show(activity, if (enabled) "已切换为全局配置" else "已切换为账号配置")
                    try {
                        activity.sendBroadcast(Intent("com.eg.android.AlipayGphone.voltxnext.restart").putExtra("userId", userId))
                    } catch (th: Throwable) {
                        Log.printStackTrace(th)
                    }
                } catch (e: Exception) {
                    Log.printStackTrace(e)
                    ToastUtil.show(activity, "切换失败: ${e.message}")
                }
            }
            // 搜索框：与三级/四级页同款
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "",
                    modifier = Modifier.weight(1f),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "搜索",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            Text(
                                "×",
                                fontSize = 16.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(end = 12.dp).clickable { searchQuery = "" }
                            )
                        }
                    }
                )
            }

            if (query.isNotEmpty()) {
                // ============ 搜索结果 ============
                if (hits.isEmpty()) {
                    SmallTitle(text = "无匹配字段")
                } else {
                    // 标题里已是「分组 | 字段名」，summary 再给模型名，两者合起来足以区分同名字段
                    CardColumn {
                        hits.forEach { hit ->
                            ArrowPreference(
                                title = hit.field.name ?: hit.field.code,
                                summary = hit.modelName,
                                onClick = { activity.openFieldHit(hit) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            } else {
                // ============ 配置分组目录 ============
                CardColumn {
                    ModelGroup.values().forEach { g ->
                        if (Model.getGroupModelConfig(g).isNotEmpty()) {
                            ArrowPreference(title = g.getName(), onClick = {
                                activity.startActivity(
                                    Intent(activity, MiuixGroupFieldsActivity::class.java).apply {
                                        putExtra(MiuixGroupFieldsActivity.EXTRA_USER_ID, userId)
                                        putExtra(MiuixGroupFieldsActivity.EXTRA_GROUP_CODE, g.name)
                                    }
                                )
                            })
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (showDeleteDialog) {
                ConfirmDialog(
                    title = "警告",
                    text = "确认删除该配置？",
                    onConfirm = {
                        showDeleteDialog = false
                        if (ConfigPreload.getConfigFile(userId).let { voltx.next.util.FileUtil.deleteFile(it) }) {
                            ToastUtil.show(context, "配置删除成功")
                        }
                        activity.finish()
                    },
                    onDismiss = { showDeleteDialog = false }
                )
            }
        }
    }

}

/** 可在四级页编辑的字段类型（与三级页的分派保持一致） */
private val SELECTION_FIELD_TYPES = setOf("SELECT", "SELECT_ONE", "SELECT_AND_COUNT", "SELECT_AND_COUNT_ONE")

/** 一条搜索命中：字段本身 + 它所属的分组与模型（跳转与展示都需要） */
internal data class FieldHit(
    val groupCode: String,
    val modelCode: String,
    val modelName: String,
    val field: ModelField<*>
)

/**
 * 在全部模块的可见字段里搜关键字，返回命中项。
 * <p>可见性沿用三级页的判据（依赖的父字段未激活则不可见），保证搜到的字段点进去能看到。
 */
private fun buildFieldHits(query: String): List<FieldHit> {
    val result = ArrayList<FieldHit>()
    ModelGroup.values().forEach { group ->
        Model.getGroupModelConfig(group).values.forEach { modelConfig ->
            val visible = modelConfig.fields.values.filter { it.isVisible(modelConfig) }
            visible.forEach { field ->
                if (fieldMatchesSearch(query, field)) {
                    result.add(
                        FieldHit(
                            groupCode = group.name,
                            modelCode = modelConfig.getCode(),
                            modelName = modelConfig.name ?: "",
                            field = field
                        )
                    )
                }
            }
        }
    }
    return result
}

/**
 * 配置字段编辑项（原地展开编辑）。
 *
 * 值为「只写内存」：任何变更只调用 setObjectValue() 落在 ConfigV2 单例上，不触发磁盘写入。
 * 统一落盘由所在页面的退出流程负责（MiuixGroupFieldsActivity.saveAndFinish() / onBackPressed()），
 * 避免每次拨开关、每次提交输入都做一次「全量序列化 + 写盘 + 备份检查」。
 */
@Composable
fun FieldItem(field: ModelField<*>, onFieldChanged: (() -> Unit)? = null) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FieldItemBody(field, onFieldChanged)
        // 字段说明统一在这里渲染；BOOLEAN 的说明由 SwitchPreference(summary) 承载，不重复
        val description = field.description
        if (field.type != "BOOLEAN" && !description.isNullOrBlank()) {
            Text(
                text = description,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
            )
        }
    }
}

@Composable
private fun FieldItemBody(field: ModelField<*>, onFieldChanged: (() -> Unit)? = null) {
    // 用字段名唯一标识展开状态，避免 LazyColumn 复用导致错位
    val fieldKey = "${field.type}:${field.name}"
    var expanded by remember { mutableStateOf(false) }
    var expandedFieldKey by remember { mutableStateOf<String?>(null) }
    when {
        field.type == "BOOLEAN" -> {
            // 以字段编码为 key：行被复用/重排时不要沿用上一个字段的勾选状态
            var checked by remember(field.code) { mutableStateOf(field.value as? Boolean ?: false) }
            var farmThresholdWarning by remember(field.code) { mutableStateOf(false) }
            SwitchPreference(
                title = field.name ?: "",
                summary = field.description,
                checked = checked,
                onCheckedChange = {
                    if (it && field.code == "farmFoodFullCustomEnabled") {
                        // 先不落库，等用户看完整警告并二次确认
                        farmThresholdWarning = true
                    } else {
                        checked = it
                        field.setObjectValue(it)
                        onFieldChanged?.invoke()
                    }
                }
            )
            if (farmThresholdWarning) {
                ConfirmDialog(
                    title = "开启自定义满饲料阈值？",
                    text = "开启后，当饲料即将满仓时，领取大于剩余仓位的饲料会损失超出部分。\n\n" +
                            "例如：饲料仓上限 1800g，当前 1750g，领取 90g 只会到账 50g，损失 40g。\n\n" +
                            "关闭时使用默认余量 90g；余量填 0 表示不限制领取，直到服务端拒绝。确认开启？",
                    onConfirm = {
                        farmThresholdWarning = false
                        checked = true
                        field.setObjectValue(true)
                        onFieldChanged?.invoke()
                    },
                    onDismiss = { farmThresholdWarning = false }
                )
            }
        }

        field.type in listOf("INTEGER", "MULTIPLY_INTEGER") -> {
            val context = LocalContext.current
            val imf = field as? IntegerModelField
            val maxLimit = imf?.maxLimit
            val lowerLimit = imf?.minLimit
            val current = (field as? IntegerModelField.MultiplyIntegerModelField)?.getConfigValue()?.toInt() ?: (field.value as? Int ?: 0)
            val limitHint = when {
                lowerLimit == null && maxLimit == null -> ""
                lowerLimit != null && lowerLimit < 0 -> "（-1 表示按最大额度）"
                lowerLimit != null && maxLimit != null -> "（${lowerLimit}~${maxLimit}）"
                maxLimit != null -> "（上限 ${maxLimit}）"
                else -> "（下限 ${lowerLimit}）"
            }
            if (imf != null && imf.isSlider && lowerLimit != null && maxLimit != null) {
                var sliderValue by remember(fieldKey) { mutableFloatStateOf(current.toFloat()) }
                SliderPreference(
                    title = field.name ?: "",
                    value = sliderValue,
                    valueRange = lowerLimit.toFloat()..maxLimit.toFloat(),
                    valueText = sliderValue.roundToInt().toString(),
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = {
                        val v = sliderValue.roundToInt().coerceIn(lowerLimit, maxLimit)
                        field.setConfigValue(v.toString())
                        onFieldChanged?.invoke()
                    }
                )
            } else {
                if (expandedFieldKey != fieldKey) {
                    expanded = false
                    expandedFieldKey = null
                }
                ArrowPreference(
                    title = field.name ?: "",
                    summary = if (limitHint.isEmpty()) current.toString() else "$current$limitHint",
                    onClick = {
                        expanded = !expanded
                        expandedFieldKey = fieldKey
                    }
                )
                if (expanded) {
                    var text by remember { mutableStateOf(current.toString()) }
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp).padding(horizontal = 16.dp)) {
                        TextField(
                            value = text,
                            onValueChange = { input ->
                                val filtered = input.filterIndexed { index, c -> c.isDigit() || (c == '-' && index == 0) }
                                text = filtered
                                val parsed = filtered.toIntOrNull()
                                val belowMin = lowerLimit != null && (parsed == null || parsed < lowerLimit)
                                val aboveMax = maxLimit != null && (parsed == null || parsed > maxLimit)
                                if (!belowMin && !aboveMax) {
                                    field.setConfigValue(parsed.toString())
                                    onFieldChanged?.invoke()
                                }
                            },
                            label = "",
                        )
                    }
                }
            }
        }

        field.type in listOf("STRING", "TEXT") -> {
            if (expandedFieldKey != fieldKey) {
                expanded = false
                expandedFieldKey = null
            }
            ArrowPreference(
                title = field.name ?: "",
                summary = field.configValue,
                onClick = {
                    expanded = !expanded
                    expandedFieldKey = fieldKey
                }
            )
            if (expanded) {
                var text by remember { mutableStateOf(field.configValue ?: "") }
                Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp).padding(horizontal = 16.dp)) {
                    TextField(
                        value = text,
                        onValueChange = {
                            text = it
                            field.setObjectValue(it)
                            onFieldChanged?.invoke()
                        },
                        label = "",
                    )
                }
            }
        }

        field.type == "READ_TEXT" || field.type == "URL_TEXT" -> {
            ArrowPreference(title = field.name ?: "", summary = field.configValue)
        }

        field.type in listOf("SELECT", "SELECT_ONE", "SELECT_AND_COUNT", "SELECT_AND_COUNT_ONE") -> {} // 由 GroupFieldsPage 处理
        field.type == "EMPTY" -> {
            val emf = field as? EmptyModelField
            ArrowPreference(title = field.name ?: "", onClick = { emf?.clickRunner?.run() })
        }

        field.type == "LIST" -> {
            val list = (field.value as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            if (expandedFieldKey != fieldKey) {
                expanded = false
                expandedFieldKey = null
            }
            ArrowPreference(
                title = field.name ?: "",
                summary = list.joinToString(","),
                onClick = {
                    expanded = !expanded
                    expandedFieldKey = fieldKey
                }
            )
            if (expanded) {
                var text by remember { mutableStateOf(list.joinToString("\n")) }
                Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp).padding(horizontal = 16.dp)) {
                    TextField(
                        value = text,
                        onValueChange = { input ->
                            text = input
                            field.setObjectValue(input.lines().map { it.trim() }.filter { it.isNotEmpty() })
                            onFieldChanged?.invoke()
                        },
                        label = "",
                        singleLine = false,
                        maxLines = 8,
                    )
                }
            }
        }

        field.type == "CHOICE" -> {
            val cmf = field as? ChoiceModelField
            val choiceArray = cmf?.expandKey ?: emptyArray()
            val current = field.value as? Int ?: 0
            if (expandedFieldKey != fieldKey) {
                expanded = false
                expandedFieldKey = null
            }
            ArrowPreference(
                title = field.name ?: "",
                summary = choiceArray.getOrNull(current),
                onClick = {
                    expanded = !expanded
                    expandedFieldKey = fieldKey
                }
            )
            if (expanded) {
                var sel by remember { mutableStateOf(current) }
                Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    choiceArray.forEachIndexed { index, opt ->
                        // 点选即生效（不再需要保存按钮）
                        RadioButtonPreference(
                            title = opt,
                            selected = sel == index,
                            onClick = {
                                sel = index
                                field.setObjectValue(index)
                                onFieldChanged?.invoke()
                            }
                        )
                    }
                }
            }
        }

        else -> {
            Text(text = field.name ?: "", color = MiuixTheme.colorScheme.onBackground)
        }
    }
}
