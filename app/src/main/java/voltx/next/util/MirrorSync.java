package voltx.next.util;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 无「所有文件访问」时的双向同步器（只在模块 App 进程运行）。
 * <p>
 * 模块 App 的媒体目录不需要任何权限，配置/日志的真实文件在宿主（支付宝）的媒体目录里。
 * 本类通过与宿主模块的本地 HTTP 通道（/fs/*）把两边对齐：每次 tick 拉清单，
 * 按「本地状态 / 远端状态 / 上次一致状态」三方差量决定拉或推；
 * 双方都变时以宿主为准，避免 App 用旧快照覆盖宿主刚写的统计。
 * <p>
 * 这样更新后即使「所有文件访问」被系统清掉、也没有 root，App 依然能改配置、看日志。
 */
public final class MirrorSync {
    private static final String TAG = "VoltXNextMirror";
    private static final String ACTION_TOKEN = "com.eg.android.AlipayGphone.voltxnext.httpToken";
    private static final String BASE_URL = "http://127.0.0.1:18080";
    private static final String PREFS = "mirror_sync";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_STATE = "state";
    /** 每个日志文件「本地已对齐到远端的哪个字节」 */
    private static final String KEY_LOG_OFFSET = "logOff:";

    /** 单个配置文件同步上限 */
    private static final long MAX_SYNC_BYTES = 2L * 1024L * 1024L;
    /** 日志镜像上限 4MB：与宿主 /fs/tail 单次回传上限一致，超出只保留尾部 */
    private static final long LOG_MAX_BYTES = 4L * 1024L * 1024L;
    private static final long TICK_MS = 5000L;
    private static final int CONNECT_TIMEOUT_MS = 1500;
    private static final int READ_TIMEOUT_MS = 15000;

    private static final MirrorSync INSTANCE = new MirrorSync();

    private final Object lock = new Object();
    private final Object pushLock = new Object();
    private final ThreadLocal<Boolean> applyingRemote = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private final Map<String, long[]> lastLocal = new HashMap<>();
    private final Map<String, long[]> lastRemote = new HashMap<>();
    private final ExecutorService pushExecutor = Executors.newSingleThreadExecutor();

    private Context context;
    private SharedPreferences preferences;
    private volatile String token;
    private volatile boolean available;
    private volatile boolean started;
    private volatile boolean running;

    private MirrorSync() {
    }

    public static MirrorSync get() {
        return INSTANCE;
    }

    /** 最近一次与宿主通道通信是否成功；失败时 App 只读镜像，不往回写 */
    public boolean isAvailable() {
        return available;
    }

    public void start(Context ctx) {
        if (ctx == null) {
            return;
        }
        synchronized (lock) {
            if (started) {
                return;
            }
            context = ctx.getApplicationContext();
            preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            token = preferences.getString(KEY_TOKEN, null);
            loadState();
            started = true;
            running = true;
        }
        // 首次同步放在工作线程：宿主没在跑时 requestToken 要等 1.5 秒，
        // 放在 Application.onCreate 会把 App 冷启动整个卡住
        Thread worker = new Thread(this::loop, "voltx-mirror-sync");
        worker.setDaemon(true);
        worker.start();
    }

    /** 界面在刷新统计前主动要一次同步；宿主没开时立刻返回，读到的就是上次的镜像 */
    public void syncNow() {
        if (!started || !ensureToken()) {
            return;
        }
        try {
            synchronized (lock) {
                reconcile(false);
            }
        } catch (Throwable t) {
            available = false;
            android.util.Log.w(TAG, "sync now failed: " + t);
        }
    }

    /** 宿主 log/ 目录总占用（字节）；拿不到返回 -1，调用方回退本地镜像大小 */
    public long fetchRemoteLogSize() {
        if (!started || !ensureToken()) {
            return -1L;
        }
        try {
            synchronized (lock) {
                long total = 0L;
                for (Map.Entry<String, long[]> entry : fetchManifest().entrySet()) {
                    if (entry.getKey().startsWith("log/")) {
                        total += Math.max(0L, entry.getValue()[0]);
                    }
                }
                return total;
            }
        } catch (Throwable t) {
            return -1L;
        }
    }

    /** 让宿主按保留规则清一次日志，返回清理后的 log/ 目录字节数；失败返回 -1 */
    public long cleanRemoteLogs() {
        if (!started || !ensureToken()) {
            return -1L;
        }
        try {
            String response = httpText("/fs/cleanlogs", null, "POST", "");
            if (response == null) {
                return -1L;
            }
            return new JSONObject(response).optLong("size", -1L);
        } catch (Throwable t) {
            return -1L;
        }
    }

