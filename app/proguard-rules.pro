# /*
#  * Copyright (c) 2026 Cryndal Software
#  *
#  * This Source Code Form is subject to the terms of the Mozilla Public
#  * License, v. 2.0. If a copy of the MPL was not distributed with this
#  * file, You can obtain one at https://mozilla.org/MPL/2.0/.
#  */

# Cryndal PDF ProGuard / R8 Optimization Rules

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Room entities & generated database classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.**

# Keep BuildConfig fields
-keep class com.example.BuildConfig { *; }
