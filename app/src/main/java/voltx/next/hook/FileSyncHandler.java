package voltx.next.hook;

import fi.iki.elonen.NanoHTTPD;
import voltx.next.util.FileUtil;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 模块 App 与宿主进程之间的文件通道。
 * <p>
 * 模块 App 没有「所有文件访问」时无法直接读宿主媒体目录，改由本通道经本机回环
 * HTTP 同步配置与日志：App 侧维护自己的镜像目录，宿主侧（本类）负责真实文件读写。
 * 因此 App 在无权限、无 root 的情况下也能完整工作。
 * <p>
 * 安全边界：所有路径都解析到 {@link FileUtil#MAIN_DIRECTORY_FILE} 之内，越界一律拒绝；
 * 鉴权沿用 {@link BaseHandler} 的 Authorization: Bearer 令牌。
 */
public class FileSyncHandler extends BaseHandler {
    /** 单文件读取上限：debug 日志可达几十 MB，整包回传只会拖死 UI */
    private static final long MAX_READ_BYTES = 4L * 1024 * 1024;

    public FileSyncHandler(String secretToken) {
        super(secretToken);
    }

    @Override
    protected NanoHTTPD.Response onGet(NanoHTTPD.IHTTPSession session) {
        String uri = session.getUri();
        if ("/fs/manifest".equals(uri)) {
            return json(NanoHTTPD.Response.Status.OK, buildManifest());
        }
        if ("/fs/read".equals(uri)) {
            File file = resolve(session.getParms().get("p"));
            if (file == null || !file.isFile()) {
                return json(NanoHTTPD.Response.Status.NOT_FOUND, "{\"ok\":false,\"error\":\"not_found\"}");
            }
            if (file.length() > MAX_READ_BYTES) {
                return json(NanoHTTPD.Response.Status.OK,
                        "{\"ok\":false,\"error\":\"too_large\",\"size\":" + file.length() + "}");
            }
            String text = FileUtil.readFromFile(file);
            if (text == null) {
                return json(NanoHTTPD.Response.Status.NOT_FOUND, "{\"ok\":false,\"error\":\"read_failed\"}");
            }
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                    "text/plain; charset=utf-8", text);
        }
        if ("/fs/tail".equals(uri)) {
            // 增量拉日志：只回传 off 之后的字节，几十 MB 的 debug 日志也能持续跟进
            File file = resolve(session.getParms().get("p"));
            if (file == null || !file.isFile()) {
                return json(NanoHTTPD.Response.Status.NOT_FOUND, "{\"ok\":false,\"error\":\"not_found\"}");
            }
            long offset = 0;
            try {
                offset = Long.parseLong(session.getParms().get("off"));
            } catch (Throwable ignored) {
                offset = 0;
            }
            long size = file.length();
            if (offset < 0 || offset > size) {
                offset = 0;
            }
            long length = Math.min(size - offset, MAX_READ_BYTES);
            if (length <= 0) {
                return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                        "application/octet-stream", new ByteArrayInputStream(new byte[0]), 0);
            }
            byte[] buffer = new byte[(int) length];
            try (RandomAccessFile reader = new RandomAccessFile(file, "r")) {
                reader.seek(offset);
                reader.readFully(buffer);
            } catch (Throwable t) {
                return json(NanoHTTPD.Response.Status.INTERNAL_ERROR, "{\"ok\":false,\"error\":\"read_failed\"}");
            }
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                    "application/octet-stream", new ByteArrayInputStream(buffer), buffer.length);
        }
        return methodNotAllowed();
    }

    @Override
    protected NanoHTTPD.Response onPost(NanoHTTPD.IHTTPSession session, String body) {
        String uri = session.getUri();
        if ("/fs/cleanlogs".equals(uri)) {
            FileUtil.cleanOldLogs();
            return json(NanoHTTPD.Response.Status.OK,
                    "{\"ok\":true,\"size\":" + FileUtil.getLogDirectorySize() + "}");
        }
        File file = resolve(session.getParms().get("p"));
        if (file == null) {
            return json(NanoHTTPD.Response.Status.BAD_REQUEST, "{\"ok\":false,\"error\":\"bad_path\"}");
        }
        if ("/fs/write".equals(uri)) {
            boolean written = FileUtil.write2File(body == null ? "" : body, file);
            if (!written) {
                return json(NanoHTTPD.Response.Status.INTERNAL_ERROR, "{\"ok\":false,\"error\":\"write_failed\"}");
            }
            return json(NanoHTTPD.Response.Status.OK,
                    "{\"ok\":true,\"m\":" + file.lastModified() + ",\"s\":" + file.length() + "}");
        }
        if ("/fs/delete".equals(uri)) {
            boolean deleted = !file.exists() || file.delete();
            return json(NanoHTTPD.Response.Status.OK, "{\"ok\":" + deleted + "}");
        }
        return methodNotAllowed();
    }

    private Map<String, Object> buildManifest() {
        List<Map<String, Object>> files = new ArrayList<>();
        collect(FileUtil.MAIN_DIRECTORY_FILE, "", files);
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("root", FileUtil.MAIN_DIRECTORY_FILE.getAbsolutePath());
        root.put("files", files);
        return root;
    }

    private void collect(File dir, String prefix, List<Map<String, Object>> out) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            String rel = prefix.isEmpty() ? child.getName() : prefix + "/" + child.getName();
            if (child.isDirectory()) {
                collect(child, rel, out);
                continue;
            }
            if (!child.isFile()) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("p", rel);
            item.put("s", child.length());
            item.put("m", child.lastModified());
            out.add(item);
        }
    }

    /** 只允许文件通道访问配置目录内部，挡住 ../ 与绝对路径 */
    private File resolve(String relativePath) {
        if (relativePath == null) {
            return null;
        }
        String trimmed = relativePath.trim();
        if (trimmed.isEmpty() || trimmed.startsWith("/") || trimmed.contains("..")) {
            return null;
        }
        try {
            File root = FileUtil.MAIN_DIRECTORY_FILE;
            File target = new File(root, trimmed);
            String rootPath = root.getCanonicalPath();
            String targetPath = target.getCanonicalPath();
            if (!targetPath.startsWith(rootPath + File.separator)) {
                return null;
            }
            return target;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