    /** 日志页打开时调用：日志不进周期同步，按需拉取 */
    public void pullLogsNow() {
        pullLogsNow((String[]) null);
    }

    /**
     * 只续传指定文件名的日志（首页仪表盘只要 info./farm.，不必把几十 MB 的 debug 一起搬）。
     *
     * @param namePrefixes 文件名前缀；传空或 null 表示全部日志
     */
    public void pullLogsNow(String... namePrefixes) {
        if (!started || !ensureToken()) {
            return;
        }
        try {
            synchronized (lock) {
                Map<String, long[]> remote = fetchManifest();
                for (Map.Entry<String, long[]> entry : remote.entrySet()) {
                    String path = entry.getKey();
                    if (!path.startsWith("log/")) {
                        continue;
                    }
                    if (namePrefixes != null && namePrefixes.length > 0) {
                        String name = path.substring(4);
                        boolean matched = false;
                        for (String prefix : namePrefixes) {
                            if (name.startsWith(prefix)) {
                                matched = true;
                                break;
                            }
                        }
                        if (!matched) {
                            continue;
                        }
                    }
                    pullLog(path, entry.getValue());
                }
                available = true;
            }
        } catch (Throwable t) {
            android.util.Log.w(TAG, "pull logs failed: " + t);
        }
    }

