# Project-specific R8 rules.
# Picasso optionally references OkHttp 3, which this app does not ship.
-dontwarn com.squareup.okhttp.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.joda.convert.**
