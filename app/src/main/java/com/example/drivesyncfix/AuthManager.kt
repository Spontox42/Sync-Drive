package com.example.drivesyncfix

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import java.security.MessageDigest
import java.util.Locale

/**
 * Wraps Google Sign-In + access token retrieval for Drive API calls.
 *
 * You must create your own OAuth client in Google Cloud Console (see README)
 * and enable the Drive API there -- this app has no bundled credentials.
 */
object AuthManager {

    private const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive"

    fun getSignInClient(context: Context): GoogleSignInClient {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DRIVE_SCOPE))
            .build()
        return GoogleSignIn.getClient(context, options)
    }

    fun getLastSignedInAccount(context: Context): GoogleSignInAccount? =
        GoogleSignIn.getLastSignedInAccount(context)

    @Volatile private var cachedToken: String? = null

    /**
     * Blocking call -- must run off the main thread. Fetches an OAuth2 access token.
     */
    fun getFreshAccessToken(context: Context): String {
        cachedToken?.let { return it }
        return refreshAccessToken(context)
    }

    /**
     * Clears the cached token and forces GoogleAuthUtil to fetch a brand new token from Google.
     * Call this when an HTTP 401 occurs.
     */
    @Synchronized
    fun refreshAccessToken(context: Context): String {
        val account = getLastSignedInAccount(context)
            ?: throw IllegalStateException("No signed-in Google account")
        cachedToken?.let { token ->
            runCatching { GoogleAuthUtil.clearToken(context, token) }
        }
        val newToken = GoogleAuthUtil.getToken(context, account.account!!, "oauth2:$DRIVE_SCOPE")
        cachedToken = newToken
        return newToken
    }

    fun clearCachedToken() {
        cachedToken = null
    }

    fun signOut(context: Context, onComplete: () -> Unit) {
        clearCachedToken()
        getSignInClient(context).signOut().addOnCompleteListener {
            onComplete()
        }
    }

    /**
     * Reads the current APK's signing certificate SHA-1 fingerprint formatted as AA:BB:CC:...
     * Used to help users register the exact matching Android OAuth Client ID in Google Cloud Console.
     */
    @Suppress("DEPRECATION")
    fun getAppSigningSha1(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = info.signingInfo
                val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo?.signingCertificateHistory
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return@runCatching null

            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            formatSha1Bytes(digest)
        }.getOrNull()
    }

    fun formatSha1Bytes(digest: ByteArray): String {
        return digest.joinToString(":") { byte ->
            String.format(Locale.US, "%02X", byte.toInt() and 0xFF)
        }
    }
}
