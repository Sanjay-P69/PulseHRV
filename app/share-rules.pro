# For the "share" build only: a test build small enough to send as a file.
# It only drops unused library code; nothing is renamed or rewritten.
-dontobfuscate
-dontoptimize
-keepattributes *
-keep class com.pulsehrv.** { *; }
# The strap kit finds parts of itself by name.
-keep class com.polar.** { *; }
-keep class fi.polar.** { *; }
-keep class protocol.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn **
