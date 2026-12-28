# Keep Firestore model classes and annotated fields for reflection deserialization
-keepattributes Signature, *Annotation*
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}
-keep class com.nabd.app.data.** { *; }

# Keep WebRTC JNI classes
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
