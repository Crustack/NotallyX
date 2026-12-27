# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}
-keepattributes LineNumberTable,SourceFile
-renamesourcefileattribute SourceFile

-keep class ** implements org.ocpsoft.prettytime.TimeUnit

# SimpleXML (Evernote importer)
-keepattributes Signature
-keepattributes *Annotation*
-keep @org.simpleframework.xml.Root class * {
   <init>(...);
   @org.simpleframework.xml.** <fields>;
}
-keep class * implements org.simpleframework.xml.convert.Converter {
   <init>(...);
}
-keep interface org.simpleframework.xml.core.Label {
   public *;
}
-keep class * implements org.simpleframework.xml.core.Label {
   public *;
}
-keep interface org.simpleframework.xml.core.Parameter {
   public *;
}
-keep class * implements org.simpleframework.xml.core.Parameter {
   public *;
}
-keep interface org.simpleframework.xml.core.Extractor {
   public *;
}
-keep class * implements org.simpleframework.xml.core.Extractor {
   public *;
}

# SMBJ (mbassador @Handler event callbacks; BCSecurityProvider uses lightweight org.bouncycastle.crypto directly)
-keep @interface net.engio.mbassy.listener.Handler { *; }
-keepclassmembers class * extends net.engio.mbassy.dispatch.HandlerInvocation {
   public <init>(net.engio.mbassy.subscription.SubscriptionContext);
}
-keepclassmembers class com.hierynomus.smbj.** {
   @net.engio.mbassy.listener.Handler <methods>;
}
-keep class com.hierynomus.smbj.event.** { *; }
-dontwarn com.hierynomus.**
-dontwarn org.bouncycastle.**
-dontwarn javax.el.**

# sqlite-bundled is excluded from Android runtime (only used on Desktop & tests)
-dontwarn androidx.sqlite.driver.bundled.**

# PdfBox-Android: optional JPEG2000 support is not included
-dontwarn com.gemalto.jp2.**
