# okhttp 会按运行环境挑 TLS 实现，这几个都是可选依赖，桌面端没带。
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# MethodHandle.invoke 的签名随调用处而定，ProGuard 按描述符找不到对应方法；运行时由 JVM 解析。
-dontwarn java.lang.invoke.MethodHandle

# Nucleus 的原生库会通过 JNI 回调这些类，比如通知点击和授权结果，ProGuard 看不到这类调用。
-keep class dev.nucleusframework.** { *; }

# 保留源文件名与行号属性，确保 Sentry 上报的异常堆栈包含准确的源码位置。
-keepattributes SourceFile,LineNumberTable
-dontwarn io.sentry.**
