package voltx.next.ui.miuix

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import voltx.next.data.ModelGroup
import voltx.next.util.Log

/** 各模块对应的支付宝入口 appId（用于「打开支付宝页面」按钮）。 */
internal fun alipayPageForGroup(group: ModelGroup?): String? {
    if (group == null) return null
    return when (group) {
        ModelGroup.FOREST, ModelGroup.FRIEND, ModelGroup.PROTECT, ModelGroup.SPECIES ->
            "alipays://platformapi/startapp?appId=60000002"
        ModelGroup.FARM -> "alipays://platformapi/startapp?appId=66666674"
        ModelGroup.STALL -> "alipays://platformapi/startapp?appId=68687809"
        ModelGroup.OCEAN -> "alipays://platformapi/startapp?appId=2021003115672468"
        ModelGroup.SPORTS -> "alipays://platformapi/startapp?appId=2021002116659397"
        else -> null
    }
}

internal fun openAlipayPage(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (e: Throwable) {
        Toast.makeText(context, "打开失败：支付宝未安装或页面不支持", Toast.LENGTH_SHORT).show()
        Log.printStackTrace(e)
    }
}
