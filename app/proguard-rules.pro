# What code shrinking must leave alone.

# Class names stay readable in crash logs.
-dontobfuscate

# The downloader and the libraries it uses create classes by name, which the shrinker can't see.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.compress.archivers.zip.** { *; }

# Optional parts of those libraries that the app doesn't include.
-dontwarn java.beans.**
-dontwarn org.w3c.dom.bootstrap.**
-dontwarn org.apache.commons.compress.**
-dontwarn com.fasterxml.jackson.databind.ext.**
