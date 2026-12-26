# Keep real class names. Widgets already on the home screen, scheduled work and saved widget state all refer
# to classes by name, so a renamed class would break them after an update. Crash reports also stay readable.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# Glance finds the widgets to redraw by their class. Without this, the shrinker folds the bus, weather, lunar
# and tic-tac-toe widgets into one class and a redraw of one kind would land on another.
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { <init>(); }
