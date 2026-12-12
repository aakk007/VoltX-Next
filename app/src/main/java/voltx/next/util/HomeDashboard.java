package voltx.next.util;

import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 首页仪表盘数据。
 * 数据来源：信息记录日志（info.yyyy-MM-dd.log），按模块执行时写入的结构化行解析。
 * 全部字段容错，取不到就保持默认值（-1 / 空串），界面显示"待获取"而不是生硬的 "--"。
 */
public class HomeDashboard {

    private static final String TAG = HomeDashboard.class.getSimpleName();

    /* 账号 */
    public String userName = "";

    /* 森林 */
    public int dayCollected = -1;      // 今日收取
    public int robbed = -1;            // 被收
    public int currentEnergy = -1;     // 当前能量
    public int certCount = -1;         // 证书

    /* PK 榜 */
    public String pkRankName = "";     // 段位名（永恒钻石）
    public String pkLevelName = "";    // 段位星级（一星）
    public int pkLevel = -1;
    public int pkRank = -1;            // 第几名
    public int pkSeasonEnergy = -1;    // 赛季能量
    public int pkSafeLine = -1;        // 保级线
    public int pkPromoteLine = -1;     // 晋级线
    /* 完整榜单：编号/名字/能量 */
    public final java.util.List<String[]> pkBoard = new java.util.ArrayList<>();

    /* 晋升区 */
    public int promoteCount = -1;      // 晋级名额
    public int maintainCount = -1;     // 保级名额
    public int dropCount = -1;         // 降级名额
    public String expectText = "";     // 预计晋级/保级/降级
    public String settleDate = "";     // 结算日期

    /* 1v1 能量挑战（「领先」卡片的数据源） */
    public String pvpSelfName = "";
    public int pvpSelfEnergy = -1;
    public int pvpSelfWin = -1;
    public String pvpRivalName = "";
    public int pvpRivalEnergy = -1;
    public int pvpRivalWin = -1;
    public String pvpStatus = "";      // 已转中文
    public boolean pvpSelfIsAttacker = true;

    /* 组队 */
    public int teamTodayWater = -1;    // 个人今日浇
    public int teamTotalWater = -1;    // 团队合计
    public int teamSize = -1;          // 团队人数
    public int teamTreeCount = -1;     // 队伍已种树
    public int teamTreeTarget = -1;    // 目标种树
    public int personalTarget = -1;    // 个人今日浇水目标（仅达标行有）
    public int teamNeedEnergy = -1;    // 种下一棵树所需的队伍总能量
    public int teamProgressEnergy = -1; // 当前已攒的队伍能量（种树进度用）
    public String chickenStatus = "";  // 小鸡状态（已转中文）

    /* 芭芭农场 */
    public String farmSeed = "";       // 作物名
    public String farmStage = "";      // 阶段名
    public int farmLevel = -1;
    public int farmLevelMax = -1;
    public int farmProgress = -1;
    public int farmTotal = -1;
    public int farmFertilizer = -1;
    public int farmEggDone = -1;
    public int farmEggLimit = -1;
    public int farmEggPending = -1;
    public int farmWaterTimes = -1;
    public String farmExchange = "";

    /* 连续打卡天数 */
    public int checkInDays = 0;

    /* 好友清：带保护罩的好友名单（去重） */
    public final java.util.LinkedHashSet<String> shieldFriends = new java.util.LinkedHashSet<>();

    /* ---- 蚂蚁庄园 ---- */
    public int chickFeedHave = -1;     // 饲料存量
    public int chickFeedMax = -1;      // 饲料上限
    public int chickTroughHave = -1;   // 槽内饲料
    public int chickTroughMax = -1;
    public int chickEgg = -1;          // 爱心蛋
    public int chickMood = -1;         // 心情值
    public int chickOfficialScore = -1; // 光荣分
    public int chickAchievement = -1;  // 成就数
    public String chickEatState = "";  // EATING / HOME …
    public String familyHelpName = ""; // 最近帮喂的家庭成员
    public String familyHelpLeft = ""; // 帮喂后剩余饲料
    public String familyTaskName = ""; // 最近的家庭任务

    /* 亲密家庭🏠帮喂成员[木格措|*静]的小鸡#剩余[1620g饲料] */
    private static final Pattern P_FAMILY_HELP = Pattern.compile(
            "亲密家庭🏠帮喂成员\\[(.*?)\\]的小鸡#剩余\\[(.*?)\\]");
    /* 家庭任务🌈[道早安]… */
    private static final Pattern P_FAMILY_TASK = Pattern.compile("家庭任务🌈\\[(.*?)\\]");

