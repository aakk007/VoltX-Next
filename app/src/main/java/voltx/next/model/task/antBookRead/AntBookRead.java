package voltx.next.model.task.antBookRead;

import org.json.JSONArray;
import org.json.JSONObject;
import voltx.next.data.ModelFields;
import voltx.next.data.ModelGroup;
import voltx.next.data.task.ModelTask;
import voltx.next.data.RuntimeInfo;
import voltx.next.model.base.TaskCommon;
import voltx.next.data.modelFieldExt.BooleanModelField;
import voltx.next.util.Log;
import voltx.next.util.RandomUtil;
import voltx.next.util.StringUtil;

public class AntBookRead extends ModelTask {
    private static final String TAG = AntBookRead.class.getSimpleName();
    private BooleanModelField readBook;

    @Override
    public String getName() {
        return "读书听书";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.OTHER;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        modelFields.addField(readBook = new BooleanModelField("readBook", "读书听书 | 自动任务", false));
        return modelFields;
    }

    @Override
    public Boolean check() {
        if (!Boolean.TRUE.equals(readBook.getValue())
                || TaskCommon.IS_ENERGY_TIME || !TaskCommon.IS_AFTER_8AM) {
            return false;
        }
        long executeTime = RuntimeInfo.getInstance().getLong("antBookRead", 0);
        return System.currentTimeMillis() - executeTime >= 21600000;
    }

    @Override
    public void run() {
        try {
            RuntimeInfo.getInstance().put("antBookRead", System.currentTimeMillis());
            queryTaskCenterPage();
            queryTask();
            queryTreasureBox();
        } catch (Throwable t) {
            Log.i(TAG, "start.run err:");
            Log.printStackTrace(TAG, t);
        }
    }

