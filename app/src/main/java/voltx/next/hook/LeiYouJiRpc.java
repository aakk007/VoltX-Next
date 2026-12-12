package voltx.next.hook;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Arrays;

import voltx.next.util.XHelpers;

import voltx.next.util.Log;

/** 芝麻粒乐游记静默 RPC：MtopService 直调 + 授权码换 token。 */
public final class LeiYouJiRpc {

    private static final String TAG = "乐游记静默RPC";
    private static final String REFERER = "https://2018073060792690.hybrid.alipay-eco.com/index.html";
    private static final String APP_ID = "2018073060792690";

    private static volatile String accessToken;
    private static volatile String asac;

    private LeiYouJiRpc() {
    }

    public static void test() {
        ride();
        try {
            MtopSender.Result r = voltx.next.model.task.sesameDog
                    .SesameDogRpcCall.pageroute();
            Log.record("XuDog pageroute ok=" + r.ok + " note=" + r.note + " data=" + r.body());
            new voltx.next.model.task.sesameDog.SesameDog().run();
        } catch (Throwable t) {
            Log.err(TAG, "XuDog pageroute err:", t);
        }
    }

    public static void ride() {
        try {
            JSONObject idx = index();
            refreshToken();
            String playingId = "";
            try {
                playingId = idx.getJSONObject("data").getJSONObject("playingIndexResult")
                        .optString("playingId", "");
            } catch (Throwable ignored) {
            }
            if (playingId.isEmpty()) {
                Log.record("乐游记静默RPC⏭️ 无 playingId，先打开乐游记页面");
                return;
            }
            for (int i = 0; i < 120; i++) {
                JSONObject r = forward(playingId);
                if (r == null) {
                    break;
                }
                JSONObject data = r.optJSONObject("data");
                if (data == null) {
                    break;
                }
                String next = data.optString("playingId", playingId);
                if (!next.isEmpty()) {
                    playingId = next;
                }
                JSONObject event = data.optJSONObject("eventInfo");
                String eventId = event == null ? "" : event.optString("eventId", "");
                if (!eventId.isEmpty()) {
                    Log.record("乐游记静默RPC🎴 处理关卡事件 " + eventId);
                    completePopup(eventId);
                }
                JSONObject taskPopup = data.optJSONObject("taskPopupInfo");
                String popupTaskId = taskPopup == null ? "" : taskPopup.optString("taskId", "");
                if (!popupTaskId.isEmpty()) {
                    Log.record("乐游记静默RPC🧾 处理任务弹窗 " + popupTaskId);
                    completePopup(popupTaskId);
                }
                String node = data.optString("forwardNode", "");
                Log.record("乐游记静默RPC🚴 第" + (i + 1) + "次 进度="
                        + data.optString("currentSiteProgress", "?") + " node=" + node);
                if (node.contains("END") || node.contains("FINISH")) {
                    Log.record("乐游记静默RPC🏁 到达终点");
                    break;
                }
                Thread.sleep(1200L);
            }
        } catch (Throwable t) {
            Log.err(TAG, "ride err:", t);
        }
    }

    /**
     * 完成活动内的一个任务弹窗(浏览商品/广告/首页等)。
     *
     * <p>抓包实测流程: preDone 报「开始做」→ 停留指定秒数 → done 报「已完成」。
     * 请求体只有 taskId; 任务类型只影响需要停留的时长, 服务端按两次调用的时间差判定。
     *
     * @param waitMs 停留时长, 必须覆盖任务要求的浏览秒数(含 0.7s 余量)
     * @return done 是否成功
     */
    public static boolean completeTask(String taskId, long waitMs) {
        if (taskId == null || taskId.isEmpty()) {
            return false;
        }
        String body = "{\"taskId\":\"" + taskId + "\"}";
        try {
            MtopSender.Result pre = MtopSender.send("mtop.alisports.messi.taskcenter.preDone",
                    "1.0", body, true, null);
            Log.record("任务中心: preDone " + taskId + " -> "
                    + (pre == null ? "无响应" : pre.brief() + " | " + pre.note));
            long sleep = Math.max(0L, Math.min(waitMs, 20000L));
            if (sleep > 0) {
                Thread.sleep(sleep);
            }
            MtopSender.Result done = MtopSender.send("mtop.alisports.activity.taskcenter.done",
                    "1.0", body, true, null);
            Log.record("任务中心: done " + taskId + " -> "
                    + (done == null ? "无响应" : done.brief() + " | " + done.note));
            return done != null && done.ok;
        } catch (Throwable t) {
            Log.err(TAG, "completeTask err:", t);
            return false;
        }
    }

    private static void completePopup(String taskId) {
        completeTask(taskId, 5200L);
    }

    public static String ensureToken() {
        if (accessToken == null || accessToken.isEmpty()) {
            refreshToken();
        }
        return accessToken;
    }

