package voltx.next.hook;

import android.util.Pair;

import org.json.JSONObject;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import voltx.next.util.Log;

/** 把 SesameX 的 MtopUtil 精简移植：直接走宿主 MtopService.syncRequestFastJson。 */
public final class MtopUtil {

    private static final String TAG = "MtopUtil";

    private MtopUtil() {
    }

    public static JSONObject call(String api, String version, String dataText,
                                  String referer, String asac, String token,
                                  boolean needWua, boolean usePost) {
        try {
            ClassLoader cl = ApplicationHook.getClassLoader();
            Object service = ApplicationHook.getServiceObject("com.alipay.android.phone.mobilesdk.mtop.MtopService");
            if (cl == null || service == null) {
                Log.i(TAG, "MtopService 不可用");
                return null;
            }
            Class<?> methodEnum = cl.loadClass("mtopsdk.mtop.domain.MethodEnum");
            Object method = methodEnum.getField(usePost ? "POST" : "GET").get(null);
            Object headers = cl.loadClass(voltx.next.util.ClassUtil.JSON_OBJECT_NAME).newInstance();
            Map<String, Object> headerMap = (Map<String, Object>) headers;
            headerMap.put("alty_ext", "version=2");
            if (referer != null && !referer.isEmpty()) headerMap.put("Referer", referer);
            if (token != null && !token.isEmpty()) headerMap.put("alty_sso_token", token);
            if (asac != null && !asac.isEmpty()) headerMap.put("asac", asac);

            HashMap<String, Object> req = new HashMap<>();
            req.put("apiName", api);
            req.put("apiVersion", version == null ? "1.0" : version);
            req.put("usePost", method);
            req.put("needEcodeSign", Boolean.FALSE);
            req.put("needWua", needWua);
            req.put("needHttps", Boolean.TRUE);
            req.put("needSpdy", Boolean.TRUE);
            req.put("headers", headers);
            req.put("dataText", dataText);
            req.put("timeout", -1);
            req.put("shouldSkipAutoLogin", Boolean.FALSE);
            req.put("ignore_aliauth_autologin", Boolean.FALSE);

            Method sync = service.getClass().getMethod("syncRequestFastJson", Map.class);
            Object result = sync.invoke(service, req);
            if (result instanceof Pair) {
                Object body = ((Pair<?, ?>) result).second;
                if (body != null) {
                    Log.i(TAG, "MtopService " + api + " -> " + body);
                    return new JSONObject(String.valueOf(body));
                }
            }
            Log.i(TAG, "MtopService " + api + " 响应为空");
            return null;
        } catch (Throwable t) {
            Log.err(TAG, "MtopService 调用失败 " + api, t);
            return null;
        }
    }
}
