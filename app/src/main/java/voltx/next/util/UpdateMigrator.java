package voltx.next.util;

import java.util.Collection;
import java.util.Map;

import voltx.next.BuildConfig;
import voltx.next.data.ConfigV2;
import voltx.next.data.ModelField;
import voltx.next.data.ModelFields;
import voltx.next.data.RuntimeInfo;
import voltx.next.util.idMap.AutoBlackListMap;
import voltx.next.util.idMap.UserIdMap;

/**
 * 版本升级迁移：每个新版本首次启动时清空自动/手动任务黑名单，
 * 避免旧版本因接口失效留下的黑名单阻碍新版重试。
 * <p>迁移标记放在 RuntimeInfo（按账号、立即落盘），不写 AppConfig，避免与 UI 进程整文件覆盖。
 */
public final class UpdateMigrator {

    private static final String KEY = "migration.blackListClearedVersion";

    private UpdateMigrator() {
    }

    public static synchronized void onVersionChanged() {
        try {
            String current = BuildConfig.VERSION_NAME;
            RuntimeInfo info = RuntimeInfo.getInstance();
            if (current != null && current.equals(info.getString(KEY))) {
                return;
            }
            int cleared = 0;
            // 必须清 ConfigV2 里已加载的那批字段：getFields() 会新建一份默认字段并覆盖模型实例，
            // 使运行时开关全部退回默认值（配置文件仍是用户设置，界面与执行不一致）。
            for (ModelFields fields : ConfigV2.INSTANCE.getModelFieldsMap().values()) {
                if (fields == null) {
                    continue;
                }
                for (ModelField<?> field : fields.values()) {
                    if (field == null || field.getCode() == null) {
                        continue;
                    }
                    String code = field.getCode();
                    if (!code.endsWith("TaskList") && !code.endsWith("BlackList")
                            && !code.endsWith("blackList")) {
                        continue;
                    }
                    Object value = field.getValue();
                    if (value instanceof Collection) {
                        int before = ((Collection<?>) value).size();
                        ((Collection<?>) value).clear();
                        cleared += before;
                    } else if (value instanceof Map) {
                        int before = ((Map<?, ?>) value).size();
                        ((Map<?, ?>) value).clear();
                        cleared += before;
                    }
                }
            }
            AutoBlackListMap.ensureLoaded();
            int autoCount = AutoBlackListMap.getMap().size();
            AutoBlackListMap.clear();
            AutoBlackListMap.save();
            ConfigV2.save(UserIdMap.getCurrentUid(), true);
            MessageUtil.setPresetSeedSuppressed(true);
            info.put(KEY, current);
            Log.record("版本升级迁移：已清空任务黑名单 " + cleared + " 项，自动拉黑记录 " + autoCount + " 条");
        } catch (Throwable t) {
            Log.err("UpdateMigrator", "onVersionChanged err:", t);
        }
    }
}
