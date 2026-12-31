# What the shrinker must leave as it is. The libraries bring their own rules.

# An open form is kept as a serialized object while Android has closed the app. After an update it is read by
# the new version, so its classes keep their names.
-keepnames class com.supertaku.gamachan.** implements java.io.Serializable
-keepclassmembers class com.supertaku.gamachan.** implements java.io.Serializable { <fields>; }

# So that a crash report can be read.
-keepattributes SourceFile,LineNumberTable
