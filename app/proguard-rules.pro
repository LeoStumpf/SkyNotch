# predict4java pulls in commons-logging, which looks up implementations reflectively.
-dontwarn org.apache.commons.logging.**
-dontwarn org.apache.log4j.**
-dontwarn org.apache.avalon.**
-dontwarn org.apache.log.**
-dontwarn javax.servlet.**
-keep class org.apache.commons.logging.impl.** { *; }