    public static String getAsac() {
        return asac;
    }

    public static JSONObject index() {
        JSONObject r = MtopUtil.call("mtop.alisports.play.sesamedog.index", "1.0",
                "{\"exposureNum\":0,\"dogVersion\":\"3.0\"}", REFERER, asac, accessToken, false, true);
        Log.record("乐游记静默RPC index=" + r);
        return r;
    }


    private static String fetchAuthCode() {
        try {
            ClassLoader cl = ApplicationHook.getClassLoader();
            if (cl == null) {
                return null;
            }
            Class<?> proxy = cl.loadClass("com.alibaba.ariver.kernel.common.RVProxy");
            Class<?> serviceCls = cl.loadClass("com.alibaba.ariver.permission.api.proxy.Oauth2AuthCodeService");
            Object service = proxy.getMethod("get", Class.class).invoke(null, serviceCls);
            if (service == null) {
                Log.i(TAG, "Oauth2AuthCodeService 未就绪");
                return null;
            }
            Class<?> reqCls = cl.loadClass("com.alibaba.ariver.permission.openauth.model.request.AuthExecuteRequestModel");
            Object req = reqCls.newInstance();
            reqCls.getMethod("setAppId", String.class).invoke(req, APP_ID);
            reqCls.getMethod("setCurrentPageUrl", String.class).invoke(req,
                    "https://2018073060792690.hybrid.alipay-eco.com/index.html");
            reqCls.getMethod("setFromSystem", String.class).invoke(req, "mobilegw_android");
            reqCls.getMethod("setScopeNicks", java.util.List.class).invoke(req,
                    Arrays.asList("auth_user", "auth_stepcounter", "ant_zhimali_open"));
            reqCls.getMethod("setState", String.class).invoke(req,
                    "QnJpbmcgc21hbGwgYW5kIGJlYXV0aWZ1bCBjaGFuZ2VzIHRvIHRoZSB3b3JsZA==");
            Object result = service.getClass().getMethod("executeAuth", reqCls).invoke(service, req);
            if (result == null) {
                return null;
            }
            String code = (String) result.getClass().getMethod("getAuthCode").invoke(result);
            Boolean ok = (Boolean) result.getClass().getMethod("getSuccess").invoke(result);
            Log.record("乐游记静默RPC authCode ok=" + ok + " code="
                    + (code == null ? "null" : code.substring(0, Math.min(8, code.length())) + "***"));
            return code;
        } catch (Throwable t) {
            Log.err(TAG, "fetchAuthCode err:", t);
            return null;
        }
    }

    public static boolean refreshToken() {
        try {
            String code = fetchAuthCode();
            Log.record("乐游记静默RPC authCode=" + (code == null ? "null" : code.substring(0, Math.min(8, code.length())) + "***"));
            if (code == null || code.isEmpty()) {
                return false;
            }
            JSONObject data = new JSONObject();
            data.put("alisp_app_key", "alisp500055");
            data.put("appid", APP_ID);
            data.put("auth_code", code);
            data.put("mode", 1);
            data.put("scope", "auth_user,auth_stepcounter,ant_zhimali_open");
            data.put("sub_appkey", "");
            JSONObject r = MtopUtil.call("mtop.alisports.passport.account.auth.alipaygrant", "2.0",
                    data.toString(), REFERER, null, null, false, true);
            Log.record("乐游记静默RPC alipaygrant=" + r);
            if (r == null) {
                return false;
            }
            JSONObject d = r.optJSONObject("data");
            String token = null;
            if (d != null) {
                JSONObject alisp = d.optJSONObject("alispData");
                if (alisp != null) {
                    token = alisp.optString("access_token", alisp.optString("sso_token", null));
                }
                if (token == null || token.isEmpty()) {
                    token = d.optString("accessToken", d.optString("ssoToken", d.optString("access_token", null)));
                }
                asac = d.optString("asac", asac);
            }
            if (token != null && !token.isEmpty() && !"null".equals(token)) {
                accessToken = token;
                Log.record("乐游记静默RPC token 获取成功");
                return true;
            }
        } catch (Throwable t) {
            Log.err(TAG, "refreshToken err:", t);
        }
        return false;
    }

    public static JSONObject forward(String playingKey) {
        String token = accessToken == null ? "" : accessToken;
        String data = "{\"accessToken\":\"" + token + "\",\"extendData\":\"{\\\"chn\\\":\\\"\\\"}\",\"playingKey\":\""
                + (playingKey == null ? "" : playingKey) + "\"}";
        JSONObject r = MtopUtil.call("mtop.alisports.play.sesamedog.forward", "1.0",
                data, REFERER, asac, token, true, true);
        Log.record("乐游记静默RPC forward=" + r);
        return r;
    }
}
