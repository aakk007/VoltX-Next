package voltx.next.model.task.youthPrivilege;

import voltx.next.data.ModelFields;
import voltx.next.data.modelFieldExt.BooleanModelField;
import voltx.next.model.task.rewardSupport.IsolatedRewardTask;
import voltx.next.model.task.rewardSupport.RewardRunPolicy;
import voltx.next.util.Log;
import org.json.JSONObject;

public final class YouthPrivilege extends IsolatedRewardTask {
    private BooleanModelField checkIn;

    @Override
    public String getName() {
        return "青春特权签到";
    }

    @Override
    protected void addFields(ModelFields modelFields) {
        BooleanModelField booleanModelField = new BooleanModelField("checkIn", "领取签到奖励", false);
        this.checkIn = booleanModelField;
        modelFields.addField(booleanModelField);
    }

    @Override
    protected void execute(IsolatedRewardTask.Run run) throws Exception {
        JSONObject jSONObjectOptJSONObject = run.query("alipay.membertangram.biz.rpc.student.queryCheckInModel", "[{\"chInfo\":\"ch_appcenter__chsub_9patch\",\"skipTaskModule\":false}]").optJSONObject("studentCheckInInfo");
        if (jSONObjectOptJSONObject == null) {
            Log.record(getName() + "：未返回签到状态，本轮结束");
            return;
        }
        if (!RewardRunPolicy.mayCheckIn(jSONObjectOptJSONObject.optString("action"))) {
            Log.record(getName() + "：当前没有可执行的签到动作");
            return;
        }
        if (!this.checkIn.getValue().booleanValue()) {
            Log.record(getName() + "：可签到，领取开关未开启");
            return;
        }
        if (run.onceToday("checkIn", "alipay.membertangram.biz.rpc.student.checkIn", "[{\"source\":\"ch_appcenter__chsub_9patch\"}]", new IsolatedRewardTask.Allowed() {
            @Override
            public final boolean isAllowed() {
                return YouthPrivilege.this.checkIn.getValue().booleanValue();
            }
        }) != null) {
            Log.record(getName() + "：签到接口返回成功");
        }
    }
}
