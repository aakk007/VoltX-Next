package voltx.next.model.task.antGame;

import voltx.next.hook.ApplicationHook;
import voltx.next.hook.AuthCodeHelper;
import voltx.next.util.Log;
import voltx.next.util.idMap.UserIdMap;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Random;

/**
 * 用抓包学习到的 {@link GameSpec} 重放游戏服的任务上报。
 * <p>与 {@link GameTask} 走同一套协议，只是 appId/gid/action/channel/version 来自抓包；
 * token、reqId 每次都重新生成，绝不重放抓包里的旧凭据。
 */
public final class GameSpecPlayer {

    private GameSpecPlayer() {
    }

    public static int reportSync(GameSpec spec, String gameType, int eggCount, String channelOverride) {
        if (spec == null || !spec.replaySafe() || eggCount <= 0) {
            return 0;
        }
        String reportUid = UserIdMap.getCurrentUid();
        if (reportUid == null) {
            return 0;
        }
        String token = login(spec);
        if (token == null || token.isEmpty()) {
            Log.error("抓包游戏⚠️登录失败[" + spec.gid + "]，放弃上报");
            return 0;
        }
        int required = Math.max(1, eggCount * Math.max(1, spec.requestsPerEgg));
        int success = 0;
        for (int i = 1; i <= required; i++) {
            if (!reportUid.equals(UserIdMap.getCurrentUid())) {
                Log.record("抓包游戏⚠️账号已切换，停止上报");
                break;
            }
            if (!reportOnce(spec, token, gameType, i, required, channelOverride)) {
                break;
            }
            success++;
            if (i < required) {
                try {
                    Thread.sleep(1000 + new Random().nextInt(2000));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        return success;
    }

    private static String login(GameSpec spec) {
        HttpURLConnection conn = null;
        try {
            String authCode = AuthCodeHelper.getAuthCode(spec.appId);
            String reqId = System.currentTimeMillis() + "_" + (new Random().nextInt(350) + 1);
            JSONObject body = new JSONObject();
            body.put("v", spec.version);
            body.put("code", authCode);
            body.put("pf", "zfb");
            body.put("reqId", reqId);
            body.put("gid", spec.gid);
            body.put("version", spec.version);

            conn = open("https://" + spec.host + "/v2/game/login", spec.appId, spec.version);
            conn.setRequestProperty("alipayMiniMark", "");
            write(conn, body.toString());
            String response = read(conn);
            JSONObject res = new JSONObject(response);
            if (res.optInt("code") == 1) {
                JSONObject data = res.optJSONObject("data");
                if (data != null) {
                    return data.optString("token", "");
                }
            }
            Log.error("抓包游戏⚠️登录接口返回异常: " + response);
        } catch (Throwable t) {
            Log.error("抓包游戏🚨登录异常: " + t.getMessage());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return null;
    }

    private static boolean reportOnce(GameSpec spec, String token, String gameType, int current, int total,
                                      String channelOverride) {
        HttpURLConnection conn = null;
        try {
            String reqId = System.currentTimeMillis() + "_" + (new Random().nextInt(90) + 10);
            JSONObject body = new JSONObject();
            body.put("v", spec.version);
            body.put("version", spec.version);
            body.put("reqId", reqId);
            body.put("gid", spec.gid);
            body.put("action_code", spec.action);
            body.put("action_finish_channel",
                    channelOverride != null && !channelOverride.isEmpty() ? channelOverride : spec.channel);

            conn = open("https://" + spec.host + "/v2/zfb/taskReport", spec.appId, spec.version);
            conn.setRequestProperty("authorization", token);
            conn.setRequestProperty("alipayMiniMark", "");
            conn.setRequestProperty("referer", "https://" + spec.appId + ".hybrid.alipay-eco.com/"
                    + spec.appId + "/" + spec.version + "/index.html");
            write(conn, body.toString());
            String response = read(conn);
            JSONObject res = new JSONObject(response);
            if (res.optInt("code") == 1) {
                if (spec.requestsPerEgg > 0 && current % spec.requestsPerEgg == 0) {
                    Log.i("抓包游戏📈" + gameType + "[" + current + "/" + total + "]");
                }
                return true;
            }
            Log.error("抓包游戏⚠️第" + current + "次上报失败: " + response);
        } catch (Throwable t) {
            Log.error("抓包游戏🚨第" + current + "次上报异常: " + t);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return false;
    }

    private static HttpURLConnection open(String url, String appId, String version) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10_000);
        conn.setReadTimeout(15_000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("User-Agent", dynamicUa());
        conn.setRequestProperty("x-release-type", "ONLINE");
        conn.setRequestProperty("referer", "https://" + appId + ".hybrid.alipay-eco.com/"
                + appId + "/" + version + "/index.html");
        return conn;
    }

    private static void write(HttpURLConnection conn, String body) throws Exception {
        try (OutputStreamWriter writer = new OutputStreamWriter(conn.getOutputStream(), StandardCharsets.UTF_8)) {
            writer.write(body);
        }
    }

    private static String read(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                code >= 200 && code <= 299 ? conn.getInputStream() : conn.getErrorStream(),
                StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private static String dynamicUa() {
        String systemUa = System.getProperty("http.agent");
        if (systemUa == null || systemUa.isEmpty()) {
            systemUa = "Mozilla/5.0 (Linux; Android 11)";
        }
        String alipayVer = String.valueOf(ApplicationHook.getAlipayVersion());
        return systemUa + " NebulaSDK/1.8.100112 Nebula AliApp(AP/" + alipayVer + ") AlipayClient/" + alipayVer;
    }
}
