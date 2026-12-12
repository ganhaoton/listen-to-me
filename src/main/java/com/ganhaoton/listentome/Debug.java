package com.ganhaoton.listentome;

/** 调试日志开关。默认开启，便于排查"进入世界连接丢失"类问题。
 *  关闭方式：JVM 参数 -Dlistentome.debug=false
 */
public final class Debug {
    public static final boolean ENABLED = !"false".equalsIgnoreCase(
            System.getProperty("listentome.debug", "true"));

    private Debug() {
    }

    public static void log(String scope, String message, Object... args) {
        if (!ENABLED) return;
        ListenToMe.LOGGER.info("[DEBUG][{}] " + message, prepend(scope, args));
    }

    public static void warn(String scope, String message, Object... args) {
        if (!ENABLED) return;
        ListenToMe.LOGGER.warn("[DEBUG][{}] " + message, prepend(scope, args));
    }

    public static void error(String scope, String message, Throwable t, Object... args) {
        if (!ENABLED) return;
        ListenToMe.LOGGER.error("[DEBUG][{}] " + message, prepend(scope, args), t);
    }

    private static Object[] prepend(String scope, Object[] args) {
        Object[] result = new Object[args.length + 1];
        result[0] = scope;
        System.arraycopy(args, 0, result, 1, args.length);
        return result;
    }
}
