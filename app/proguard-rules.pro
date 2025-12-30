# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Keep state machine classes
-keep class com.autoai.sentrymode.core.statemachine.** { *; }
-keep class com.autoai.sentrymode.core.service.** { *; }
