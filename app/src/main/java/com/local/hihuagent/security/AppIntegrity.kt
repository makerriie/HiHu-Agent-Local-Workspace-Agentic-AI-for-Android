package com.local.hihuagent.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.local.hihuagent.BuildConfig
import java.security.MessageDigest

/**
 * Penjaga integritas APK: memastikan aplikasi yang berjalan ditandatangani oleh
 * sertifikat resmi (pinning sidik SHA-256), sehingga APK hasil bongkar-pasang
 * atau tanda tangan ulang pihak lain tidak bisa dipakai.
 *
 * Nilai `EXPECTED_SIGNER_SHA256` diisi otomatis oleh Gradle (build.gradle.kts)
 * dari keystore release yang dipakai saat membangun APK.
 */
object AppIntegrity {

    private const val ALGORITHM = "SHA-256"

    /** Sidik sertifikat resmi (huruf besar, tanpa titik dua). */
    private val expectedSigner: String = BuildConfig.EXPECTED_SIGNER_SHA256.uppercase()

    /**
     * true bila tanda tangan APK cocok dengan pin, atau bila build ini tidak
     * memakai pinning (mis. build komunitas tanpa keystore resmi).
     */
    fun isSignatureValid(context: Context): Boolean {
        val expected = expectedSigner
        if (expected.isBlank()) return true

        return runCatching {
            val signatures = readSignatures(context) ?: return false
            val signer = signatures.firstOrNull() ?: return false
            val digest = MessageDigest.getInstance(ALGORITHM).digest(signer.toByteArray())
            val actual = digest.joinToString(separator = "") { byte -> "%02X".format(byte) }
            actual == expected
        }.getOrDefault(false)
    }

    private fun readSignatures(context: Context): Array<android.content.pm.Signature>? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val info = context.packageManager.getPackageInfo(context.packageName, flags)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
    }
}