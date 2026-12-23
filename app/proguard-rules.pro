-dontobfuscate

-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep class hev.htproxy.TProxyService { *; }
-keepclasseswithmembers,includedescriptorclasses class hev.htproxy.TProxyService {
    native <methods>;
}
-keep class dev.amirzr.flutter_v2ray_client.v2ray.core.HevTunCore { *; }

# Started by its name from a shell, outside the app.
-keep class com.carbonvpn.core.vpn.ShareHelper { *; }

-keep class dev.zeptun.Zeptun { *; }
-keepclasseswithmembers,includedescriptorclasses class dev.zeptun.Zeptun {
    native <methods>;
}
-keep class libv2ray.** { *; }
-keep class go.** { *; }

-keep class org.bouncycastle.crypto.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**

-keepclassmembers class com.carbonvpn.app.** {
    *** Companion;
}
-keep @kotlinx.serialization.Serializable class com.carbonvpn.app.** { *; }

-allowaccessmodification

-keep class ca.psiphon.** { *; }
-keep class psi.** { *; }

-keep class zeddns.** { *; }

-keep class libbox.** { *; }

-keep class masterdns.** { *; }

-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**

-keep class org.infradead.libopenconnect.** { *; }
-keep class com.carbonvpn.app.core.OpenConnectController { *; }
-keep class com.carbonvpn.app.core.OpenConnectController$* { *; }

-dontwarn com.google.zxing.**
-keep class com.google.zxing.qrcode.** { *; }
-keep class com.google.zxing.MultiFormatReader { *; }
-keep class com.google.zxing.PlanarYUVLuminanceSource { *; }
-keep class com.google.zxing.RGBLuminanceSource { *; }
-keep class com.google.zxing.common.HybridBinarizer { *; }

# Carbon Global (Foxy): the WebView sign-in bridge, Tink, OkHttp and Kwik.
-keepclassmembers class com.carbonvpn.app.foxy.** {
    @android.webkit.JavascriptInterface <methods>;
}
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.openjsse.**
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-keep class tech.kwik.core.impl.Version { *; }
-keep class tech.kwik.core.impl.VersionHolder { *; }
-keepclassmembers class tech.kwik.core.impl.QuicClientConnectionImpl {
    tech.kwik.core.impl.Version *;
}
-keepclassmembers class tech.kwik.core.impl.QuicConnectionImpl {
    tech.kwik.core.impl.VersionHolder quicVersion;
}

# Found by name: the pairing library looks for it, and its native half calls back.
-keep class org.conscrypt.** { *; }
-keep class io.github.muntashirakon.** { *; }
-dontwarn org.conscrypt.**
-dontwarn com.android.org.conscrypt.**
-dontwarn org.apache.harmony.xnet.provider.jsse.**
