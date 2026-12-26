# Only for -PshrunkTests, never in a published build: keeps what the on-device tests themselves call.
# Libraries like Glance, WorkManager and DataStore are shrunk as in the real release.
-keep class com.thangkieu.purrlook.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class androidx.glance.appwidget.GlanceAppWidgetKt { *; }
-keep class androidx.tracing.** { *; }
-keep class androidx.concurrent.futures.** { *; }
-keep class com.google.common.util.concurrent.ListenableFuture { *; }
