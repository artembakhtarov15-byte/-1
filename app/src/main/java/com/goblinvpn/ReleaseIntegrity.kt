package com.goblinvpn

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.security.MessageDigest

object ReleaseIntegrity {
    fun expectedReleaseCertificateMatches(context: Context): Boolean {
        val expected = BuildConfig.RELEASE_CERT_SHA256
            .replace(":", "")
            .trim()
            .uppercase()
        if (BuildConfig.DEBUG || expected.isBlank()) return true

        val actual = packageCertificateHashes(context)
        return actual.any { it.replace(":", "").trim().uppercase() == expected }
    }

    private fun packageCertificateHashes(context: Context): Set<String> {
        val packageManager = context.packageManager
        val packageName = context.packageName
        val signatures: List<ByteArray> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val packageInfo = packageManager.getPackageInfo(
                packageName,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
            val signers: Array<Signature>? = packageInfo.signingInfo?.apkContentsSigners
            signers?.map { signer: Signature -> signer.toByteArray() }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            val packageInfo = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            packageInfo.signatures?.map { signature -> signature.toByteArray() }.orEmpty()
        }

        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.map { certificate: ByteArray ->
            digest.digest(certificate)
                .joinToString(":") { byte -> "%02X".format(byte) }
        }.toSet()
    }
}
