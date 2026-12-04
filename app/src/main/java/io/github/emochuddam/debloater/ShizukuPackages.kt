package io.github.emochuddam.debloater

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Binder
import android.os.IBinder
import android.os.Process
import androidx.annotation.Keep
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

// Both sides use this narrow command vocabulary. The service never invokes a shell.
internal fun packageCommand(command: String): List<String>? {
    if (command == "am get-current-user") return listOf("/system/bin/am", "get-current-user")
    val tokens = command.split(' ')
    val user = tokens.getOrNull(tokens.indexOf("--user").takeIf { it >= 0 }?.plus(1) ?: return null)
        ?.toIntOrNull()?.takeIf { it >= 0 } ?: return null
    val suffix = "--user $user"
    val scans = listOf("-f -u ", "-s -u ", "-3 -u ", "", "-e ", "-d ")
    if (scans.any { command == "pm list packages $it$suffix" }) return listOf("/system/bin/pm") + tokens.drop(1)
    val packageId = tokens.last()
    val rule = Safety.rules.firstOrNull { it.id == packageId } ?: return null
    return when (command) {
        "pm disable-user $suffix $packageId", "pm enable $suffix $packageId" ->
            listOf("/system/bin/pm") + tokens.drop(1)
        "pm uninstall $suffix $packageId" ->
            if (rule.medium) null else listOf("/system/bin/pm") + tokens.drop(1)
        "cmd package install-existing $suffix $packageId" -> listOf("/system/bin/cmd") + tokens.drop(1)
        else -> null
    }
}

@Keep
class MojiPackageService(context: Context) : IMojiPackageService.Stub() {
    private val ownerUid = context.applicationInfo.uid

    private fun enforceOwner() {
        check(Binder.getCallingUid() == ownerUid) { "Moji service caller is not authorized." }
    }

    override fun uid(): Int {
        enforceOwner()
        return Process.myUid()
    }

    override fun execute(command: String): String {
        enforceOwner()
        val args = requireNotNull(packageCommand(command))
        val child = ProcessBuilder(args).redirectErrorStream(true).start()
        // Drain stdout concurrently so the deadline also covers a stuck command.
        val output = java.util.concurrent.FutureTask {
            child.inputStream.use { stream ->
                val buffer = ByteArray(8192)
                val bytes = java.io.ByteArrayOutputStream()
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    require(bytes.size() + count <= 256_000)
                    bytes.write(buffer, 0, count)
                }
                bytes.toString(Charsets.UTF_8.name())
            }
        }
        Thread(output, "Moji package output").apply { isDaemon = true }.start()
        try {
            val text = output.get(12, TimeUnit.SECONDS)
            if (!child.waitFor(2, TimeUnit.SECONDS) || child.exitValue() != 0 ||
                text.lineSequence().any { it.startsWith("Error:") || it.startsWith("Exception") }) {
                throw IOException("Android rejected the package command.")
            }
            return text
        } finally {
            child.destroyForcibly()
            output.cancel(true)
        }
    }

    override fun destroy() {
        if (Binder.getCallingUid() in setOf(ownerUid, 0, 2000)) exitProcess(0)
    }
}

internal class ShizukuPackages(context: Context, onLost: () -> Unit) {
    private val args = Shizuku.UserServiceArgs(ComponentName(context, MojiPackageService::class.java))
        .daemon(false).processNameSuffix("moji_packages").version(1)
    private var pending: CompletableDeferred<IMojiPackageService?>? = null
    @Volatile private var service: IMojiPackageService? = null
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            pending?.complete(IMojiPackageService.Stub.asInterface(binder))
        }

        override fun onServiceDisconnected(name: ComponentName) {
            pending?.complete(null)
            if (service != null) {
                service = null
                onLost()
            }
        }
    }

    suspend fun connect(): Int {
        check(Shizuku.pingBinder() && Shizuku.getVersion() >= 13) { "Start Shizuku v13 or newer, then try again." }
        check(Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) { "Allow Shizuku access for Moji first." }
        check(service == null)
        val wait = CompletableDeferred<IMojiPackageService?>()
        pending = wait
        try {
            Shizuku.bindUserService(args, connection)
            val binder = checkNotNull(withTimeoutOrNull(12_000) { wait.await() }) { "Shizuku could not start Moji’s package service." }
            val uid = binder.uid()
            check(uid in setOf(0, 2000) && uid == Shizuku.getUid()) { "Shizuku could not verify the connection’s privileges." }
            service = binder
            return uid
        } catch (error: Exception) {
            disconnect()
            throw error
        } finally {
            pending = null
        }
    }

    fun execute(command: String): String = checkNotNull(service) { "Shizuku disconnected." }.execute(command)

    fun disconnect() {
        service = null
        pending?.complete(null)
        runCatching { Shizuku.unbindUserService(args, connection, true) }
    }
}
