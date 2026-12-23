package com.carbonvpn.core.vpn

import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.RouteInfo
import android.os.Binder
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.system.Os
import dev.amirzr.flutter_v2ray_client.v2ray.core.HevTunCore
import hev.htproxy.TProxyService
import java.io.BufferedReader
import java.io.File
import java.io.Writer
import java.lang.reflect.Proxy
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.function.Supplier
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Puts tethered devices behind the VPN without root and without any setting on them.
 *
 * It is not part of the app's process: `adb` (or root) starts it with the rights of Android's own
 * shell user, which may do two things an app may not. It makes a test network, a tunnel whose
 * packets come to this process, and it asks tethering to prefer such a network as its way out.
 * Android then forwards the hotspot, the cable and Bluetooth into that tunnel, and hev hands every
 * connection to the app's [ShareServer].
 *
 * It waits on a loopback port, asleep, until the app connects with the token it was started with.
 * When the app goes away the test network goes with it, and tethering returns to normal by itself.
 */
object ShareHelper {
    const val VERSION = 2
    /** NetworkCapabilities.TRANSPORT_TEST, which the SDK does not list. */
    private const val TRANSPORT_TEST = 7
    private const val SHELL = "com.android.shell"
    private const val ADDRESS = "10.177.0.2"
    private const val GATEWAY = "10.177.0.1"
    private const val MTU = 1500

    private lateinit var context: Context
    private lateinit var tethering: Any
    private lateinit var connectivity: ConnectivityManager
    private var wanted: ConnectivityManager.NetworkCallback? = null
    private var tunnel: ParcelFileDescriptor? = null
    private var alive: IBinder? = null
    private var clients = -1
    @Volatile private var out: Writer? = null

