package com.goblinvpn

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest

object ReleaseIntegrity {
    fun expectedReleaseCertificateMatches(context: Context): Boolean {
        val expected = BuildConfig.RELEASE_CERT_SHA256
            .replace(":", "")
            .trim()
            .uppercase()
        if (BuildConfig.DEBUG || expected.isBlank()) return true

        val actual = installedCertificateHashes(context)
        return actual.any { normalize(it) == expected }
    }

    fun downloadedApkCertificateMatches(context: Context, apkFile: File): Boolean {
        val packageManager = context.packageManager
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageManager.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
        } ?: return false
        if (archiveInfo.packageName != context.packageName) return false

        val downloadedSignatures: List<ByteArray> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray() }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.signatures?.map(Signature::toByteArray).orEmpty()
        }
        val installed = installedCertificateHashes(context).map(::normalize).toSet()
        return certificateHashes(downloadedSignatures).any { normalize(it) in installed }
    }

    private fun installedCertificateHashes(context: Context): Set<String> {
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

        return certificateHashes(signatures)
    }

    private fun certificateHashes(signatures: List<ByteArray>): Set<String> {
        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.map { certificate: ByteArray ->
            digest.digest(certificate)
                .joinToString(":") { byte -> "%02X".format(byte) }
        }.toSet()
    }

    private fun normalize(hash: String): String =
        hash.replace(":", "").trim().uppercase()
}
