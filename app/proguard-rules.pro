-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

-keep class com.bilibili.pure.data.model.** { *; }
# 本地下载、字幕与弹幕以历史 JSON 字段名读写，版本升级后也要可读。
-keep class com.bilibili.pure.domain.model.DownloadInfo { *; }
-keep class com.bilibili.pure.domain.model.DanmakuItem { *; }
-keep class com.bilibili.pure.domain.model.SubtitleBody { *; }
-keep class com.bilibili.pure.domain.model.SubtitleCue { *; }
-keep class com.bilibili.pure.data.update.UpdateChecker$* { *; }

-keep class io.noties.markwon.** { *; }
-keep class dev.jeziellago.compose.markdowntext.** { *; }
