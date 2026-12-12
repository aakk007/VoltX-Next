package voltx.next;

import android.app.Application;
import android.content.Context;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;
import voltx.next.data.RunType;
import voltx.next.data.ViewAppInfo;

/**
 * 模块自身 App 进程的 Application。
 * <p>
 * libxposed / LSPosed 在本模块「已被 LSPosed 启用」时，会通过模块 APK 内的 XposedProvider
 * 把 XposedService 推送到本进程；收到 onServiceBind 即代表已启用，
 * 与支付宝是否运行、是否加载配置都无关。
 */
public class VoltXNextApplication extends Application implements XposedServiceHelper.OnServiceListener {

    private static volatile Context appContext;

    public static Context getContext() {
        return appContext;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        appContext = getApplicationContext();
        XposedServiceHelper.registerListener(this);
        // 模块 App 的配置/日志与宿主不是同一份，始终起同步：
        // 已授权写内部存储，未授权写媒体镜像，两种情况都靠它和宿主对齐，不依赖 root
        if (voltx.next.util.FileUtil.isModuleAppProcess()) {
            voltx.next.util.MirrorSync.get().start(appContext);
        }
    }

    @Override
    public void onServiceBind(XposedService service) {
        android.util.Log.i("VoltXNext", "onServiceBind framework=" + service.getFrameworkName()
                + " scope=" + service.getScope());
        ViewAppInfo.setRunTypeByCode(RunType.MODEL.getCode());
    }

    @Override
    public void onServiceDied(XposedService service) {
        android.util.Log.i("VoltXNext", "onServiceDied");
        ViewAppInfo.setRunTypeByCode(RunType.DISABLE.getCode());
    }
}
