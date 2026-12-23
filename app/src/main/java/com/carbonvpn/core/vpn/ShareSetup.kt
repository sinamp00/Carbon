package com.carbonvpn.core.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import com.carbonvpn.app.R
import com.carbonvpn.app.ui.carbon.CarbonShare
import com.carbonvpn.app.ui.carbon.CarbonShareText
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.File
import java.math.BigInteger
import java.net.NetworkInterface
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.bouncycastle.asn1.ASN1EncodableVector
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.DERNull
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator

/**
 * Starts [ShareHelper] on a phone without root, through Android's own wireless debugging.
 *
 * The person pairs once: Android shows a six-digit code, which is typed into Carbon's notification,
 * since leaving that screen ends the code. From then on Carbon signs in by itself with its own key,
 * and only to start the helper. Everything stays on the phone.
 */
@RequiresApi(31)
class ShareSetup(private val context: Context, private val router: ShareRouter, private val changed: () -> Unit) {
    private val prefs = context.getSharedPreferences("carbon_share", Context.MODE_PRIVATE)
    private val adb by lazy { Adb(context) }
    private var search: NsdManager.DiscoveryListener? = null
    @Volatile private var pairingPort = 0
    @Volatile var step: CarbonShare.Setup = CarbonShare.Setup.Idle
        private set

    init { current = this }

    private fun move(to: CarbonShare.Setup) { step = to; changed() }

