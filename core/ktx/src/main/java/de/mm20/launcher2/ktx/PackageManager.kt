package de.mm20.launcher2.ktx

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Base64
import java.security.MessageDigest

fun PackageManager.getApplicationInfoOrNull(
    packageName: String,
    flags: Int = 0,
): ApplicationInfo? {
    return try {
        getApplicationInfo(packageName, flags)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}

fun PackageManager.getApplicationIconOrNull(
    packageName: String,
): Drawable? {
    return try {
        getApplicationIcon(packageName)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}

/** Preserve the fingerprint format used by verified plugin metadata and MET Norway. */
fun PackageManager.signingFingerprint(packageName: String): ByteArray? {
    val signer = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        }
    } catch (_: PackageManager.NameNotFoundException) {
        // Packages can disappear between discovery and reading their details.
        null
    } ?: return null
    return MessageDigest.getInstance("SHA-1").digest(signer.toByteArray())
}

fun PackageManager.signingFingerprintBase64(packageName: String): String? =
    signingFingerprint(packageName)?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
