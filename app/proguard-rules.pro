# The release build leaves out library code nothing uses (mostly the icon set). It keeps every
# name, so crash reports stay readable, and keeps whole the parts that look classes or fields
# up by name at run time, which the shrinker can't see.
-dontobfuscate

# The app itself.
-keep class com.vibetraining.assistant.** { *; }

# Google Drive client: fills its models by reflection on @Key fields.
-keep class com.google.api.** { *; }
-keepattributes Signature,RuntimeVisibleAnnotations,AnnotationDefault,InnerClasses,EnclosingMethod
-keepclassmembers class * { @com.google.api.client.util.Key <fields>; }

# Garmin FIT SDK.
-keep class com.garmin.fit.** { *; }

# Desktop-only classes the Google and HTTP libraries mention.
-dontwarn javax.naming.**
-dontwarn javax.security.**
-dontwarn org.ietf.jgss.**
-dontwarn org.apache.**
-dontwarn org.joda.time.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.appengine.**
-dontwarn com.google.apphosting.**
