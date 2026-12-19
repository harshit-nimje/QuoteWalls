# R8, 1.18.0.
#
# The keeps are deliberately blunt. Firestore and Auth resolve their own classes by name and walk
# annotated members; a rule that is too clever here does not fail the build, it fails on a phone the
# first time somebody signs in. Keeping the SDKs whole costs a few hundred kilobytes and removes the
# whole class of "works in debug, dies in release".
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# Firestore reads generic signatures off model members and stores annotations on them.
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*
-keepclassmembers,allowobfuscation class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.Exclude <fields>;
}

# A wall's Spec is encoded to a string and decoded back; nothing reflects on it, but its name is
# printed in the cache key, and a stack trace with `a.b.c` in it is not worth the bytes.
-keepnames class com.mood.wall.Spec
-keepnames class com.mood.wall.WallWidget

# WorkManager builds its workers from a class name in its own database, so R8 must not rename or remove
# them: the rotation would simply stop running in release, with nothing in the log to say why.
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
-keep class com.mood.wall.Rotate { *; }
