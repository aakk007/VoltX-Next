package voltx.next.model.task.antGame;

import org.json.JSONObject;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import voltx.next.util.Log;
import voltx.next.util.StringUtil;

/**
 * 从游戏小程序的请求里学习已知协议：gamesapi2 的 /v2/zfb/taskReport。
 * <p>只提取 gid/action/channel/version/appId/host 这些可重建字段，
 * 后续由 {@link GameSpecPlayer} 用模块自己的登录 + 上报流程重放。
 */
public final class GameCaptureExtractor {

    private static final String TAG = "GameCapture";

    private static final Pattern APP_ID_IN_REFERER = Pattern.compile(
            "https?://([0-9]{8,})\\.hybrid\\.alipay-eco\\.com");
    private static final Pattern HOST_IN_REPORT_URL = Pattern.compile(
            "https?://([^/]+)/v2/zfb/taskReport");

    private GameCaptureExtractor() {
    }

    /**
     * @param urls    本次请求候选 URL
     * @param body    请求体（已是裸 JSON）
     * @param strings 请求对象里收集到的字符串（用于从 referer 提取 appId）
     */
    public static void learn(List<String> urls, String body, List<String> strings) {
        try {
            if (StringUtil.isEmpty(body)) {
                return;
            }
            if (body.startsWith("data=")) {
                body = java.net.URLDecoder.decode(body.substring(5), "UTF-8");
            }
            if (!body.startsWith("{")) {
                return;
            }
            JSONObject jo = new JSONObject(body);
            String gid = jo.optString("gid", "");
            String action = jo.optString("action_code", "");
            if (StringUtil.isEmpty(gid) || StringUtil.isEmpty(action)) {
                return;
            }
            String host = "";
            if (urls != null) {
                for (String url : urls) {
                    Matcher matcher = HOST_IN_REPORT_URL.matcher(url == null ? "" : url);
                    if (matcher.find()) {
                        host = matcher.group(1);
                        break;
                    }
                }
            }
            if (StringUtil.isEmpty(host) || !host.contains(GameSpec.DEFAULT_HOST)) {
                // 只学习已知游戏服；其它厂商协议不碰，避免误重放
                return;
            }
            String appId = jo.optString("appId", "");
            if (StringUtil.isEmpty(appId) && strings != null) {
                for (String s : strings) {
                    if (s == null) {
                        continue;
                    }
                    Matcher matcher = APP_ID_IN_REFERER.matcher(s);
                    if (matcher.find()) {
                        appId = matcher.group(1);
                        break;
                    }
                }
            }
            if (StringUtil.isEmpty(appId)) {
                return;
            }
            GameSpec spec = new GameSpec();
            spec.appId = appId;
            spec.gid = gid;
            spec.action = action;
            spec.channel = jo.optString("action_finish_channel", "");
            spec.version = jo.optString("version", jo.optString("v", ""));
            spec.host = host;
            spec.title = gid;
            spec.learnedAt = System.currentTimeMillis();
            GameSpecStore.upsert(spec);
        } catch (Throwable t) {
            Log.i(TAG, "learn skip: " + t.getMessage());
        }
    }
}
