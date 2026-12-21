# Three News 2.0 R8 rules
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.tbse.threenews.data.CachedFeed$$serializer { *; }
-keep,includedescriptorclasses class com.tbse.threenews.domain.NewsStory$$serializer { *; }
