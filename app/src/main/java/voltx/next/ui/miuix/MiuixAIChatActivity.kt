package voltx.next.ui.miuix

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import voltx.next.model.normal.answerAI.AnswerAI
import voltx.next.util.ToastUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 扩展功能：AI 对话。复用「功能-其他-AI答」里配置的 OpenAI 兼容接口。 */
class MiuixAIChatActivity : MiuixBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent { AIChatScreen(this) }
    }
}

private data class ChatMessage(val text: String, val fromUser: Boolean)

@Composable
fun AIChatScreen(activity: MiuixAIChatActivity) {
    val messages = remember { mutableStateListOf(ChatMessage("你好，我是 AI 助手。可以聊天，也可以说“开启森林收能量”“把健康岛全部关闭”等控制指令。", false)) }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    Scaffold(
        topBar = { LogTopBar(title = "AI 对话", onBack = { activity.finish() }) },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { msg ->
                    Box(
                        Modifier.fillMaxWidth(),
                        contentAlignment = if (msg.fromUser) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Text(
                            text = msg.text,
                            fontSize = 14.sp,
                            color = if (msg.fromUser) Color.White else MiuixTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .background(
                                    if (msg.fromUser) MiuixTheme.colorScheme.primary
                                    else MiuixTheme.colorScheme.surfaceContainer,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp)
                        )
                    }
                }
                if (loading) {
                    item { Text("AI 思考中…", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary) }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    label = "输入问题或控制指令",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.padding(horizontal = 4.dp))
                TextButton(
                    text = if (loading) "发送中" else "发送",
                    onClick = {
                        val text = input.trim()
                        if (text.isEmpty() || loading) return@TextButton
                        input = ""
                        messages.add(ChatMessage(text, true))
                        loading = true
                        scope.launch {
                            val reply = withContext(Dispatchers.IO) {
                                try {
                                    val command = AnswerAI.executeCommand(text)
                                    if (command != null) command else AnswerAI.ask(text)
                                } catch (t: Throwable) {
                                    "AI 请求失败：" + (t.message ?: t.javaClass.simpleName)
                                }
                            }
                            loading = false
                            messages.add(ChatMessage(reply.ifBlank { "AI 未返回内容，请检查接口配置。" }, false))
                        }
                    }
                )
            }
        }
    }
    LaunchedEffect(messages.size, loading) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }
}