    public boolean hasTeam() {
        return teamTreeCount >= 0 || teamTotalWater >= 0 || teamSize > 0;
    }

    public boolean hasFarm() {
        return farmLevel >= 0 || farmFertilizer >= 0;
    }

    public boolean hasPk() {
        return pkRank >= 0 || !pkRankName.isEmpty();
    }

    /** 是否有 1v1 对战数据 */
    public boolean hasPvp() {
        return pvpSelfEnergy >= 0 && pvpRivalEnergy >= 0;
    }

    public boolean hasForest() {
        return dayCollected >= 0 || currentEnergy >= 0;
    }

    /* ---------- 正则 ---------- */

    /* 森林数据宽容解析：某个字段为空（Log.n 输出空格）时整行匹配会失败，拆成多个小正则 */
    private static final Pattern P_F_NAME = Pattern.compile("森林榜单🌳\\[(.*?)\\]");
    private static final Pattern P_F_GET = Pattern.compile("收取(\\d+)g");
    private static final Pattern P_F_ROB = Pattern.compile("被收(\\d+)g");
    private static final Pattern P_F_ENERGY = Pattern.compile("当前能量\\s*(\\d*)g");
    private static final Pattern P_F_CERT = Pattern.compile("证书(\\d+)");

    private static final Pattern P_PK = Pattern.compile(
            "森林比赛🆚\\[.*?\\]\\(PK赛\\)(.*?)LV(\\d+)第(\\d+)名:(\\d+)g;");

    /* 1v1 能量挑战：🆚[我方昵称](ENERGY赛)FIGHTING[攻方名]91胜(8109g)VS[守方名]107胜(4051g) */
    private static final Pattern P_PVP = Pattern.compile(
            "森林比赛🆚\\[(.*?)\\]\\((?!PK赛)(.*?)赛\\)(.*?)\\[(.*?)\\](\\d+)胜\\((\\d+)g\\)VS\\[(.*?)\\](\\d+)胜\\((\\d+)g\\)");

    /* 1v1 无状态（还在匹配/未开始）：只有赛类型与状态 */
    private static final Pattern P_PVP_SIMPLE = Pattern.compile(
            "森林比赛🆚\\[.*?\\]\\((?!PK赛)(.*?)赛\\)([A-Z_]+)");

    private static final Pattern P_PK_SAFE = Pattern.compile("保级线(\\d+)");
    private static final Pattern P_PK_PROMOTE = Pattern.compile("晋级线(\\d+)");

    /* 榜单条目：第N[名字]能量g */
    private static final Pattern P_RANK_ITEM = Pattern.compile("第(\\d{1,3})\\[(.*?)\\](\\d+)g");

    /* 晋升区：名额晋3/保4/降3;预计晋级[星耀];结算11-30 */
    private static final Pattern P_PK_QUOTA = Pattern.compile("名额晋(\\d+)/保(\\d+)/降(\\d+)");
    private static final Pattern P_PK_EXPECT = Pattern.compile("预计(晋级|保级|降级)(\\[[^\\]]*\\])?");
    private static final Pattern P_PK_SETTLE = Pattern.compile("结算(\\d{1,2}-\\d{1,2})");

    private static final Pattern P_TEAM = Pattern.compile(
            "组队浇水👥\\[.*?\\]我的队伍种树(\\d+)颗/前6万名种树(\\d+)颗.*?;");

    /* 小队能量：YanZun 完整行才有 */
    private static final Pattern P_TEAM_ENERGY = Pattern.compile("小队能量(\\d+)g");
    /* 简化行：今日已浇200g目标5000g; */
    private static final Pattern P_TEAM_TODAY = Pattern.compile("今日已浇(\\d+)g目标(\\d+)g;");

    private static final Pattern P_TEAM_SELF = Pattern.compile(
            "\\[([^\\]]*)\\]\\(当前账户\\)累计浇水(\\d+)g昨(\\d+)g今(\\d+)g");

    /* 已达标分支才有目标值：今日已达标(已浇2000g目标5000g...) */
    private static final Pattern P_TEAM_TARGET = Pattern.compile(
            "今日已达标\\(已浇(\\d+)g目标(\\d+)g");

