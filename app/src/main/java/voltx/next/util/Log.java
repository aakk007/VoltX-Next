package voltx.next.util;

import com.elvishew.xlog.LogLevel;
import com.elvishew.xlog.Logger;
import com.elvishew.xlog.XLog;
import com.elvishew.xlog.flattener.PatternFlattener;
import com.elvishew.xlog.printer.Printer;
import com.elvishew.xlog.printer.file.FilePrinter;
import com.elvishew.xlog.printer.file.backup.NeverBackupStrategy;
import com.elvishew.xlog.printer.file.backup.FileSizeBackupStrategy2;
import com.elvishew.xlog.printer.file.clean.NeverCleanStrategy;
import com.elvishew.xlog.printer.file.naming.FileNameGenerator;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class Log {

    static {
        XLog.init(LogLevel.ALL);
    }

    public static final ThreadLocal<SimpleDateFormat> DATE_FORMAT_THREAD_LOCAL = new ThreadLocal<SimpleDateFormat>() {

        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        }

    };

    public static final ThreadLocal<SimpleDateFormat> DATE_TIME_FORMAT_THREAD_LOCAL = new ThreadLocal<SimpleDateFormat>() {

        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        }

    };

    public static final ThreadLocal<SimpleDateFormat> OTHER_DATE_TIME_FORMAT_THREAD_LOCAL = new ThreadLocal<SimpleDateFormat>() {

        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy.MM.dd HH:mm:ss", Locale.getDefault());
        }

    };

    /**
     * runtime 日志文件的共用打印机。
     * <p>5 个 tag（RUNTIME / FOREST / GOLDENBEANS / FARM / OTHER）共写同一个 runtime 文件，
     * 共用一组缓冲与后台 worker，避免多个 printer 同时写同一文件带来的行交错与线程浪费。
     */
    private static final Printer RUNTIME_FILE_PRINTER = new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
            .fileNameGenerator(new CustomDateFileNameGenerator("runtime"))
            .backupStrategy(new NeverBackupStrategy())
            .cleanStrategy(new NeverCleanStrategy())
            .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
            .build();

    /** 通用运行日志（不在模块上下文时使用），tag 为 RUNTIME */
    private static final Logger runtimeLogger = XLog.tag("RUNTIME").printers(RUNTIME_FILE_PRINTER).build();

    /** 首页仪表盘用的结构化信息日志 */
    private static final Printer INFO_FILE_PRINTER = new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
            .fileNameGenerator(new CustomDateFileNameGenerator("info"))
            .backupStrategy(new NeverBackupStrategy())
            .cleanStrategy(new NeverCleanStrategy())
            .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {m}"))
            .build();
    private static final Logger infoLogger = XLog.tag("INFO").printers(INFO_FILE_PRINTER).build();

    /** 只写 info 日志，供 HomeDashboard 解析，不进入普通运行日志 */
    /** 仪表盘数值：null 用空格占位，避免把“字段缺失”误显示成 0 */
    public static String n(Integer value) {
        return value == null ? " " : String.valueOf(value);
    }

    public static void info(String s) {
        try {
            infoLogger.i(withUser(s));
        } catch (Throwable ignored) {
        }
    }

    /** 总记录：所有模块的流程+结果日志都复制一份，便于一次性排查。 */
    private static final Printer TOTAL_FILE_PRINTER = new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
            .fileNameGenerator(new CustomDateFileNameGenerator("total"))
            .backupStrategy(new NeverBackupStrategy())
            .cleanStrategy(new NeverCleanStrategy())
            .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
            .build();
    private static final Logger totalLogger = XLog.tag("TOTAL").printers(TOTAL_FILE_PRINTER).build();

    /** 模块分类文件：module-<GROUP>.<date>.log */
    private static final Map<String, Logger> MODULE_LOGGERS = new ConcurrentHashMap<>();

    private static Logger moduleLoggerOf(String moduleCode) {
        if (StringUtil.isEmpty(moduleCode)) {
            return null;
        }
        Logger logger = MODULE_LOGGERS.get(moduleCode);
        if (logger == null) {
            Printer printer = new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("module-" + moduleCode))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {m}"))
                    .build();
            logger = XLog.tag(moduleCode).printers(printer).build();
            MODULE_LOGGERS.put(moduleCode, logger);
        }
        return logger;
    }

    /** 同时写「总记录」和当前模块文件（模块线程才有 group tag）。 */
    private static void writeExtraFiles(String s) {
        try {
            String msg = withUser(s);
            if (voltx.next.data.AppConfig.INSTANCE.isModuleLogEnabled("TOTAL")) {
                totalLogger.i(msg);
            }
            Logger moduleLogger = moduleLoggerOf(MODULE_TAG.get());
            if (moduleLogger != null
                    && voltx.next.data.AppConfig.INSTANCE.isModuleLogEnabled(MODULE_TAG.get())) {
                moduleLogger.i(msg);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 当前线程所属模块（{@code ModelGroup.getCode()}，如 FOREST/FARM/…）。
     * <p>只决定流程日志在运行日志里的 tag：查看器的 tag 过滤条据此按模块切分流程。
     * 模块结果不经过这里，它们只写各自的分类文件。
     */
    private static final ThreadLocal<String> MODULE_TAG = new ThreadLocal<>();

    /** 按 tag 缓存的运行日志 logger：同一个文件、同一组缓冲，只是 tag 不同 */
    private static final Map<String, Logger> RUNTIME_TAG_LOGGERS = new ConcurrentHashMap<>();

    private static Logger runtimeLoggerOf(String tag) {
        if (StringUtil.isEmpty(tag)) {
            return runtimeLogger;
        }
        Logger logger = RUNTIME_TAG_LOGGERS.get(tag);
        if (logger == null) {
            logger = XLog.tag(tag).printers(RUNTIME_FILE_PRINTER).build();
            RUNTIME_TAG_LOGGERS.put(tag, logger);
        }
        return logger;
    }

    /**
     * 进入模块上下文：本线程后续的流程日志带上该模块 tag。
     *
     * @return 上一个 tag（可能为 null），收尾时原样传回 {@link #endModule} 以支持嵌套
     */
    public static String beginModule(String moduleTag) {
        String prev = MODULE_TAG.get();
        if (StringUtil.isEmpty(moduleTag)) {
            MODULE_TAG.remove();
        } else {
            MODULE_TAG.set(moduleTag);
        }
        return prev;
    }

    /** 恢复模块上下文；{@code prev} 为 null 表示退出最外层（回落到 RUNTIME tag） */
    public static void endModule(String prev) {
        if (StringUtil.isEmpty(prev)) {
            MODULE_TAG.remove();
        } else {
            MODULE_TAG.set(prev);
        }
    }

    /** 写运行日志：受「查看运行日志」开关控制，tag 取当前模块（无则 RUNTIME） */
    private static void runtimeWrite(String s) {
        if (!voltx.next.data.AppConfig.INSTANCE.getEnableViewRuntimeLog()) {
            return;
        }
        runtimeLoggerOf(MODULE_TAG.get()).i(withUser(s));
        writeExtraFiles(s);
    }

    /** 抓包日志：单文件 16MB 自动轮转，最多留 1 份 .bak，避免一天几十 MB 的 RPC 原文 */
    private static final Logger debugLogger = XLog.tag("DEBUG").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("debug"))
                    .backupStrategy(new FileSizeBackupStrategy2(16L * 1024 * 1024, 1))
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    private static final Logger forestLogger = XLog.tag("FOREST").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("forest"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    private static final Logger goldenBeansLogger = XLog.tag("GOLDENBEANS").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("goldenbeans"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    private static final Logger farmLogger = XLog.tag("FARM").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("farm"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    private static final Logger otherLogger = XLog.tag("OTHER").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("other"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    private static final Logger errorLogger = XLog.tag("ERROR").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("error"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    /**
     * 当前账号简称（账号1、账号2…），由 {@code UserIdMap} 在 uid 变化时写入；未知时为 null。
     * <p>刻意缓存成普通字段，而不是每条日志回头去问 UserIdMap：本模块的 UI 进程里没有
     * libxposed API，而 UserIdMap 引用了 ApplicationHook（继承 XposedModule），在 UI 进程里
     * 触达它可能抛 NoClassDefFoundError 把界面搞崩。日志是全项目最高频的调用，
     * 不能背这个依赖。
     */
    private static volatile String accountLabel = null;

    public static void setAccountLabel(String label) {
        accountLabel = StringUtil.isEmpty(label) ? null : label;
    }

    /**
     * 统一日志写入口：在消息前加上账号简称（账号1、账号2…），便于多账号下区分日志来源。
     * <p>序号由 {@code UserIdMap} 首次出现时分配并持久化，与配置页显示的账号序号一致；
     * 日志里**不写 uid、也不写昵称**，避免日志被分享/导出时把账号信息带出去。
     * <p>查看器按「时间 tag: 正文」解析，前缀会落在正文里，不影响解析。
     */
    private static String withUser(String msg) {
        String label = accountLabel;
        return label == null ? msg : "[" + label + "]" + msg;
    }

    /**
     * 模块结果日志：只写各自的分类文件。
     * <p>运行日志不再双写一份——它只承载流程（模块线程的流程日志由 {@link #beginModule} 决定 tag），
     * 模块结果统一到分类页查看。
     */
    private static void writeModuleLog(String s, boolean toFile, Logger fileTarget) {
        if (!toFile) {
            return;
        }
        fileTarget.i(withUser(s));
        writeExtraFiles(s);
    }

    /** 分类结果按当前模块 tag 分流：森林只留 FOREST，物种/海洋等写各自 module-* 文件。 */
    private static void writeTaggedLog(String s, String categoryTag, boolean categoryEnabled, Logger categoryLogger) {
        try {
            String msg = withUser(s);
            String tag = MODULE_TAG.get();
            boolean routed = false;
            if (!StringUtil.isEmpty(tag) && !tag.equals(categoryTag)) {
                boolean enabled;
                try {
                    enabled = voltx.next.data.AppConfig.INSTANCE.isModuleLogEnabled(tag);
                } catch (Throwable t) {
                    enabled = true;
                }
                if (enabled) {
                    Logger moduleLogger = moduleLoggerOf(tag);
                    if (moduleLogger != null) {
                        moduleLogger.i(msg);
                        routed = true;
                    }
                } else {
                    routed = true; // 该模块开关关闭：不落分类文件
                }
            }
            if (!routed && categoryEnabled) {
                categoryLogger.i(msg);
            }
            if (voltx.next.data.AppConfig.INSTANCE.isModuleLogEnabled("TOTAL")) {
                totalLogger.i(msg);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 本线程在「代际作废」期间被静音的错误日志条数 */
    private static final ThreadLocal<Integer> staleLogDropped = ThreadLocal.withInitial(() -> 0);

    /** 取出并清零本线程被静音的错误日志条数 */
    public static int takeDroppedStaleLogCount() {
        int dropped = staleLogDropped.get();
        staleLogDropped.set(0);
        return dropped;
    }

    /** 还原上层残留计数：嵌套执行时与 {@link RunGeneration#restore} 一样分层，数字不串 */
    public static void restoreDroppedStaleLogCount(int prev) {
        if (prev == 0) {
            staleLogDropped.remove();
        } else {
            staleLogDropped.set(prev);
        }
    }

    /**
     * 错误日志双写（异常日志 + 运行日志）：消息统一带 uid 前缀。
     */
    private static void writeError(String s) {
        // 本代已作废：此后本线程的错误日志都是收尾噪音（成片 catch(Throwable) 各打一行），整段静音；
        // 丢弃条数累计，任务收尾时报告，避免把这段时间的真故障无声吞掉
        if (RunGeneration.isStale()) {
            staleLogDropped.set(staleLogDropped.get() + 1);
            return;
        }
        boolean toError = voltx.next.data.AppConfig.INSTANCE.getEnableViewErrorLog();
        boolean toRuntime = voltx.next.data.AppConfig.INSTANCE.getEnableViewRuntimeLog();
        if (!toError && !toRuntime) {
            return;
        }
        String msg = withUser(s);
        if (toError) {
            errorLogger.i(msg);
        }
        if (toRuntime) {
            runtimeLoggerOf(MODULE_TAG.get()).i(msg);
        }
        writeExtraFiles(s);
    }

    public static void i(String s) {
        runtimeWrite(s);
    }

    public static void i(String tag, String s) {
        i(tag + ", " + s);
    }

    /**
     * 当前任务线程的模块日志计数：用于判断某模块本轮是否产生了实际动作。
     * 计数与各日志开关无关，开关关闭时同样计数。
     */
    private static final ThreadLocal<int[]> MODULE_LOG_COUNTER = new ThreadLocal<>();

    /**
     * 开始统计当前线程的模块日志条数（由 ModelTask 在模块 run() 前调用）
     */
    public static void startModuleLogCount() {
        MODULE_LOG_COUNTER.set(new int[]{0});
    }

    /**
     * 结束统计并返回当前线程的模块日志条数
     */
    public static int stopModuleLogCount() {
        int[] counter = MODULE_LOG_COUNTER.get();
        MODULE_LOG_COUNTER.remove();
        return counter == null ? 0 : counter[0];
    }

    private static void countModuleLog() {
        int[] counter = MODULE_LOG_COUNTER.get();
        if (counter != null) {
            counter[0]++;
        }
    }

    public static void record(String str) {
        countModuleLog();
        // 记录日志(record)已停用,只按「查看运行日志」开关写入运行日志
        runtimeWrite(str);
    }

    /**
     * 详细日志：只写运行日志（runtime），不进模块分类文件、也不进总记录。
     *
     * <p>用于抓包原文、请求参数、响应体这类排障信息。模块分类页（好友记录、森林记录…）
     * 面向日常使用，只该出现「谁、做了什么、结果如何」这种一句话摘要；
     * 详细内容放到运行日志里，需要时再看，避免把分类页刷成几百行长文本。
     */
    public static void detail(String s) {
        try {
            if (!voltx.next.data.AppConfig.INSTANCE.getEnableViewRuntimeLog()) {
                return;
            }
            runtimeLogger.i(withUser(s));
        } catch (Throwable ignored) {
        }
    }

    /**
     * system 记录(配置加载/保存/重置等)：统一并入运行日志，不再单独写 system.&lt;date&gt;.log。
     * <p>这些调用点旁边本就有一条内容相同的 Log.i，单独建文件只是重复副本，
     * 而且查看器里也没有对应的日志类目。仍受「查看运行日志」开关控制。
     */
    public static void system(String tag, String s) {
        runtimeWrite(tag + ", " + s);
    }

    public static void forest(String s) {
        countModuleLog();
        writeTaggedLog(s, "FOREST", voltx.next.data.AppConfig.INSTANCE.getEnableForestLog(), forestLogger);
    }

    public static void goldenBeans(String s) {
        countModuleLog();
        writeModuleLog(s, voltx.next.data.AppConfig.INSTANCE.getEnableGoldenBeansLog(), goldenBeansLogger);
    }

    public static void farm(String s) {
        countModuleLog();
        writeTaggedLog(s, "FARM", voltx.next.data.AppConfig.INSTANCE.getEnableFarmLog(), farmLogger);
    }

    public static void other(String s) {
        countModuleLog();
        writeTaggedLog(s, "OTHER", voltx.next.data.AppConfig.INSTANCE.getEnableOtherLog(), otherLogger);
    }

    /**
     * 模块收尾汇总：按当前线程所属模块（{@link #MODULE_TAG}）路由到对应的分类文件。
     * <p>用于 {@code ModelTask} 在模块 run() 结束后打「本轮完成 / 本轮无操作」，是各模块结果汇总的
     * 唯一入口——新增模块只要在 {@code ModelGroup} 里给了 code，这里自动选对分类文件。
     * <p>路由：森林/物种（FOREST/SPECIES）→ forest；庄园/新村/农场（FARM/STALL/ORCHARD）→ farm；
     * 金豆（GOLDENBEANS）→ goldenBeans；其余（海洋/运动/会员/经营/保护/AI/其他）→ other。
     */
    /** 本线程本轮是否还有未处理完的任务（模块可显式声明，见 {@link #markUnresolved}） */
    private static final ThreadLocal<Boolean> MODULE_UNRESOLVED = ThreadLocal.withInitial(() -> false);

    /** 重置本轮未完成标记（由 {@code ModelTask} 在模块 run() 前调用） */
    public static void resetUnresolved() {
        MODULE_UNRESOLVED.set(false);
    }

    /** 模块声明本轮仍有待完成/待领取的任务，收尾汇总会据此打「⏳仍有待处理」 */
    public static void markUnresolved() {
        MODULE_UNRESOLVED.set(true);
    }

    /** 本线程本轮是否有未完成的任务 */
    public static boolean isUnresolved() {
        Boolean v = MODULE_UNRESOLVED.get();
        return v != null && v;
    }

    public static void moduleSummary(String s) {
        String tag = MODULE_TAG.get();
        if ("FOREST".equals(tag) || "SPECIES".equals(tag)) {
            forest(s);
        } else if ("FARM".equals(tag) || "STALL".equals(tag) || "ORCHARD".equals(tag)) {
            farm(s);
        } else if ("GOLDENBEANS".equals(tag)) {
            goldenBeans(s);
        } else {
            other(s);
        }
    }

    public static void debug(String s) {
        if (!voltx.next.data.AppConfig.INSTANCE.getEnableDebugLog()) {
            return;
        }
        debugLogger.d(withUser(s));
    }

    /** 强制写抓包日志（不受「抓包记录」开关限制，用于游戏抓包全量留痕）。 */
    public static void capture(String s) {
        try {
            debugLogger.d(withUser(s));
        } catch (Throwable ignored) {
        }
    }

    public static void error(String s) {
        writeError(s);
    }

    /** 带 tag 的错误日志，兼容 GR 移植代码的 Log.error(TAG, msg) 写法。 */
    public static void error(String tag, String s) {
        writeError(tag + ", " + s);
    }

    public static void printStackTrace(Throwable t) {
        // 代际作废不是故障：不写堆栈，避免切号/重载时在每个剩余动作上刷屏
        if (t instanceof TaskCancelledException) {
            return;
        }
        writeError(android.util.Log.getStackTraceString(t));
    }

    public static void printStackTrace(String tag, Throwable t) {
        if (t instanceof TaskCancelledException) {
            return;
        }
        writeError(tag + ", " + android.util.Log.getStackTraceString(t));
    }

    /**
     * 记录异常：一次调用同时写异常日志与运行日志，替代成对出现的
     * {@code Log.i(TAG, "xxx err:"); Log.printStackTrace(TAG, t);}。
     * <p>原先那种写法会占两行、只写其中一行时不易察觉，且运行日志里同一个异常会出现两行。
     *
     * @param tag 标签（通常传 TAG）
     * @param msg 说明，如 "answerQuestion err:"
     * @param t   异常
     */
    public static void err(String tag, String msg, Throwable t) {
        if (t instanceof TaskCancelledException) {
            return;
        }
        writeError(tag + ", " + msg + "\n" + android.util.Log.getStackTraceString(t));
    }

    public static String getLogFileName(String logName) {
        SimpleDateFormat sdf = DATE_FORMAT_THREAD_LOCAL.get();
        if (sdf == null) {
            sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        }
        return logName + "." + sdf.format(new Date()) + ".log";
    }

    public static String getFormatDateTime() {
        SimpleDateFormat simpleDateFormat = DATE_TIME_FORMAT_THREAD_LOCAL.get();
        if (simpleDateFormat == null) {
            simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        }
        return simpleDateFormat.format(new Date());
    }

    public static String getFormatDate() {
        return getFormatDateTime().split(" ")[0];
    }

    public static String getFormatTime() {
        return getFormatDateTime().split(" ")[1];
    }

    /* //日期转换为时间戳 */
    public static long timeToStamp(String timers) {
        Date d = new Date();
        long timeStamp;
        try {
            SimpleDateFormat simpleDateFormat = OTHER_DATE_TIME_FORMAT_THREAD_LOCAL.get();
            if (simpleDateFormat == null) {
                simpleDateFormat = new SimpleDateFormat("yyyy.MM.dd HH:mm:ss", Locale.getDefault());
            }
            Date newD = simpleDateFormat.parse(timers);
            if (newD != null) {
                d = newD;
            }
        } catch (ParseException e) {
            // 解析不了就退回「当前时间」：调用方仍拿到可用值，但要留痕
            debug("时间解析失败，退回当前时间: " + timers);
        }
        timeStamp = d.getTime();
        return timeStamp;
    }

    public static class CustomDateFileNameGenerator implements FileNameGenerator {

        ThreadLocal<SimpleDateFormat> mLocalDateFormat = new ThreadLocal<SimpleDateFormat>() {

            @Override
            protected SimpleDateFormat initialValue() {
                return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            }

        };

        private final String name;

        public CustomDateFileNameGenerator(String name) {
            this.name = name;
        }

        @Override
        public boolean isFileNameChangeable() {
            return true;
        }

        /**
         * Generate a file name which represent a specific date.
         */
        @Override
        public String generateFileName(int logLevel, long timestamp) {
            SimpleDateFormat sdf = mLocalDateFormat.get();
            if (sdf == null) {
                sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            }
            return name + "." + sdf.format(new Date(timestamp)) + ".log";
        }
    }

}
