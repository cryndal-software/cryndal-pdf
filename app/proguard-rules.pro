# Cryndal PDF ProGuard / R8 Optimization Rules

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Room entities & generated database classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.**

# Keep BuildConfig fields
-keep class com.example.BuildConfig { *; }