    /** Arguments: port, token. */
    @JvmStatic
    fun main(args: Array<String>) {
        try {
            val port = args[0].toInt()
            val token = args[1]
            // Started by root: everything below needs the shell user, no more.
            if (Process.myUid() == 0) { Os.setgid(Process.SHELL_UID); Os.setuid(Process.SHELL_UID) }
            // Loaded now: an update of the app moves the file while this keeps running.
            TProxyService.TProxyIsRunning()
            Looper.prepareMainLooper()
            val thread = Class.forName("android.app.ActivityThread").getMethod("systemMain").invoke(null)!!
            context = (thread.javaClass.getMethod("getSystemContext").invoke(thread) as Context).createPackageContext(SHELL, 0).let(::ShellContext)
            tethering = Class.forName("android.net.TetheringManager").getConstructor(Context::class.java, Supplier::class.java)
                .newInstance(context, Supplier { service("tethering") })
            connectivity = service("connectivity").let { binder ->
                val stub = Class.forName("android.net.IConnectivityManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
                ConnectivityManager::class.java.getDeclaredConstructor(Context::class.java, Class.forName("android.net.IConnectivityManager"))
                    .apply { isAccessible = true }.newInstance(context, stub) as ConnectivityManager
            }
            val server = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 4) }
            println("carbon-share ready")
            System.out.flush()
            thread(name = "carbon-share-accept") {
                while (true) runCatching { server.accept().use { serve(it, token) } }
            }
            watchClients()
            Looper.loop()
        } catch (e: Throwable) {
            println("carbon-share failed: ${cause(e)}")
            exitProcess(1)
        }
    }

    private fun serve(socket: Socket, token: String) {
        socket.tcpNoDelay = true
        socket.soTimeout = 5_000
        val input: BufferedReader = socket.getInputStream().bufferedReader()
        val writer = socket.getOutputStream().bufferedWriter()
        if (input.readLine() != token) return
        socket.soTimeout = 0
        out = writer
        try {
            say("HELLO $VERSION")
            if (clients >= 0) say("CLIENTS $clients")
            while (true) {
                val words = (input.readLine() ?: return).split(' ')
                when (words[0]) {
                    "ON" -> try {
                        start(words[1].toInt(), words[2], words[3])
                        say("ON")
                    } catch (e: Throwable) {
                        stop()
                        say("ERROR ${cause(e)}")
                    }
                    "OFF" -> { stop(); say("OFF") }
                    // The app was updated: it starts the new one itself.
                    "QUIT" -> { stop(); exitProcess(0) }
                }
            }
        } finally {
            out = null
            stop()
        }
    }

    private fun say(line: String) {
        val w = out ?: return
        synchronized(w) { runCatching { w.write(line); w.write("\n"); w.flush() } }
    }

    private fun start(socksPort: Int, user: String, pass: String) {
        stop()
        val tests = context.getSystemService("test_network") ?: error("no test networks")
        val address = LinkAddress::class.java.getConstructor(InetAddress::class.java, Int::class.javaPrimitiveType)
            .newInstance(InetAddress.getByName(ADDRESS), 24)
        val create = tests.javaClass.methods.filter { it.name == "createTunInterface" && it.parameterTypes.size == 1 }
        val made = (create.firstOrNull { it.parameterTypes[0] == Collection::class.java }?.invoke(tests, listOf(address))
            ?: create.first { it.parameterTypes[0].isArray }.invoke(tests, arrayOf(address)))!!
        val fd = made.javaClass.getMethod("getFileDescriptor").invoke(made) as ParcelFileDescriptor
        tunnel = fd
        val name = made.javaClass.getMethod("getInterfaceName").invoke(made) as String

        val config = File("/data/local/tmp/.carbon-share-${Process.myPid()}")
        try {
            // Names are answered inside hev and dialled by name, so they are looked up where the VPN ends.
            Os.close(Os.open(config.path, android.system.OsConstants.O_CREAT or android.system.OsConstants.O_WRONLY or android.system.OsConstants.O_TRUNC, 384))
            config.writeText(HevTunCore.buildYaml(socksPort, MTU, ADDRESS, null, false, false, user, pass, pipeline = false, tcpTimeoutSeconds = 2100, mapDns = true))
            if (!TProxyService.TProxyStartService(config.path, fd.fd)) error("hev refused to start")
        } finally {
            // hev has read it once it runs; a moment is allowed for its own thread.
            thread { Thread.sleep(1_500); config.delete() }
        }

        val link = LinkProperties().apply {
            interfaceName = name
            LinkProperties::class.java.getMethod("setLinkAddresses", Collection::class.java).invoke(this, listOf(address))
            val prefix = IpPrefix::class.java.getConstructor(InetAddress::class.java, Int::class.javaPrimitiveType).newInstance(InetAddress.getByName("0.0.0.0"), 0)
            addRoute(
                RouteInfo::class.java.getConstructor(IpPrefix::class.java, InetAddress::class.java, String::class.java, Int::class.javaPrimitiveType)
                    .newInstance(prefix, InetAddress.getByName(GATEWAY), name, 1),
            )
            setDnsServers(listOf(InetAddress.getByName(HevTunCore.MAP_DNS_ADDRESS)))
        }
        val binder = Binder().also { alive = it }
        prefer(true)
        // Android ends a network nobody asks for after half a minute, so this asks for as long as it runs.
        val up = CountDownLatch(1)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { up.countDown() }
            override fun onLost(network: Network) { if (wanted === this) say("LOST") }
        }
        wanted = callback
        val request = NetworkRequest.Builder().addTransportType(TRANSPORT_TEST)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_TRUSTED).removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .setNetworkSpecifier(
                Class.forName("android.net.TestNetworkSpecifier").getConstructor(String::class.java).newInstance(name) as android.net.NetworkSpecifier,
            ).build()
        connectivity.requestNetwork(request, callback)
        tests.javaClass.getMethod("setupTestNetwork", LinkProperties::class.java, Boolean::class.javaPrimitiveType, IBinder::class.java)
            .invoke(tests, link, false, binder)
        if (!up.await(6, TimeUnit.SECONDS)) error("the test network did not start")
    }

    private fun stop() {
        val fd = tunnel ?: return
        tunnel = null
        wanted.let { wanted = null; if (it != null) runCatching { connectivity.unregisterNetworkCallback(it) } }
        runCatching { prefer(false) }
        runCatching { TProxyService.TProxyStopService() }
        // Closing the interface is what ends the network.
        runCatching { fd.close() }
        alive = null
    }

    private fun prefer(on: Boolean) {
        tethering.javaClass.getMethod("setPreferTestNetworks", Boolean::class.javaPrimitiveType).invoke(tethering, on)
    }

    /** How many devices are joined: they all look like one from inside the tunnel. */
    private fun watchClients() {
        runCatching {
            val type = Class.forName("android.net.TetheringManager\$TetheringEventCallback")
            // An interface with default methods: the ones not wanted here simply do nothing.
            val callback = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { self, method, args ->
                when (method.name) {
                    "onClientsChanged" -> { clients = (args[0] as Collection<*>).size; say("CLIENTS $clients"); null }
                    "hashCode" -> System.identityHashCode(self)
                    "equals" -> self === args?.firstOrNull()
                    "toString" -> "carbon-share"
                    else -> null
                }
            }
            tethering.javaClass.methods.first { it.name == "registerTetheringEventCallback" && it.parameterTypes.size == 2 }
                .invoke(tethering, Executor { it.run() }, callback)
        }
    }

    private fun service(name: String): IBinder =
        Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name) as? IBinder ?: error("no $name service")

    /** Android checks that the package a caller names belongs to it, and this process is the shell's. */
    private class ShellContext(base: Context) : ContextWrapper(base) {
        override fun getPackageName(): String = SHELL
        override fun getOpPackageName(): String = SHELL
        override fun getApplicationContext(): Context = this
        override fun getAttributionSource(): AttributionSource = AttributionSource.Builder(Process.SHELL_UID).setPackageName(SHELL).build()
    }

    private fun cause(e: Throwable): String {
        var c = e
        while (c is java.lang.reflect.InvocationTargetException && c.cause != null) c = c.cause!!
        return "${c.javaClass.simpleName}: ${c.message.orEmpty().replace('\n', ' ').take(200)}"
    }
}
