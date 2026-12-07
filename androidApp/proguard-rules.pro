# 日志用异常的类名区分失败种类，例如 ZzuException.toString() 与凭据异常的 simpleName；
# Crashlytics 只还原调用栈，日志正文里被混淆的类名还原不了。只保留名字，不阻止删除或优化。
-keepnames class com.illustar0.zzu.ZzuException
-keepnames class com.illustar0.zzu.ZzuException$*
-keepnames class androidx.credentials.exceptions.**
-keepnames class com.illustar0.teishucan.data.UpdateChecksumMismatchException
-keepnames class com.illustar0.teishucan.platform.InvalidUpdateApkException
-keepnames class androidx.datastore.core.CorruptionException
-keepnames class kotlinx.serialization.SerializationException
-keepnames class * extends kotlinx.serialization.SerializationException

# GlanceAppWidgetManager 以 GlanceAppWidget 子类的 canonicalName 为键在 DataStore 中记录接收器映射；
# 若被 R8 合并为同一类会导致不同小组件串台，若发版时混淆改名则会使升级前的持久化映射失效。
-keepnames class * extends androidx.glance.appwidget.GlanceAppWidget
