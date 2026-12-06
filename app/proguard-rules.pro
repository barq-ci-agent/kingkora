# Strip anything that would tell a reader how this app was built.
-assumenosideeffects class android.util.Log { *; }
-keepattributes !SourceFile,!LineNumberTable,!LocalVariableTable,!LocalVariableTypeTable,!MethodParameters
-renamesourcefileattribute SourceFile
-repackageclasses ''
-allowaccessmodification
-adaptclassstrings
-dontwarn **

# Android instantiates these by name from the manifest / WorkManager's database, so their
# constructors must survive, but the class names themselves can be scrambled.
-keep,allowobfuscation class com.kingkora.app.MainActivity { <init>(...); }
-keep,allowobfuscation class * extends androidx.work.ListenableWorker { <init>(...); }