    /** Opens Android's wireless debugging page and waits for its pairing code to be on screen. */
    fun begin() {
        if (!onWifi()) return move(CarbonShare.Setup.NeedsWifi)
        val notes = context.getSystemService(NotificationManager::class.java)
        notes.createNotificationChannel(NotificationChannel(CHANNEL, text().title, NotificationManager.IMPORTANCE_HIGH))
        if (!notes.areNotificationsEnabled()) return move(CarbonShare.Setup.NeedsNotifications)
        move(CarbonShare.Setup.WaitingForCode)
        note(text().setupNoteWaiting, asks = false)
        look()
        val developer = Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        // Developer options are opened by tapping the build number seven times, on the About page.
        val page = if (developer) Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
        else Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
        runCatching { context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    fun cancel() {
        stopLooking()
        context.getSystemService(NotificationManager::class.java).cancel(NOTE)
        move(CarbonShare.Setup.Idle)
    }

    /** The code the person typed, in the notification. */
    fun pair(typed: String) {
        val code = typed.map { if (it.isDigit()) Character.getNumericValue(it).digitToChar() else ' ' }.filter { it != ' ' }.joinToString("")
        val port = pairingPort
        if (code.length != 6 || port == 0) { note(text().setupNoteCode, asks = true); return }
        move(CarbonShare.Setup.Working)
        note(text().setupNoteWorking, asks = false, busy = true)
        val paired = runCatching { adb.pair("127.0.0.1", port, code) }
            .onFailure { VpnLogBus.warning("SHARE", "Pairing failed: ${it.javaClass.simpleName} ${it.message}") }.getOrDefault(false)
        if (!paired) {
            move(CarbonShare.Setup.WaitingForCode)
            note(text().setupNoteWrong, asks = true)
            return
        }
        stopLooking()
        prefs.edit().putBoolean(PAIRED, true).apply()
        val started = start()
        move(if (started) CarbonShare.Setup.Idle else CarbonShare.Setup.Failed)
        note(if (started) text().setupNoteDone else text().setupNoteFailed, asks = false, ongoing = false)
    }

    /**
     * Starts the helper again by itself, after the phone restarted. Null when only the person can:
     * never paired, or no Wi-Fi, without which Android keeps wireless debugging off.
     */
    fun again(): Boolean? {
        if (!prefs.getBoolean(PAIRED, false) || !onWifi()) return null
        val resolver = context.contentResolver
        val wasOn = Settings.Global.getInt(resolver, WIRELESS, 0) == 1
        // The right to flip this switch was given by the helper's own first start.
        if (!wasOn && runCatching { Settings.Global.putInt(resolver, WIRELESS, 1) }.getOrDefault(false).not()) return null
        // On a Wi-Fi not allowed before, Android first asks the person.
        return try { start(if (wasOn) 12 else 40) } finally { if (!wasOn) runCatching { Settings.Global.putInt(resolver, WIRELESS, 0) } }
    }

    private fun start(seconds: Long = 12): Boolean = runCatching {
        val port = find(CONNECT, seconds) ?: error("wireless debugging is off")
        adb.setTimeout(10, TimeUnit.SECONDS)
        check(adb.connect("127.0.0.1", port)) { "not connected" }
        try {
            adb.openStream("shell:pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS; ${router.command()} sleep 1; echo carbon-started").use { stream ->
                val until = System.currentTimeMillis() + 8_000
                val seen = StringBuilder()
                val buffer = ByteArray(512)
                while ("carbon-started" !in seen && System.currentTimeMillis() < until) {
                    val n = stream.read(buffer, 0, buffer.size)
                    if (n <= 0) break
                    seen.append(String(buffer, 0, n))
                }
            }
        } finally { runCatching { adb.disconnect() } }
        (1..20).any { router.connect() || run { Thread.sleep(300); false } }
    }.onFailure { VpnLogBus.warning("SHARE", "The sharing helper did not start: ${it.javaClass.simpleName} ${it.message}") }.getOrDefault(false)

    // Where wireless debugging listens: Android announces it on the phone's own network.

    private fun look() {
        stopLooking()
        pairingPort = 0
        search = discover(PAIRING, onGone = { pairingPort = 0; if (step == CarbonShare.Setup.WaitingForCode) note(text().setupNoteWaiting, asks = false) }) { port ->
            pairingPort = port
            if (step == CarbonShare.Setup.WaitingForCode) note(text().setupNoteCode, asks = true)
        }
    }

    private fun stopLooking() {
        search?.let { runCatching { context.getSystemService(NsdManager::class.java).stopServiceDiscovery(it) } }
        search = null
    }

    private fun find(type: String, seconds: Long): Int? {
        val found = CompletableFuture<Int>()
        val listener = discover(type) { found.complete(it) }
        return try { runCatching { found.get(seconds, TimeUnit.SECONDS) }.getOrNull() } finally {
            runCatching { context.getSystemService(NsdManager::class.java).stopServiceDiscovery(listener) }
        }
    }

    private fun discover(type: String, onGone: () -> Unit = {}, onPort: (Int) -> Unit): NsdManager.DiscoveryListener {
        val nsd = context.getSystemService(NsdManager::class.java)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String?) {}
            override fun onDiscoveryStopped(serviceType: String?) {}
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) = onGone()
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsd.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {}
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        // Another phone on the same Wi-Fi announces the same thing.
                        val mine = runCatching { NetworkInterface.getByInetAddress(info.host) != null }.getOrDefault(false)
                        if (mine) onPort(info.port)
                    }
                })
            }
        }
        nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        return listener
    }

    fun onWifi(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        cm.allNetworks.any { n ->
            cm.getNetworkCapabilities(n)?.let { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) } == true
        }
    }.getOrDefault(false)

    private fun text() = CarbonShareText(Locale.getDefault().language == "fa")

    private fun note(body: String, asks: Boolean, busy: Boolean = false, ongoing: Boolean = true) {
        val t = text()
        val builder = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile_carbon)
            .setContentTitle(t.root)
            .setContentText(body)
            .setStyle(android.app.Notification.BigTextStyle().bigText(body))
            .setOngoing(ongoing).setAutoCancel(!ongoing).setOnlyAlertOnce(!asks)
        if (busy) builder.setProgress(0, 0, true)
        if (asks) {
            val reply = PendingIntent.getBroadcast(
                context, 0, Intent(context, CodeReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            builder.addAction(
                android.app.Notification.Action.Builder(null, t.setupEnterCode, reply)
                    .addRemoteInput(RemoteInput.Builder(CODE).setLabel(t.setupSixDigits).build()).build(),
            )
        }
        runCatching { context.getSystemService(NotificationManager::class.java).notify(NOTE, builder.build()) }
    }

    /** Receives the code from the notification. */
    class CodeReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(CODE)?.toString() ?: return
            val setup = current ?: return
            val pending = goAsync()
            kotlin.concurrent.thread(name = "carbon-share-pair") { try { setup.pair(code) } finally { pending.finish() } }
        }
    }

    /** Carbon's own key to this phone's debugging, kept in its private storage and out of backups. */
    private class Adb(context: Context) : AbsAdbConnectionManager() {
        private val key: PrivateKey
        private val certificate: Certificate

        init {
            val keyFile = File(context.noBackupFilesDir, "share.key")
            val certFile = File(context.noBackupFilesDir, "share.crt")
            val stored = runCatching {
                KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes())) to
                    CertificateFactory.getInstance("X.509").generateCertificate(certFile.inputStream())
            }.getOrNull()
            val (k, c) = stored ?: KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().let { pair ->
                val made = selfSigned(pair.public, pair.private)
                keyFile.writeBytes(pair.private.encoded)
                certFile.writeBytes(made)
                pair.private to CertificateFactory.getInstance("X.509").generateCertificate(made.inputStream())
            }
            key = k
            certificate = c
            api = Build.VERSION.SDK_INT
        }

        override fun getPrivateKey(): PrivateKey = key
        override fun getCertificate(): Certificate = certificate
        override fun getDeviceName(): String = "Carbon"

        private fun selfSigned(public: PublicKey, private: PrivateKey): ByteArray {
            val algorithm = AlgorithmIdentifier(PKCSObjectIdentifiers.sha256WithRSAEncryption, DERNull.INSTANCE)
            val name = X500Name("CN=Carbon")
            val body = V3TBSCertificateGenerator().apply {
                setSerialNumber(ASN1Integer(BigInteger.valueOf(System.currentTimeMillis())))
                setSignature(algorithm)
                setIssuer(name)
                setSubject(name)
                setStartDate(Time(Date(System.currentTimeMillis() - 86_400_000L)))
                setEndDate(Time(Date(System.currentTimeMillis() + 20L * 365 * 86_400_000L)))
                setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(public.encoded))
            }.generateTBSCertificate()
            val signature = Signature.getInstance("SHA256withRSA").apply { initSign(private); update(body.getEncoded("DER")) }.sign()
            return DERSequence(ASN1EncodableVector().apply { add(body); add(algorithm); add(DERBitString(signature)) }).getEncoded("DER")
        }
    }

    companion object {
        private const val CHANNEL = "carbon_share_setup"
        private const val NOTE = 4_117
        private const val CODE = "code"
        private const val PAIRED = "paired"
        private const val WIRELESS = "adb_wifi_enabled"
        private const val PAIRING = "_adb-tls-pairing._tcp"
        private const val CONNECT = "_adb-tls-connect._tcp"

        @Volatile private var current: ShareSetup? = null
    }
}
