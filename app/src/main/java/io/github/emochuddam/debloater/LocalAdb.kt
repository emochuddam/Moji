package io.github.emochuddam.debloater

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbConnection
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEY_ALIAS = "adb-identity-wrap-v1"

internal class LocalAdb(context: Context) {
    private val prefs = context.getSharedPreferences("adb", Context.MODE_PRIVATE)
    private val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private val manager by lazy {
        val existing = keys.getKey(KEY_ALIAS, null) as? SecretKey
        val key = existing ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val stored = prefs.getString("identity", null)
        val (privateKey, certificate) = if (stored != null) {
            val fields = stored.split(".").map { Base64.decode(it, Base64.NO_WRAP) }
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, fields[0]))
            val privateKey = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(cipher.doFinal(fields[1])))
            val cert = CertificateFactory.getInstance("X.509").generateCertificate(fields[2].inputStream())
            privateKey to cert
        } else {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val subject = X500Name("CN=Moji The Debloater")
            val now = System.currentTimeMillis()
            val builder = JcaX509v3CertificateBuilder(subject, BigInteger.ONE, Date(now - 86400000),
                Date(now + 315576000000), subject, pair.public)
            val cert = JcaX509CertificateConverter().getCertificate(builder.build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private)))
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val value = listOf(cipher.iv, cipher.doFinal(pair.private.encoded), cert.encoded)
                .joinToString(".") { Base64.encodeToString(it, Base64.NO_WRAP) }
            check(prefs.edit().putString("identity", value).commit()) { "Could not save ADB identity." }
            pair.private to cert
        }
        object : AbsAdbConnectionManager() {
            override fun getPrivateKey() = privateKey
            override fun getCertificate(): Certificate = certificate
            override fun getDeviceName() = "Moji The Debloater"
        }.apply {
            setApi(Build.VERSION.SDK_INT)
            setHostAddress("127.0.0.1")
            setTimeout(8, TimeUnit.SECONDS)
            setThrowOnUnauthorised(true)
        }
    }
    val paired get() = prefs.getBoolean("paired", false)
    val port get() = prefs.getInt("port", 0)
    fun pair(port: Int, code: String) {
        require(port in 1024..65535 && code.matches(Regex("[0-9]{6}")))
        check(manager.pair("127.0.0.1", port, code)) { "Pairing failed. Request a fresh code in Android Settings." }
        check(prefs.edit().putBoolean("paired", true).commit())
    }
    fun connect(port: Int) {
        check(paired) { "Pair Debloater in Android’s Wireless debugging settings first." }
        require(port in 1024..65535)
        manager.disconnect()
        manager.connect("127.0.0.1", port)
        val connection = manager.adbConnection
        // LibADB 3.1.1 does not expose the negotiated TLS state publicly.
        val tls = AdbConnection::class.java.getDeclaredField("mIsTls").apply { isAccessible = true }
        if (connection == null || !manager.isConnected || !tls.getBoolean(connection)) {
            manager.disconnect()
            error("The local service did not establish authenticated Wireless debugging.")
        }
        check(shell("id -u").trim() == "2000") { "Expected Android’s restricted ADB shell user." }
        prefs.edit().putInt("port", port).apply()
    }
    fun disconnect() = manager.disconnect()
    fun shell(command: String): String {
        check(manager.isConnected) { "Wireless debugging is disconnected." }
        val token = "deb_" + UUID.randomUUID().toString().replace("-", "")
        val footer = Regex("\\n" + token + ":(\\d+)\\r?\\n")
        manager.openStream("shell:$command; printf '\\n$token:%s\\n' \$?").use { stream ->
            val input = stream.openInputStream()
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (output.size() < 512_000) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                output.write(buffer, 0, count)
                val result = output.toString("UTF-8")
                val match = footer.find(result) ?: continue
                val body = result.substring(0, match.range.first).trim()
                if (match.groupValues[1] != "0" || body.lineSequence().any {
                        it.startsWith("Error:") || it.startsWith("Failure [") || it.startsWith("Exception")
                    }) throw IOException("Android rejected the package operation.")
                return body
            }
        }
        throw IOException("Wireless debugging returned an incomplete response.")
    }
}
