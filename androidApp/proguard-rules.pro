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
