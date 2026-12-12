package voltx.next.hook;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import voltx.next.data.AppConfig;
import voltx.next.util.Log;
import voltx.next.util.XHelpers;
import voltx.next.util.compat.XC_MethodHook;

/**
 * RPC 调试抓取（参考 SesameX 3.7.59 的 RpcDebugHook）。
 * 只在“使用新接口 + 抓包记录”同时开启时工作，记录 JSBRIDGE 调用与响应。
 */
public final class RpcDebugHook {

    private static final String TAG = "RpcDebugHook";
    private static final Set<String> HOOKED_LOADERS = new HashSet<>();
    private static volatile boolean mainHooked;

    private static final String[] KEYWORDS = {
            "antfarm", "antiep", "gamecenteruprod", "gameevent", "gameflash",
            "orchardListTask", "orchardIndex", "startApp", "checkAndShowCdpView", "submitUser"
    };

    private RpcDebugHook() {
    }

    public static boolean isEnabled() {
        try {
            return Boolean.TRUE.equals(AppConfig.INSTANCE.getNewRpc())
                    && Boolean.TRUE.equals(AppConfig.INSTANCE.getEnableDebugLog());
        } catch (Throwable t) {
            return false;
        }
    }

    /** 主进程：只挂两个核心入口，避免每个进程重复安装。 */
    public static synchronized void ensureMainDiagnostics(ClassLoader cl) {
        if (mainHooked || cl == null || !isEnabled()) {
            return;
        }
        int n = hookNamed(cl, "com.alibaba.ariver.commonability.network.rpc.RpcBridgeExtension", "rpc", "RpcBridgeExtension.rpc")
                + hookNamed(cl, "com.alipay.mobile.nebulabiz.rpc.H5RpcUtil", "rpcCall", "H5RpcUtil.rpcCall");
        if (n > 0) {
            mainHooked = true;
            Log.debug("RPC_DEBUG_MAIN_HOOK_OK n=" + n);
        }
    }

    /** 子进程：挂完整诊断入口。 */
    public static synchronized void hookDiagnostics(ClassLoader cl) {
        if (cl == null || !isEnabled() || !HOOKED_LOADERS.add(String.valueOf(cl))) {
            return;
        }
        hookNamed(cl, "com.alibaba.ariver.commonability.network.rpc.RpcBridgeExtension", "rpc", "RpcBridgeExtension.rpc");
        hookNamed(cl, "com.alibaba.ariver.engine.common.bridge.internal.DefaultNativeBridge", "sendToNative", "DefaultNativeBridge.sendToNative");
        hookNamed(cl, "com.alibaba.ariver.engine.common.bridge.dispatch.BridgeDispatcher", "dispatch", "BridgeDispatcher.dispatch");
        hookNamed(cl, "com.alibaba.ariver.engine.common.bridge.internal.DefaultBridgeCallback", "sendJSONResponse", "DefaultBridgeCallback.sendJSONResponse");
        hookNamed(cl, "com.alibaba.ariver.engine.common.bridge.internal.DefaultBridgeCallback", "sendBridgeResponse", "DefaultBridgeCallback.sendBridgeResponse");
        hookNamed(cl, "com.alipay.mobile.nebulacore.bridge.H5BridgeImpl", "sendToNative", "H5BridgeImpl.sendToNative");
        hookNamed(cl, "com.alipay.mobile.nebulacore.bridge.H5BridgeImpl", "sendToWeb", "H5BridgeImpl.sendToWeb");
        hookNamed(cl, "com.alipay.mobile.nebulacore.bridge.H5BridgeContextImpl", "sendBridgeResult", "H5BridgeContextImpl.sendBridgeResult");
        hookNamed(cl, "com.alipay.mobile.nebulabiz.rpc.H5RpcUtil", "rpcCall", "H5RpcUtil.rpcCall");
        hookNamed(cl, "com.alipay.mobile.common.rpc.RpcInvoker", "invoke", "RpcInvoker.invoke");
        hookNamed(cl, "com.alibaba.ariver.kernel.common.service.RVTransportService", "httpRequest", "RVTransportService.httpRequest");
        hookNamed(cl, "com.alibaba.ariver.commonability.network.http.HttpRequestClient", "httpRequest", "HttpRequestClient.httpRequest");
        hookNamed(cl, "com.alibaba.ariver.kernel.common.network.http.RVHttpClient", "request", "RVHttpClient.request");
        hookNamed(cl, "okhttp3.OkHttpClient", "newCall", "OkHttpClient.newCall");
    }

    private static int hookNamed(ClassLoader cl, String className, String methodName, String label) {
        int count = 0;
        try {
            Class<?> c = XHelpers.findClassIfExists(className, cl);
            if (c == null) {
                return 0;
            }
            for (Method m : c.getDeclaredMethods()) {
                if (!methodName.equals(m.getName())) {
                    continue;
                }
                try {
                    m.setAccessible(true);
                    XHelpers.hookMember(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                            if (!isEnabled() || !matches(p.args)) {
                                return;
                            }
                            try {
                                Log.debug("JSBRIDGE_CALL\n入口: " + label
                                        + "\n时间: " + System.currentTimeMillis()
                                        + "\n参数: " + stringify(p.args) + "\n");
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                    count++;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            Log.debug(TAG + " hook " + label + " err: " + t.getMessage());
        }
        return count;
    }

    private static boolean matches(Object[] args) {
        try {
            String s = Arrays.deepToString(args);
            for (String k : KEYWORDS) {
                if (s.contains(k)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String stringify(Object[] args) {
        if (args == null) {
            return "null";
        }
        try {
            return Arrays.deepToString(args);
        } catch (Throwable t) {
            return "null";
        }
    }
}
