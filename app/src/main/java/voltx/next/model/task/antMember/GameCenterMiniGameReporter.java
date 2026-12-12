package voltx.next.model.task.antMember;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import voltx.next.model.task.antGame.MiniGameTaskTable;
import voltx.next.model.task.antGame.MiniGameVendorReporter;
import voltx.next.util.Log;

/**
 * 游戏中心「赚现金 / P2E」小游戏上报适配器。
 *
 * <p>这里不再重复实现各厂商协议，统一转交项目现有的
 * {@link MiniGameVendorReporter}（已按 {@link MiniGameTaskTable} 覆盖 100+ 款小游戏）。
 * GR 原版为每款游戏单独写登录/上报体，维护成本高；本适配器只保留
 * 「appId → 游戏元信息 + action 匹配 + 次数换算」这一层。
 */
public final class GameCenterMiniGameReporter {

    private static final String TAG = "GameCenterMiniGame";

    /** 游戏中心 P2E 任务的统一 channel，抓包值。 */
    public static final String CHANNEL = "P2E_GAME_TRAN_CHANNEL";

    private static final Pattern TIMES = Pattern.compile("(\\d+)\\s*(次|局|个|关|把|场)");

    private static String channelOverride = "";

    private GameCenterMiniGameReporter() {
    }

    public static void setChannelOverride(String channel) {
        channelOverride = channel == null ? "" : channel;
    }

    public static String channelOf(Spec spec) {
        if (!channelOverride.isEmpty()) {
            return channelOverride;
        }
        return spec != null && spec.channel != null && !spec.channel.isEmpty() ? spec.channel : CHANNEL;
    }

    /** 游戏中心任务对应的游戏元信息。 */
    public static final class Spec {
        public final String appId;
        public final String title;
        public final String action;
        public final String altAction;
        public final String channel;
        public final String version;
        public final String gid;
        public final String sdk;

        Spec(String appId, String title, String action, String altAction,
             String channel, String version, String gid, String sdk) {
            this.appId = appId;
            this.title = title;
            this.action = action;
            this.altAction = altAction;
            this.channel = channel;
            this.version = version;
            this.gid = gid;
            this.sdk = sdk;
        }

        public Spec withAction(String newAction) {
            return new Spec(appId, title, newAction, altAction, channel, version, gid, sdk);
        }
    }

    public static Spec specOf(String appId) {
        if (appId == null || appId.isEmpty()) {
            return null;
        }
        MiniGameTaskTable.Game game = MiniGameTaskTable.get(appId);
        if (game == null) {
            return null;
        }
        String action = "";
        String alt = "";
        List<MiniGameTaskTable.Action> actions = game.actions;
        if (actions != null && !actions.isEmpty()) {
            action = actions.get(0).code;
            if (actions.size() > 1) {
                alt = actions.get(1).code;
            }
        }
        return new Spec(appId, game.name, action, alt, CHANNEL, game.version,
                MiniGameTaskTable.param(appId, "gid"), game.sdk);
    }

    public static boolean supports(String appId) {
        return appId != null && MiniGameTaskTable.get(appId) != null
                && MiniGameVendorReporter.supports(appId);
    }

    public static String supportedTitles() {
        StringBuilder sb = new StringBuilder();
        for (MiniGameTaskTable.Game game : MiniGameTaskTable.all().values()) {
            if (sb.length() > 0) {
                sb.append('、');
            }
            sb.append(game.name);
        }
        return sb.toString();
    }

    /** 从「累计游玩3次」「完成2局」等任务描述里取目标次数，取不到按 1 次。 */
    public static int requiredTimes(String actionDesc) {
        if (actionDesc == null || actionDesc.isEmpty()) {
            return 1;
        }
        Matcher matcher = TIMES.matcher(actionDesc);
        if (matcher.find()) {
            try {
                return Math.max(1, Math.min(20, Integer.parseInt(matcher.group(1))));
            } catch (NumberFormatException ignored) {
            }
        }
        return 1;
    }

    /**
     * 按次数上报。返回实际完成次数（0 表示当前环境不支持该游戏或上报失败）。
     */
    public static int report(Spec spec, int times) {
        if (spec == null || spec.appId == null || spec.appId.isEmpty()) {
            return 0;
        }
        String action = spec.action == null ? "" : spec.action;
        if (action.isEmpty()) {
            return 0;
        }
        int count = Math.max(1, Math.min(20, times));
        try {
            boolean ok = MiniGameVendorReporter.report(
                    spec.appId, spec.title, channelOf(spec), action, count, "GameCenterP2eTaskList");
            Log.i(TAG, "上报[" + spec.title + "] action=" + action
                    + " times=" + count + " sdk=" + spec.sdk + " ok=" + ok);
            return ok ? count : 0;
        } catch (Throwable t) {
            Log.error(TAG, "report " + spec.title + " err: " + t);
            return 0;
        }
    }
}