    /**
     * 日志只增不减，按上次落盘的远端偏移续传，避免每次整份搬运几十 MB。
     * 追加前先把本地截回记录中的偏移：模块 App 自己写进镜像的日志在宿主那份面前没有意义，
     * 留着只会让两边的行错位。
     */
    private void pullLog(String path, long[] state) throws Exception {
        if (state == null) {
            return;
        }
        long remoteSize = state[0];
        File local = new File(FileUtil.MAIN_DIRECTORY_FILE, path);
        String key = KEY_LOG_OFFSET + path;
        long offset = preferences.getLong(key, -1L);
        if (offset < 0) {
            offset = local.isFile() ? local.length() : 0;
        }
        if (offset > remoteSize) {
            // 宿主轮转了日志：本地那份已经接不上，重新取尾部
            offset = remoteSize > LOG_MAX_BYTES ? remoteSize - LOG_MAX_BYTES : 0;
        }
        if (offset == 0 && remoteSize > LOG_MAX_BYTES) {
            offset = remoteSize - LOG_MAX_BYTES;
        }
        if (offset == remoteSize) {
            return;
        }
        byte[] chunk = httpBytes("/fs/tail?p=" + encode(path) + "&off=" + offset);
        if (chunk == null || chunk.length == 0) {
            return;
        }
        if (local.isFile() && local.length() > offset) {
            try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(local, "rw")) {
                raf.setLength(offset);
            }
        }
        File parent = local.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(local, true)) {
            out.write(chunk);
            out.flush();
        }
        preferences.edit().putLong(key, offset + chunk.length).apply();
    }

    /**
     * FileUtil.write2File 写盘后被调用：此刻写的是镜像，必须尽快回传，
     * 否则随后的 voltxnext.restart 会让宿主重新读到旧配置。
     */
    public void onLocalWrite(File file) {
        if (!started || Boolean.TRUE.equals(applyingRemote.get()) || file == null) {
            return;
        }
        String path = relativePath(file);
        if (path == null || path.startsWith("log/") || !available || token == null) {
            // 通道不可用时交给周期同步按状态差兜底，不阻塞调用方
            return;
        }
        try {
            pushExecutor.submit(() -> {
                synchronized (pushLock) {
                    try {
                        pushLocal(path);
                    } catch (Throwable t) {
                        android.util.Log.w(TAG, "push failed: " + path + " " + t);
                    }
                }
            }).get(2000, TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
            // 超时不等于失败：周期同步会再比对一次状态
        }
    }

    private void loop() {
        while (running) {
            try {
                if (token != null || ensureToken()) {
                    synchronized (lock) {
                        reconcile(false);
                    }
                }
            } catch (Throwable t) {
                available = false;
                android.util.Log.w(TAG, "sync tick failed: " + t);
            }
            try {
                Thread.sleep(TICK_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void reconcile(boolean includeLogs) throws Exception {
        Map<String, long[]> remote = fetchManifest();
        Map<String, long[]> local = scanLocal();
        Set<String> paths = new HashSet<>();
        paths.addAll(remote.keySet());
        paths.addAll(local.keySet());
        paths.addAll(lastLocal.keySet());

        for (String path : paths) {
            if (!includeLogs && path.startsWith("log/")) {
                continue;
            }
            long[] remoteState = remote.get(path);
            long[] localState = local.get(path);
            long[] knownLocal = lastLocal.get(path);
            long[] knownRemote = lastRemote.get(path);

            if (remoteState != null && same(remoteState, localState)) {
                record(path, localState, remoteState);
                continue;
            }
            boolean localChanged = !same(localState, knownLocal);
            boolean remoteChanged = !same(remoteState, knownRemote);

            if (localChanged && !remoteChanged) {
                pushLocal(path);
            } else if (remoteChanged && !localChanged) {
                applyRemote(path, remoteState);
            } else if (remoteState != null) {
                // 双方都动过：以宿主为准（宿主还在写统计、任务状态）
                applyRemote(path, remoteState);
            } else {
                deleteLocal(path);
            }
        }
        available = true;
        persistState();
    }

    private void applyRemote(String path, long[] state) throws Exception {
        if (state == null) {
            deleteLocal(path);
            return;
        }
        File local = new File(FileUtil.MAIN_DIRECTORY_FILE, path);
        String text = httpText("/fs/read", "p=" + encode(path), "GET", null);
        if (text == null) {
            return;
        }
        applyingRemote.set(Boolean.TRUE);
        try {
            if (!FileUtil.write2File(text, local)) {
                return;
            }
            if (state[1] > 0) {
                // 对齐远端 mtime，下一次 tick 才不会把刚拉下来的文件当成「本地新改动」
                local.setLastModified(state[1]);
            }
        } finally {
            applyingRemote.set(Boolean.FALSE);
        }
        record(path, new long[]{local.length(), local.lastModified()}, state);
    }

    private void pushLocal(String path) throws Exception {
        File local = new File(FileUtil.MAIN_DIRECTORY_FILE, path);
        if (!local.isFile()) {
            httpText("/fs/delete", "p=" + encode(path), "POST", "");
            lastLocal.remove(path);
            lastRemote.remove(path);
            return;
        }
        if (local.length() > MAX_SYNC_BYTES) {
            return;
        }
        String body = readText(local);
        if (body == null) {
            return;
        }
        String response = httpText("/fs/write", "p=" + encode(path), "POST", body);
        if (response == null) {
            return;
        }
        long remoteSize = local.length();
        long remoteMtime = local.lastModified();
        try {
            JSONObject json = new JSONObject(response);
            if (json.optBoolean("ok")) {
                remoteSize = json.optLong("s", remoteSize);
                remoteMtime = json.optLong("m", remoteMtime);
            }
        } catch (Throwable ignored) {
        }
        record(path, new long[]{local.length(), local.lastModified()},
                new long[]{remoteSize, remoteMtime});
    }

    private void deleteLocal(String path) {
        File local = new File(FileUtil.MAIN_DIRECTORY_FILE, path);
        if (local.isFile()) {
            local.delete();
        }
        lastLocal.remove(path);
        lastRemote.remove(path);
    }

    private Map<String, long[]> fetchManifest() throws Exception {
        String response = httpText("/fs/manifest", null, "GET", null);
        if (response == null) {
            throw new IllegalStateException("manifest unavailable");
        }
        Map<String, long[]> result = new HashMap<>();
        JSONObject root = new JSONObject(response);
        JSONArray files = root.optJSONArray("files");
        if (files == null) {
            return result;
        }
        for (int i = 0; i < files.length(); i++) {
            JSONObject item = files.optJSONObject(i);
            if (item == null) {
                continue;
            }
            String path = item.optString("p", "");
            if (path.isEmpty()) {
                continue;
            }
            result.put(path, new long[]{item.optLong("s", -1), item.optLong("m", 0)});
        }
        return result;
    }

    private Map<String, long[]> scanLocal() {
        Map<String, long[]> result = new HashMap<>();
        collectLocal(FileUtil.MAIN_DIRECTORY_FILE, "", result);
        return result;
    }

    private void collectLocal(File dir, String prefix, Map<String, long[]> out) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            String name = child.getName();
            String path = prefix.isEmpty() ? name : prefix + "/" + name;
            if (child.isDirectory()) {
                collectLocal(child, path, out);
                continue;
            }
            if (!child.isFile() || name.contains(".tmp")) {
                continue;
            }
            out.put(path, new long[]{child.length(), child.lastModified()});
        }
    }

    private String httpText(String path, String query, String method, String body) throws Exception {
        HttpURLConnection connection = null;
        try {
            String url = BASE_URL + path + (query == null ? "" : "?" + query);
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            if ("POST".equals(method)) {
                byte[] payload = (body == null ? "" : body).getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(payload.length);
                connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(payload);
                }
            }
            int code = connection.getResponseCode();
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
                // 宿主换了令牌（重装/清数据）时刷新一次
                token = null;
                if (preferences != null) {
                    preferences.edit().remove(KEY_TOKEN).apply();
                }
                return null;
            }
            if (code != HttpURLConnection.HTTP_OK) {
                return null;
            }
            try (InputStream in = connection.getInputStream()) {
                return readAll(in);
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** 二进制读取（日志续传）：和 httpText 同一套鉴权与超时，但原样返回字节 */
    private byte[] httpBytes(String pathAndQuery) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(BASE_URL + pathAndQuery).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            int code = connection.getResponseCode();
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
                token = null;
                if (preferences != null) {
                    preferences.edit().remove(KEY_TOKEN).apply();
                }
                return null;
            }
            if (code != HttpURLConnection.HTTP_OK) {
                return null;
            }
            try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int read;
                while ((read = in.read(chunk)) > 0) {
                    buffer.write(chunk, 0, read);
                }
                return buffer.toByteArray();
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int read;
        while ((read = in.read(chunk)) > 0) {
            buffer.write(chunk, 0, read);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String readText(File file) {
        try (InputStream in = new FileInputStream(file)) {
            return readAll(in);
        } catch (Throwable t) {
            return null;
        }
    }

    private boolean ensureToken() {
        if (token != null && !token.trim().isEmpty()) {
            return true;
        }
        String cached = preferences == null ? null : preferences.getString(KEY_TOKEN, null);
        if (cached != null && !cached.trim().isEmpty()) {
            token = cached;
            return true;
        }
        String fetched = requestToken();
        if (fetched == null || fetched.trim().isEmpty()) {
            return false;
        }
        token = fetched.trim();
        if (preferences != null) {
            preferences.edit().putString(KEY_TOKEN, token).apply();
        }
        return true;
    }

    /** 向宿主进程要一次 HTTP 令牌：宿主按发送方 uid 白名单校验，只有本模块能拿到 */
    private String requestToken() {
        final CountDownLatch latch = new CountDownLatch(1);
        final String[] holder = new String[1];
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                holder[0] = getResultData();
                latch.countDown();
            }
        };
        try {
            context.sendOrderedBroadcast(new Intent(ACTION_TOKEN), null, receiver,
                    new Handler(Looper.getMainLooper()), 0, null, null);
            latch.await(1500, TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
        }
        return holder[0];
    }

    private static String relativePath(File file) {
        try {
            String root = FileUtil.MAIN_DIRECTORY_FILE.getCanonicalPath();
            String path = file.getCanonicalPath();
            if (!path.startsWith(root + File.separator)) {
                return null;
            }
            return path.substring(root.length() + 1).replace(File.separatorChar, '/');
        } catch (Throwable t) {
            return null;
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Throwable t) {
            return value;
        }
    }

    private static boolean same(long[] left, long[] right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left[0] == right[0] && left[1] == right[1];
    }

    private void record(String path, long[] local, long[] remote) {
        if (local == null) {
            lastLocal.remove(path);
        } else {
            lastLocal.put(path, local);
        }
        if (remote == null) {
            lastRemote.remove(path);
        } else {
            lastRemote.put(path, remote);
        }
    }

    private void loadState() {
        try {
            String raw = preferences.getString(KEY_STATE, null);
            if (raw == null || raw.isEmpty()) {
                return;
            }
            JSONObject root = new JSONObject(raw);
            JSONArray entries = root.optJSONArray("entries");
            if (entries == null) {
                return;
            }
            for (int i = 0; i < entries.length(); i++) {
                JSONObject item = entries.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String path = item.optString("p", "");
                if (path.isEmpty()) {
                    continue;
                }
                lastLocal.put(path, new long[]{item.optLong("ls", -1), item.optLong("lm", 0)});
                lastRemote.put(path, new long[]{item.optLong("rs", -1), item.optLong("rm", 0)});
            }
        } catch (Throwable ignored) {
        }
    }

    private void persistState() {
        if (preferences == null) {
            return;
        }
        try {
            JSONArray entries = new JSONArray();
            Set<String> paths = new HashSet<>(lastLocal.keySet());
            paths.addAll(lastRemote.keySet());
            for (String path : paths) {
                long[] local = lastLocal.get(path);
                long[] remote = lastRemote.get(path);
                if (local == null && remote == null) {
                    continue;
                }
                JSONObject item = new JSONObject();
                item.put("p", path);
                item.put("ls", local == null ? -1 : local[0]);
                item.put("lm", local == null ? 0 : local[1]);
                item.put("rs", remote == null ? -1 : remote[0]);
                item.put("rm", remote == null ? 0 : remote[1]);
                entries.put(item);
            }
            JSONObject root = new JSONObject();
            root.put("entries", entries);
            preferences.edit().putString(KEY_STATE, root.toString()).apply();
        } catch (Throwable ignored) {
        }
    }
}

