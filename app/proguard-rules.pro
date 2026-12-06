# Keep class and method names so crash reports and Sentry stack traces are readable without
# uploading a mapping file. R8 still removes unused code and resources.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# youtubedl-android reads its own classes and bundled metadata through Jackson reflection
# (for example when it parses the GitHub release JSON during a yt-dlp update).
-keep class com.yausername.** { *; }
-keep class org.apache.commons.compress.archivers.zip.** { *; }
-dontwarn java.beans.**
-dontwarn org.w3c.dom.bootstrap.**
