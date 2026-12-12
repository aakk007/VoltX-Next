package voltx.next.model.task.antGame;

import org.json.JSONObject;

/**
 * 从游戏小程序请求里学习到的「登录 + 上报」协议参数。
 * <p>只保存可重建的字段（appId/gid/action/channel/version/host），
 * 不保存 token、reqId、timestamp、sign 等一次性数据。
 */
public class GameSpec {

    public static final String DEFAULT_HOST = "gamesapi2.aslk2018.com";

    public String appId = "";
    public String gid = "";
    public String action = "";
    public String channel = "";
    public String version = "";
    public String host = DEFAULT_HOST;
    public String title = "";
    public int requestsPerEgg = 2;
    public long learnedAt;

    public boolean replaySafe() {
        return appId != null && !appId.isEmpty()
                && gid != null && !gid.isEmpty()
                && action != null && !action.isEmpty()
                && host != null && host.contains(DEFAULT_HOST);
    }

    public String key() {
        return appId + "|" + gid + "|" + action;
    }

    public JSONObject toJson() {
        JSONObject jo = new JSONObject();
        try {
            jo.put("appId", appId);
            jo.put("gid", gid);
            jo.put("action", action);
            jo.put("channel", channel);
            jo.put("version", version);
            jo.put("host", host);
            jo.put("title", title);
            jo.put("requestsPerEgg", requestsPerEgg);
            jo.put("learnedAt", learnedAt);
        } catch (Throwable ignored) {
        }
        return jo;
    }

    public static GameSpec fromJson(JSONObject jo) {
        if (jo == null) {
            return null;
        }
        GameSpec spec = new GameSpec();
        spec.appId = jo.optString("appId", "");
        spec.gid = jo.optString("gid", "");
        spec.action = jo.optString("action", "");
        spec.channel = jo.optString("channel", "");
        spec.version = jo.optString("version", "");
        spec.host = jo.optString("host", DEFAULT_HOST);
        spec.title = jo.optString("title", "");
        spec.requestsPerEgg = Math.max(1, jo.optInt("requestsPerEgg", 2));
        spec.learnedAt = jo.optLong("learnedAt", 0);
        return spec.replaySafe() ? spec : null;
    }
}
