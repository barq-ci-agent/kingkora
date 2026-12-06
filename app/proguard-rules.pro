# Strip anything that would tell a reader how this app was built.
-assumenosideeffects class android.util.Log { *; }
-keepattributes !SourceFile,!LineNumberTable,!LocalVariableTable,!LocalVariableTypeTable,!MethodParameters
-renamesourcefileattribute SourceFile
-repackageclasses ''
-allowaccessmodification
-adaptclassstrings
-dontwarn **

# Keep only what Android instantiates by name from the manifest and WorkManager's DB.
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
-keep class com.kingkora.app.MainActivity { <init>(...); }
