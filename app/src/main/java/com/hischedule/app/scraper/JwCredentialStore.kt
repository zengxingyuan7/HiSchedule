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
 * 记住的教务账号密码：登录一次之后一直留着，之后进入导课页由它在后台静默填表提交，
 * 用户不用再看一遍登录页（2026-12-09 起改为长期保存，不再随离开页面清空）。
 *
 * 落盘时机是「登录成功」那一刻（见 ImportScreen），只在 Cookie 失效时才会用到；
 * 用户主动点「切换账号」时一并清掉（ImportScreen.clearLoginData）。
 *
 * 密码不落明文：用 Android Keystore 托管的 AES-256-GCM 密钥加密后存盘。
 * 密钥生成在系统安全硬件（TEE）里、不导出，其他应用与 adb 备份都拿不到明文；
 * 密文带随机 IV，同一密码每次落盘结果都不同。学号本身不是秘密，仍按明文存（用来预填）。
 *
 * 兜底：极少数机型的 Keystore 初始化失败时退回旧的明文键——登录功能比存储强度重要，
 * 且 App 私有目录本身其他应用读不到。
 */
object JwCredentialStore {

    private const val PREF = "jw_credentials"
    private const val KEY_USER = "user"

    /** 旧版明文密码键：只读不写，读到即迁移成密文并删掉。 */
    private const val KEY_PASSWORD = "password"

    /** 加密密码：「iv:密文」，两段都是 base64。 */
    private const val KEY_PASSWORD_ENC = "password_enc"

    private const val KS_ALIAS = "jw_credentials_key"
    private const val GCM_TAG_BITS = 128

    fun user(context: Context): String = prefs(context).getString(KEY_USER, "").orEmpty()

    fun password(context: Context): String {
        val prefs = prefs(context)
        prefs.getString(KEY_PASSWORD_ENC, null)?.let { return decrypt(context, it) }
        // 旧版本存的是明文：读一次就顺手迁移，把明文键清掉。
        val legacy = prefs.getString(KEY_PASSWORD, "").orEmpty()
        if (legacy.isNotEmpty()) {
            save(context, "", legacy)
        }
        return legacy
    }

    fun save(context: Context, user: String, password: String) {
        val editor = prefs(context).edit()
        if (user.isNotBlank()) editor.putString(KEY_USER, user)
        if (password.isNotBlank()) {
            val enc = encrypt(context, password)
            if (enc != null) {
                editor.putString(KEY_PASSWORD_ENC, enc)
                editor.remove(KEY_PASSWORD)
            } else {
                // Keystore 不可用：退回明文键，保登录功能可用。
                editor.putString(KEY_PASSWORD, password)
            }
        }
        editor.apply()
    }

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
