# WireGuard tunnel library uses JNI + Go; keep its public API if minification is ever enabled.
-keep class com.wireguard.** { *; }
-keep class com.google.mlkit.** { *; }
