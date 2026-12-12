package voltx.next.util.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;

import voltx.next.util.XHelpers;

/**
 * API 102 临时迁移兼容层：桥接旧 {@code XposedBridge} 的 hook 入口到 {@link XHelpers}。
 */
public class XposedBridge {

    public static void hookMethod(Member member, XC_MethodHook callback) {
        XHelpers.hookMember(member, callback);
    }

    /** 等价于旧 XposedBridge.hookAllMethods：挂载本类声明的全部同名方法。 */
    public static Set<XC_MethodHook.Unhook> hookAllMethods(Class<?> clazz, String methodName, XC_MethodHook callback) {
        Set<XC_MethodHook.Unhook> unhooks = new LinkedHashSet<>();
        for (Method method : clazz.getDeclaredMethods()) {
            if (!method.getName().equals(methodName)) {
                continue;
            }
            try {
                method.setAccessible(true);
                unhooks.add(XHelpers.hookMember(method, callback));
            } catch (Throwable ignored) {
            }
        }
        return unhooks;
    }

    /** 等价于旧 XposedBridge.hookAllConstructors：挂载本类声明的全部构造器。 */
    public static Set<XC_MethodHook.Unhook> hookAllConstructors(Class<?> clazz, XC_MethodHook callback) {
        Set<XC_MethodHook.Unhook> unhooks = new LinkedHashSet<>();
        for (Constructor<?> constructor : clazz.getDeclaredConstructors()) {
            try {
                constructor.setAccessible(true);
                unhooks.add(XHelpers.hookMember(constructor, callback));
            } catch (Throwable ignored) {
            }
        }
        return unhooks;
    }
}
