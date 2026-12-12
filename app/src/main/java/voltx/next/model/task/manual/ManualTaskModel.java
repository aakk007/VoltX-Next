package voltx.next.model.task.manual;

import android.content.Context;
import android.content.Intent;

import voltx.next.VoltXNextApplication;
import voltx.next.data.ModelFields;
import voltx.next.data.ModelGroup;
import voltx.next.data.modelFieldExt.EmptyModelField;
import voltx.next.data.task.ModelTask;
import voltx.next.util.Log;

/**
 * 手动任务面板（参考 Sesame-AG 的 ManualTaskScreen，用配置页按钮实现，不额外加 Activity）。
 * 这些按钮只在模块 App 里可点；点击后广播给注入进程执行，避免在 UI 进程碰 Xposed 类。
 */
public class ManualTaskModel extends ModelTask {

    public static final String ACTION = "com.eg.android.AlipayGphone.voltxnext.manualTask";

    @Override
    public String getName() {
        return "手动任务";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.OTHER;
    }

    @Override
    public ModelFields getFields() {
        ModelFields fields = new ModelFields();
        fields.addField(new EmptyModelField("manualWhackMole", "手动执行 | 森林打地鼠", () -> send("whackMole")));
        fields.addField(new EmptyModelField("manualEnergyRain", "手动执行 | 能量雨", () -> send("energyRain")));
        fields.addField(new EmptyModelField("manualSendBackAnimal", "手动执行 | 庄园遣返小鸡", () -> send("sendBackAnimal")));
        fields.addField(new EmptyModelField("manualFarmGame", "手动执行 | 庄园游戏改分", () -> send("farmGame")));
        return fields;
    }

    /** 手动任务不参与自动调度 */
    @Override
    public Boolean check() {
        return false;
    }

    @Override
    public void run() {
    }

    private void send(String task) {
        try {
            Context context = VoltXNextApplication.getContext();
            if (context == null) {
                return;
            }
            Intent intent = new Intent(ACTION);
            intent.putExtra("task", task);
            context.sendBroadcast(intent);
            Log.record("手动任务已提交: " + task);
        } catch (Throwable t) {
            Log.err("ManualTaskModel", "send manual task err:", t);
        }
    }
}