    /* 种树进度：小队能量13628g/种树需37980g */
    private static final Pattern P_TEAM_TREE_ENERGY = Pattern.compile(
            "小队能量(\\d+)g/种树需(\\d+)g");

    private static final Pattern P_TEAM_MEMBER = Pattern.compile(
            "累计浇水\\d+g昨\\d+g今\\d+g");

    private static final Pattern P_FARM = Pattern.compile(
            "芭芭农场🌳\\[.*?\\]\\[(.*?)\\](.*?)\\((\\d+)/(\\d+)级\\)进度(\\d+)/(\\d+);肥料(\\d+);今日可施肥(\\d+)次;金蛋(\\d+)/(\\d+)\\(待砸(\\d+)\\);(.*?);");

    /* 完整行：蚂蚁庄园🐔[昵称]饲料1800/1800槽内139/180;爱心蛋1606;光荣分321成就8;心情100;小鸡[EATING/HOME]已吃…;肥料66.4; */
    private static final Pattern P_CHICKEN = Pattern.compile(
            "\u8681\u8682\u5e84\u56ed\ud83d\udc14\\[.*?\\]\u9972\u6599(\\d+)/(\\d+)\u69fd\u5185(\\d+)/(\\d+);\u7231\u5fc3\u86cb(\\d+);\u5149\u8363\u5206(\\d+)\u6210\u5c31(\\d+);\u5fc3\u60c5(\\d+);\u5c0f\u9e21\\[([^\\]]*)\\]\u5df2\u5403([\\d.]+)\u88ab\u5077([\\d.]+);\u80a5\u6599([\\d.]+);");

    /* 好友清：带保护罩的好友 */
    private static final Pattern P_SHIELD = Pattern.compile(
            "好友清🛡️\\[(.*?)\\]\\((\\d+)\\)有保护罩");

    /* ---------- 加载 ---------- */

    /** 当前解析时按账号标签过滤（空=不过滤） */
    private String filterLabel = "";
    private String filterName = "";

    public static HomeDashboard load() {
        return load("");
    }

    public static HomeDashboard load(String accountLabel) {
        return load(accountLabel, null);
    }