    private static void queryTaskCenterPage() {
        try {
            String s = AntBookReadRpcCall.queryTaskCenterPage();
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                JSONObject data = jo.optJSONObject("data");
                if (data == null) {
                    return;
                }
                String todayPlayDurationText = data.optJSONObject("benefitAggBlock") == null ? ""
                        : data.optJSONObject("benefitAggBlock").optString("todayPlayDurationText", "");
                if (todayPlayDurationText.isEmpty()) {
                    return;
                }
                int PlayDuration = Integer.parseInt(StringUtil.getSubString(todayPlayDurationText, "今日听读时长", "分钟"));
                if (PlayDuration < 450) {
                    jo = new JSONObject(AntBookReadRpcCall.queryHomePage());
                    if (jo.optBoolean("success")) {
                        JSONObject homeData = jo.optJSONObject("data");
                        JSONArray cards = homeData == null ? null : homeData.optJSONArray("dynamicCardList");
                        if (cards == null || cards.length() == 0) {
                            return;
                        }
                        JSONObject cardData = cards.optJSONObject(0) == null ? null
                                : cards.optJSONObject(0).optJSONObject("data");
                        JSONArray bookList = cardData == null ? null : cardData.optJSONArray("bookList");
                        if (bookList == null || bookList.length() == 0) {
                            return;
                        }
                        int bookListLength = bookList.length();
                        int postion = RandomUtil.nextInt(0, bookListLength - 1);
                        JSONObject book = bookList.getJSONObject(postion);
                        String bookId = book.getString("bookId");
                        jo = new JSONObject(AntBookReadRpcCall.queryReaderContent(bookId));
                        if (jo.optBoolean("success")) {
                            JSONObject readerData = jo.optJSONObject("data");
                            if (readerData == null) {
                                return;
                            }
                            String nextChapterId = readerData.optString("nextChapterId", "");
                            JSONObject readerHome = readerData.optJSONObject("readerHomePageVO");
                            String name = readerHome == null ? bookId : readerHome.optString("name", bookId);
                            if (nextChapterId.isEmpty()) {
                                return;
                            }
                            for (int i = 0; i < 17; i++) {
                                int energy = 0;
                                jo = new JSONObject(AntBookReadRpcCall.syncUserReadInfo(bookId, nextChapterId));
                                if (jo.optBoolean("success")) {
                                    jo = new JSONObject(AntBookReadRpcCall.queryReaderForestEnergyInfo(bookId));
                                    if (jo.optBoolean("success")) {
                                        JSONObject energyData = jo.optJSONObject("data");
                                        String tips = energyData == null ? "" : energyData.optString("tips", "");
                                        if (tips.contains("已得")) {
                                            energy = Integer.parseInt(StringUtil.getSubString(tips, "已得", "g"));
                                        }
                                        Log.forest("阅读书籍📚[" + name + "]#累计能量" + energy + "g");
                                    }
                                }
                                if (energy >= 150) {
                                    break;
                                }
                                Thread.sleep(1500L);
                            }
                        }
                    }
                }
            } else {
                Log.record(jo.optString("resultDesc", "任务中心返回失败"));
            }
        } catch (Throwable t) {
            Log.i(TAG, "queryTaskCenterPage err:");
            Log.printStackTrace(TAG, t);
        }
    }

    private static void queryTask() {
        boolean doubleCheck = false;
        try {
            String s = AntBookReadRpcCall.queryTaskCenterPage();
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                JSONObject data = jo.optJSONObject("data");
                JSONObject module = data == null ? null : data.optJSONObject("userTaskListModuleVO");
                JSONArray userTaskGroupList = module == null ? null : module.optJSONArray("userTaskGroupList");
                if (userTaskGroupList == null) {
                    return;
                }
                for (int i = 0; i < userTaskGroupList.length(); i++) {
                    jo = userTaskGroupList.optJSONObject(i);
                    if (jo == null) {
                        continue;
                    }
                    JSONArray userTaskList = jo.optJSONArray("userTaskList");
                    if (userTaskList == null) {
                        continue;
                    }
                    for (int j = 0; j < userTaskList.length(); j++) {
                        JSONObject taskInfo = userTaskList.optJSONObject(j);
                        if (taskInfo == null) {
                            continue;
                        }
                        String taskStatus = taskInfo.optString("taskStatus", "");
                        String taskType = taskInfo.optString("taskType", "");
                        String title = taskInfo.optString("title", "");
                        if ("TO_RECEIVE".equals(taskStatus)) {
                            if ("READ_MULTISTAGE".equals(taskType)) {
                                JSONArray multiSubTaskList = taskInfo.optJSONArray("multiSubTaskList");
                                for (int k = 0; multiSubTaskList != null && k < multiSubTaskList.length(); k++) {
                                    JSONObject subTask = multiSubTaskList.optJSONObject(k);
                                    if (subTask != null && "TO_RECEIVE".equals(subTask.optString("taskStatus", ""))) {
                                        collectTaskPrize(subTask.optString("taskId", ""), taskType, title);
                                    }
                                }
                            } else {
                                collectTaskPrize(taskInfo.optString("taskId", ""), taskType, title);
                            }
                        } else if ("NOT_DONE".equals(taskStatus)) {
                            if ("AD_VIDEO_TASK".equals(taskType)) {
                                String taskId = taskInfo.optString("taskId", "");
                                for (int m = 0; m < 5; m++) {
                                    taskFinish(taskId, taskType);
                                    Thread.sleep(1500L);
                                    collectTaskPrize(taskId, taskType, title);
                                    Thread.sleep(1500L);
                                }
                            } else if ("FOLLOW_UP".equals(taskType) || "JUMP".equals(taskType)) {
                                String taskId = taskInfo.optString("taskId", "");
                                taskFinish(taskId, taskType);
                                doubleCheck = true;
                            }
                        }
                    }
                }
                if (doubleCheck)
                    queryTask();
            } else {
                Log.record(jo.getString("resultDesc"));
                Log.i(s);
            }
        } catch (Throwable t) {
            Log.i(TAG, "queryTask err:");
            Log.printStackTrace(TAG, t);
        }
    }

    private static void collectTaskPrize(String taskId, String taskType, String name) {
        try {
            String s = AntBookReadRpcCall.collectTaskPrize(taskId, taskType);
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                JSONObject data = jo.optJSONObject("data");
                if (data != null) {
                    int coinNum = data.optInt("coinNum", 0);
                    Log.other("阅读任务📖[" + name + "]#" + coinNum);
                }
            }
        } catch (Throwable t) {
            Log.i(TAG, "collectTaskPrize err:");
            Log.printStackTrace(TAG, t);
        }
    }

    private static void taskFinish(String taskId, String taskType) {
        try {
            String s = AntBookReadRpcCall.taskFinish(taskId, taskType);
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {

            }
        } catch (Throwable t) {
            Log.i(TAG, "taskFinish err:");
            Log.printStackTrace(TAG, t);
        }
    }

    private static void queryTreasureBox() {
        try {
            String s = AntBookReadRpcCall.queryTreasureBox();
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                JSONObject data = jo.optJSONObject("data");
                JSONObject treasureBoxVo = data == null ? null : data.optJSONObject("treasureBoxVo");
                if (treasureBoxVo == null) {
                    return;
                }
                if (treasureBoxVo.has("countdown"))
                    return;
                String status = treasureBoxVo.optString("status", "");
                if ("CAN_OPEN".equals(status)) {
                    jo = new JSONObject(AntBookReadRpcCall.openTreasureBox());
                    if (jo.optBoolean("success")) {
                        JSONObject openData = jo.optJSONObject("data");
                        if (openData != null) {
                            int coinNum = openData.optInt("coinNum", 0);
                            Log.other("阅读任务📖[打开宝箱]#" + coinNum);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            Log.i(TAG, "queryTreasureBox err:");
            Log.printStackTrace(TAG, t);
        }
    }
}
