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

# Unity Ads / LevelPlay: the SDK reflects on its own services, so keep it whole.
-keep class com.unity3d.** { *; }
-keep class com.google.android.gms.ads.identifier.** { *; }
-dontwarn com.unity3d.**
-dontwarn com.google.android.gms.**

# Start.io reflects on its own classes and on the WebView javascript bridge.
-keep class com.startapp.** { *; }
-keep class com.truenet.** { *; }
-keepattributes Exceptions,InnerClasses,Signature,Deprecated,*Annotation*,EnclosingMethod
-dontwarn android.webkit.JavascriptInterface
-dontwarn com.startapp.**
-dontwarn org.jetbrains.annotations.**