    /** filterName：当前账号昵称；1v1/组队只认这个名字，切号后不会显示旧账号数据。 */
    public static HomeDashboard load(String accountLabel, String filterName) {
        HomeDashboard d = new HomeDashboard();
        d.filterLabel = accountLabel == null ? "" : accountLabel.trim();
        d.filterName = filterName == null ? "" : filterName.trim();
        d.loadFamily();
        try {
            /* 多账号：每个账号目录各有自己的 info 日志。
             * 按文件修改时间从新到旧解析，先命中的字段即锁定 ——
             * 效果是展示「最近运行的那个账号」的数据，而不是把多账号数值混在一起。
             * 具体是哪个账号由 parseForest 读到的 userName 标出。 */
            File dir = FileUtil.CONFIG_DIRECTORY_FILE;
            File[] configDirs = dir == null ? null : dir.listFiles();
            java.util.List<File> infoLogs = new java.util.ArrayList<>();
            File single = FileUtil.getInfoLogFile();
            if (single != null && single.exists() && single.length() > 0) {
                infoLogs.add(single);
            }
            if (configDirs != null) {
                for (File cd : configDirs) {
                    if (cd == null || !cd.isDirectory()) {
                        continue;
                    }
                    File f = new File(cd, Log.getLogFileName("info"));
                    if (f.exists() && f.isFile() && !infoLogs.contains(f)) {
                        infoLogs.add(f);
                    }
                }
            }
            java.util.Collections.sort(infoLogs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (File f : infoLogs) {
                d.parse(f);
                if (d.allFound()) {
                    break;
                }
            }
            d.checkInDays = countStreakDays();
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
        return d;
    }

    private void parse(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        String text = FileUtil.readFromFile(file);
        if (StringUtil.isEmpty(text)) {
            return;
        }
        String[] lines = text.split("\n");
        /* 倒序遍历：最后写入的就是最新状态，取到即锁定 */
        for (int i = lines.length - 1; i >= 0; i--) {
            String line = lines[i];
            if (StringUtil.isEmpty(line)) {
                continue;
            }
            if (!filterLabel.isEmpty() && !line.contains("[" + filterLabel + "]")) {
                continue;
            }
            /* 森林各项独立锁定：只拿到收取数不代表能拿到当前能量，缺哪项就补解析哪项 */
            if (dayCollected < 0 || currentEnergy < 0 || certCount < 0 || robbed < 0) {
                parseForest(line);
            }
            /* PK 榜与 1v1 是两种独立记录，各自锁定 */
            if (!hasPk() || !hasPvp()) {
                if (line.contains("森林比赛🆚")) {
                    if (!hasPvp()) {
                        parsePvp(line);
                    }
                    if (!hasPk()) {
                        parsePkRank(line);
                    }
                }
            }
            if (line.contains("组队浇水👥")
                    && (!hasTeam() || teamTotalWater < 0 || teamTodayWater < 0
                    || teamSize < 0 || teamProgressEnergy < 0 || teamNeedEnergy < 0)) {
                parseTeam(line);
            }
            /* 兜底：能量不足跳过浇水等分支的组队行不含进度对，
             * 单独再扫一遍，只要任何组队行写过进度就锁定。
             * 目标值排除 99999999/9999999 占位值，避免画出永不满格的假进度条 */
            if (teamProgressEnergy < 0 && line.contains("组队浇水👥")) {
                Matcher te = P_TEAM_TREE_ENERGY.matcher(line);
                if (te.find()) {
                    int prog = parseInt(te.group(1));
                    int need = parseInt(te.group(2));
                    if (need > 0 && need < 50000000) {
                        teamProgressEnergy = prog;
                        teamNeedEnergy = need;
                    }
                }
            }
            if (!hasFarm()) {
                parseFarm(line);
            }
            parseChicken(line);
            parseShield(line);
            if (allFound()) {
                break;
            }
        }
        splitPkName();
    }

    private boolean allFound() {
        return hasForest() && hasPk() && hasPvp() && hasTeam() && hasFarm()
                && !chickenStatus.isEmpty()
                && dayCollected >= 0 && currentEnergy >= 0
                && teamProgressEnergy >= 0 && teamNeedEnergy > 0;
    }

    private void parseForest(String line) {
        if (!line.contains("森林榜单🌳")) {
            return;
        }
        if (StringUtil.isEmpty(userName)) {
            Matcher n = P_F_NAME.matcher(line);
            if (n.find()) {
                userName = n.group(1).trim();
            }
        }
        /* 逐个字段取，任一为空（Log.n 输出空格）不影响其它字段 */
        if (dayCollected < 0) {
            Matcher m = P_F_GET.matcher(line);
            if (m.find()) {
                dayCollected = parseInt(m.group(1));
            }
        }
        if (robbed < 0) {
            Matcher m = P_F_ROB.matcher(line);
            if (m.find()) {
                robbed = parseInt(m.group(1));
            }
        }
        if (currentEnergy < 0) {
            Matcher m = P_F_ENERGY.matcher(line);
            if (m.find()) {
                currentEnergy = parseInt(m.group(1));
            }
        }
        if (certCount < 0) {
            Matcher m = P_F_CERT.matcher(line);
            if (m.find()) {
                certCount = parseInt(m.group(1));
            }
        }
    }

    private void parsePkRank(String line) {
        Matcher m = P_PK.matcher(line);
        if (!m.find()) {
            return;
        }
        pkRankName = m.group(1).trim();
        pkLevel = parseInt(m.group(2));
        pkRank = parseInt(m.group(3));
        pkSeasonEnergy = parseInt(m.group(4));

        Matcher sl = P_PK_SAFE.matcher(line);
        if (sl.find()) {
            pkSafeLine = parseInt(sl.group(1));
        }
        Matcher pl = P_PK_PROMOTE.matcher(line);
        if (pl.find()) {
            pkPromoteLine = parseInt(pl.group(1));
        }
        /* 完整榜单（最多30条） */
        pkBoard.clear();
        Matcher r = P_RANK_ITEM.matcher(line);
        while (r.find()) {
            String name = r.group(2).trim();
            String energy = r.group(3);
            pkBoard.add(new String[]{String.valueOf(pkBoard.size() + 1), name, energy});
        }
        /* 晋升区 */
        Matcher q = P_PK_QUOTA.matcher(line);
        if (q.find()) {
            promoteCount = parseInt(q.group(1));
            maintainCount = parseInt(q.group(2));
            dropCount = parseInt(q.group(3));
        }
        Matcher e = P_PK_EXPECT.matcher(line);
        if (e.find()) {
            expectText = e.group(1).trim();
        }
        Matcher s = P_PK_SETTLE.matcher(line);
        if (s.find()) {
            settleDate = s.group(1).trim();
        }
    }

    /** 解析 1v1，返回是否命中 */
    private boolean parsePvp(String line) {
        Matcher m = P_PVP.matcher(line);
        if (m.find()) {
            String myName = m.group(1).trim();
            String status = m.group(3).trim();
            String aName = m.group(4).trim();
            int aWin = parseInt(m.group(5));
            int aEnergy = parseInt(m.group(6));
            String dName = m.group(7).trim();
            int dWin = parseInt(m.group(8));
            int dEnergy = parseInt(m.group(9));

            /* 攻守方向：用日志行里记录的本人昵称去比对，名称匹配不上再看名字里是否带"我"，
             * 都不行才退回"胜场多的一方是自己"（胜场是累计值，只做最后兜底）。 */
            boolean attackerIsMe = isSelfName(aName, myName);
            boolean defenderIsMe = isSelfName(dName, myName);
            if (!attackerIsMe && !defenderIsMe) {
                attackerIsMe = aWin >= dWin;
            }

            if (attackerIsMe) {
                pvpSelfName = aName;
                pvpSelfEnergy = aEnergy;
                pvpSelfWin = aWin;
                pvpRivalName = dName;
                pvpRivalEnergy = dEnergy;
                pvpRivalWin = dWin;
            } else {
                pvpSelfName = dName;
                pvpSelfEnergy = dEnergy;
                pvpSelfWin = dWin;
                pvpRivalName = aName;
                pvpRivalEnergy = aEnergy;
                pvpRivalWin = aWin;
            }
            pvpSelfIsAttacker = attackerIsMe;
            pvpStatus = battleStatusText(status);
            return true;
        }
        Matcher s = P_PVP_SIMPLE.matcher(line);
        if (s.find()) {
            pvpStatus = battleStatusText(s.group(2));
            return true;
        }
        return false;
    }

    /** 判断某个参赛名是否代表本人 */
    private static boolean isSelfName(String name, String myName) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        if (name.contains("我")) {
            return true;
        }
        if (myName == null || myName.isEmpty()) {
            return false;
        }
        /* 去掉 "(我)" "(本人)" 之类后缀再比对 */
        String a = name.replaceAll("[(（].*?[)）]", "").trim();
        String b = myName.replaceAll("[(（].*?[)）]", "").trim();
        return !a.isEmpty() && a.equals(b);
    }

    private void parseTeam(String line) {
        if (!line.contains("组队浇水👥")) {
            return;
        }
        Matcher m = P_TEAM.matcher(line);
        if (m.find()) {
            teamTreeCount = Math.max(teamTreeCount, parseInt(m.group(1)));
            teamTreeTarget = Math.max(teamTreeTarget, parseInt(m.group(2)));
        }
        Matcher en = P_TEAM_ENERGY.matcher(line);
        if (en.find()) {
            teamTotalWater = Math.max(teamTotalWater, parseInt(en.group(1)));
        }
        Matcher td = P_TEAM_TODAY.matcher(line);
        if (td.find()) {
            teamTodayWater = parseInt(td.group(1));
            personalTarget = parseInt(td.group(2));
        }

        Matcher s = P_TEAM_SELF.matcher(line);
        if (s.find()) {
            teamTodayWater = parseInt(s.group(4));
        }
        Matcher t = P_TEAM_TARGET.matcher(line);
        if (t.find()) {
            personalTarget = parseInt(t.group(2));
        }
        /* 种树进度：小队能量 / 种树所需能量（模块写入） */
        Matcher te = P_TEAM_TREE_ENERGY.matcher(line);
        if (te.find()) {
            int prog = parseInt(te.group(1));
            int need = parseInt(te.group(2));
            if (need > 0 && need < 50000000) {
                teamProgressEnergy = prog;
                teamNeedEnergy = need;
            }
        }
        teamSize = countMatches(P_TEAM_MEMBER, line);
    }

    private void parseFarm(String line) {
        Matcher m = P_FARM.matcher(line);
        if (!m.find()) {
            return;
        }
        farmSeed = m.group(1).trim();
        farmStage = m.group(2).trim();
        farmLevel = parseInt(m.group(3));
        farmLevelMax = parseInt(m.group(4));
        farmProgress = parseInt(m.group(5));
        farmTotal = parseInt(m.group(6));
        farmFertilizer = parseInt(m.group(7));
        farmWaterTimes = parseInt(m.group(8));
        farmEggDone = parseInt(m.group(9));
        farmEggLimit = parseInt(m.group(10));
        farmEggPending = parseInt(m.group(11));
        farmExchange = m.group(12).trim();
    }

    /** 好友清：收集全部带保护罩的好友（正向遍历全部行，取并集） */
    private void parseShield(String line) {
        if (!line.contains("好友清🛡️")) {
            return;
        }
        Matcher m = P_SHIELD.matcher(line);
        while (m.find()) {
            shieldFriends.add(m.group(1).trim());
        }
    }

    /**
     * 小鸡状态：来自蚂蚁庄园行，同时作为农场的兜底数据（肥料 / 阶段）
     */
    private void parseChicken(String line) {
        if (!line.contains("蚂蚁庄园🐔")) {
            return;
        }
        Matcher m = P_CHICKEN.matcher(line);
        if (!m.find()) {
            return;
        }
        /* 组：1 饲料存量 / 2 饲料上限 / 3 槽内 / 4 槽内上限 / 5 爱心蛋
         *     6 光荣分 / 7 成就 / 8 心情 / 9 小鸡状态 / 10 已吃 / 11 被偷 / 12 肥料 */
        chickFeedHave = parseInt(m.group(1));
        chickFeedMax = parseInt(m.group(2));
        chickTroughHave = parseInt(m.group(3));
        chickTroughMax = parseInt(m.group(4));
        chickEgg = parseInt(m.group(5));
        chickOfficialScore = parseInt(m.group(6));
        chickAchievement = parseInt(m.group(7));
        chickMood = parseInt(m.group(8));
        chickEatState = m.group(9) == null ? "" : m.group(9).trim();
        if (chickenStatus.isEmpty()) {
            chickenStatus = feedStatusText(m.group(9));
        }
        if (farmFertilizer < 0) {
            try {
                farmFertilizer = (int) Double.parseDouble(m.group(12));
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * 亲密家庭：从农庄日志里取最近一条帮喂记录和家庭任务。
     *
     * 庄园行本身不带家庭信息，这些是任务运行时单独记在 farm 日志里的执行记录，
     * 只取最后若干行匹配，避免整份日志解析太慢。
     */
    private void loadFamily() {
        try {
            java.io.File farmLog = FileUtil.getFarmLogFile();
            if (farmLog == null || !farmLog.exists() || farmLog.length() == 0) {
                return;
            }
            String text = FileUtil.readFromFile(farmLog);
            if (text == null || text.isEmpty()) {
                return;
            }
            if (text.length() > 200000) {
                text = text.substring(text.length() - 200000);
            }
            Matcher help = P_FAMILY_HELP.matcher(text);
            while (help.find()) {
                familyHelpName = help.group(1) == null ? "" : help.group(1).trim();
                familyHelpLeft = help.group(2) == null ? "" : help.group(2).trim();
            }
            Matcher task = P_FAMILY_TASK.matcher(text);
            while (task.find()) {
                familyTaskName = task.group(1) == null ? "" : task.group(1).trim();
            }
        } catch (Throwable t) {
            Log.printStackTrace(t);
        }
    }

    /** 1v1 战斗状态转中文 */
    private static String battleStatusText(String s) {
        if (s == null) {
            return "";
        }
        switch (s.trim()) {
            case "FIGHTING":
            case "IN_PROGRESS":
            case "ONGOING":
            case "PROGRESSING":
                return "进行中";
            case "SETTLE":
            case "SETTLING":
            case "SETTLEMENT":
                return "结算中";
            case "FINISH":
            case "FINISHED":
            case "END":
            case "ENDED":
                return "已结束";
            case "WIN":
                return "胜利";
            case "LOSE":
            case "LOST":
                return "失利";
            case "DRAW":
                return "平局";
            case "MATCHING":
            case "MATCH":
                return "匹配中";
            case "WAIT":
            case "WAITING":
                return "待开始";
            case "NO_BATTLE":
                return "本轮无对战";
            default:
                return s.trim();
        }
    }

    /** 原始枚举转中文 */
    /** 单参数入口：日志里是 "EATING/HOME" 这种复合状态，先拆再走原逻辑 */
    private static String feedStatusText(String composite) {
        if (composite == null) {
            return "";
        }
        String c = composite.trim();
        int slash = c.indexOf('/');
        if (slash > 0) {
            return feedStatusText(c.substring(0, slash), c.substring(slash + 1));
        }
        return feedStatusText(c, "");
    }

    private static String feedStatusText(String feed, String interact) {
        String f = feed == null ? "" : feed.trim();
        String i = interact == null ? "" : interact.trim();
        String fs;
        switch (f) {
            case "HUNGRY":
                fs = "饿了";
                break;
            case "EATING":
                fs = "吃饭中";
                break;
            case "SLEEPY":
                fs = "睡觉中";
                break;
            default:
                fs = f.isEmpty() || "null".equals(f) ? "" : f;
        }
        String is;
        switch (i) {
            case "HOME":
                is = "在家";
                break;
            case "GOTOSTEAL":
                is = "去偷吃";
                break;
            case "STEALING":
                is = "偷吃中";
                break;
            default:
                is = i.isEmpty() || "null".equals(i) ? "" : i;
        }
        if (fs.isEmpty() && is.isEmpty()) {
            return "";
        }
        if (fs.isEmpty()) {
            return is;
        }
        if (is.isEmpty() || "在家".equals(is)) {
            return fs;
        }
        return fs + " · " + is;
    }

    private void splitPkName() {
        if (pkRankName.contains("·")) {
            int idx = pkRankName.indexOf('·');
            pkLevelName = pkRankName.substring(idx + 1).trim();
            pkRankName = pkRankName.substring(0, idx).trim();
        }
    }

    private static int countMatches(Pattern p, String s) {
        Matcher m = p.matcher(s);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /**
     * 连续打卡天数：以信息日志文件名的日期为准，从今天往前数连续有记录的天数。
     * 比"总文件数"更符合"连续坚持"的语义。
     */
    private static int countStreakDays() {
        try {
            File dir = FileUtil.LOG_DIRECTORY_FILE;
            File[] files = dir == null ? null : dir.listFiles();
            if (files == null || files.length == 0) {
                return 0;
            }
            java.util.HashSet<String> days = new java.util.HashSet<>();
            for (File f : files) {
                String name = f.getName();
                if (name.startsWith("info.") && name.endsWith(".log")) {
                    days.add(name.substring(5, name.length() - 4));
                }
            }
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault());
            java.util.Calendar cal = java.util.Calendar.getInstance();
            int streak = 0;
            for (int i = 0; i < 3650; i++) {
                String key = sdf.format(cal.getTime());
                if (!days.contains(key)) {
                    /* 今天还没跑过模块时，允许从昨天开始算，不打断连续性 */
                    if (i == 0) {
                        cal.add(java.util.Calendar.DAY_OF_MONTH, -1);
                        continue;
                    }
                    break;
                }
                streak++;
                cal.add(java.util.Calendar.DAY_OF_MONTH, -1);
            }
            return streak;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /* ---------- 数字格式化 ---------- */

    /**
     * 紧凑数字：10000 以下原样，以上转"万"，亿以上转"亿"。
     * 29048 -> 2.9万    7439093 -> 744万    1294000 -> 129.4万
     */
    public static String compact(int v) {
        if (v < 0) {
            return "--";
        }
        if (v < 10000) {
            return String.valueOf(v);
        }
        if (v < 100000000L) {
            double w = v / 10000d;
            /* 四舍五入到整万后若进位成 10000万，直接提升为"亿"，避免出现"10000万" */
            if (w >= 100) {
                String s = String.format(java.util.Locale.getDefault(), "%.0f", w);
                if ("10000".equals(s)) {
                    return "1亿";
                }
                return trimZero(s) + "万";
            }
            String s = String.format(java.util.Locale.getDefault(), "%.1f", w);
            if ("10.0".equals(s) && v < 100000) {
                return "1万";
            }
            return trimZero(s) + "万";
        }
        return trimZero(String.format(java.util.Locale.getDefault(), "%.1f", v / 100000000d)) + "亿";
    }

    private static String trimZero(String s) {
        if (s.endsWith(".0")) {
            return s.substring(0, s.length() - 2);
        }
        return s;
    }

    public static String fmt(int v) {
        return v < 0 ? "--" : String.valueOf(v);
    }
}
