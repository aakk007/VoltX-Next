package voltx.next.util.compat;

import voltx.next.util.XHelpers;

/**
 * API 102 兼容层：把旧 XposedHelpers 的常用反射入口桥接到 {@link XHelpers}。
 * 只供从上游移植的 hook 使用，新增代码优先直接调用 XHelpers。
 */
public final class XposedHelpers {

    private XposedHelpers() {
    }

    public static Class<?> findClass(String name, ClassLoader cl) {
        return XHelpers.findClass(name, cl);
    }

    public static Object getObjectField(Object obj, String fieldName) {
        return XHelpers.getObjectField(obj, fieldName);
    }

    public static Object getStaticObjectField(Class<?> clazz, String fieldName) {
        return XHelpers.getStaticObjectField(clazz, fieldName);
    }
    public static Object callMethod(Object obj, String name, Object... args) {
        return XHelpers.callMethod(obj, name, args);
    }

    public static Object callStaticMethod(Class<?> clazz, String name, Object... args) {
        return XHelpers.callStaticMethod(clazz, name, args);
    }

    public static Object newInstance(Class<?> clazz, Object... args) {
        return XHelpers.newInstance(clazz, args);
    }
}

