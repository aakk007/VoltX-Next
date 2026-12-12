package voltx.next.module;

/**
 * LSPosed 入口类。
 *
 * <p>本模块与原版 Sesame-M 的类包名相同，但 applicationId 不同；用独立的入口类名
 * 避免框架按“入口类”识别模块时与原版冲突。实际逻辑全部继承自 ApplicationHook。
 */
public class VoltXNextModule extends voltx.next.hook.ApplicationHook {
}
