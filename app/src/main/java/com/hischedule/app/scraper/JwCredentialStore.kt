package com.hischedule.app.scraper

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 旧版「网页导课记住的账号密码」的清理入口 + 全局加密工具。
 *
 * 早期网页导课会记住学号密码、在后台静默代填提交；这条路已经废了（手动网页导入
 * 由用户在网页上自己填，不代填也不留存），所以读/写方法一并删掉，只剩 [clear]：
 * 把老版本可能写在本机的那些记录抹掉，别给升级上来的用户留残余密码。
 *
 * 现在本类的实际用途是给 [JwAccountStore] / [JwTicketStore] 提供同一把 AES 密钥的
 * 加解密（[encryptSecret] / [decryptSecret]），免得两处各生成一把、也免得实现漂移。
 *
 * 密码不落明文：用 Android Keystore 托管的 AES-256-GCM 密钥加密后存盘。
 * 密钥生成在系统安全硬件（TEE）里、不导出，其他应用与 adb 备份都拿不到明文；
 * 密文带随机 IV，同一密码每次落盘结果都不同。
 *
 * 兜底：极少数机型的 Keystore 初始化失败时退回明文键——功能比存储强度重要，
 * 且 App 私有目录本身其他应用读不到。
 */
object JwCredentialStore {

    private const val PREF = "jw_credentials"

    /** 旧版明文密码键：只删不写。 */
    private const val KEY_USER = "user"
    private const val KEY_PASSWORD = "password"

    /** 旧版加密密码键：「iv:密文」，两段都是 base64。 */
    private const val KEY_PASSWORD_ENC = "password_enc"

    private const val KS_ALIAS = "jw_credentials_key"
    private const val GCM_TAG_BITS = 128

    fun clear(context: Context) {
        prefs(context).edit()
            .remove(KEY_USER)
            .remove(KEY_PASSWORD)
            .remove(KEY_PASSWORD_ENC)
            .apply()
    }

    /**
     * 给多账号存储（[JwAccountStore]）复用的加解密：同一把 Keystore 密钥，
     * 免得再生成一把、也免得两处实现漂移。失败时返回 null / 空串（照旧走调用方的兜底）。
     */
    internal fun encryptSecret(context: Context, plain: String): String? = encrypt(context, plain)

    internal fun decryptSecret(context: Context, data: String): String = decrypt(context, data)

    /** Keystore 里的 AES 密钥；没有就生成一把。任何一步失败返回 null（走明文兜底）。 */
    private fun key(context: Context): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KS_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KS_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generator.generateKey()
    }.getOrNull()

    private fun encrypt(context: Context, plain: String): String? {
        val secret = key(context) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secret)
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val body = Base64.encodeToString(
                cipher.doFinal(plain.toByteArray(Charsets.UTF_8)),
                Base64.NO_WRAP,
            )
            "$iv:$body"
        }.getOrNull()
    }

    private fun decrypt(context: Context, data: String): String {
        val split = data.indexOf(':')
        if (split <= 0) return ""
        val secret = key(context) ?: return ""
        return runCatching {
            val spec = GCMParameterSpec(
                GCM_TAG_BITS,
                Base64.decode(data.substring(0, split), Base64.NO_WRAP),
            )
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secret, spec)
            String(
                cipher.doFinal(Base64.decode(data.substring(split + 1), Base64.NO_WRAP)),
                Charsets.UTF_8,
            )
        }.getOrDefault("")
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
