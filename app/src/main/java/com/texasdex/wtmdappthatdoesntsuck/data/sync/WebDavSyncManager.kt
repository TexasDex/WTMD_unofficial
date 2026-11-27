package com.texasdex.wtmdappthatdoesntsuck.data.sync

import android.content.Context
import android.security.KeyChain
import com.texasdex.wtmdappthatdoesntsuck.data.local.PreferenceManager
import com.texasdex.wtmdappthatdoesntsuck.data.repository.SongRepository
import com.texasdex.wtmdappthatdoesntsuck.util.CryptoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.Socket
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import javax.net.ssl.*

class KeyChainKeyManager(
    private val alias: String,
    private val privateKey: PrivateKey,
    private val chain: Array<X509Certificate>
) : X509ExtendedKeyManager() {

    override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> {
        return arrayOf(alias)
    }

    override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String {
        return alias
    }

    override fun chooseEngineClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, engine: SSLEngine?): String {
        return alias
    }

    override fun getCertificateChain(alias: String?): Array<X509Certificate>? {
        return if (this.alias == alias) chain else null
    }

    override fun getPrivateKey(alias: String?): PrivateKey? {
        return if (this.alias == alias) privateKey else null
    }

    override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null

    override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null

    override fun chooseEngineServerAlias(keyType: String?, issuers: Array<out Principal>?, engine: SSLEngine?): String? = null
}

class WebDavSyncManager(
    private val context: Context,
    private val repository: SongRepository,
    private val preferenceManager: PreferenceManager
) {
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    private val baseClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun getOkHttpClient(): OkHttpClient {
        val certAlias = preferenceManager.getWebDavCertAlias()
        if (!certAlias.isNullOrEmpty()) {
            val certClient = createClientWithCert(certAlias)
            if (certClient != null) {
                return certClient
            }
        }
        return baseClient
    }

    private fun createClientWithCert(alias: String): OkHttpClient? {
        return try {
            val privateKey = KeyChain.getPrivateKey(context, alias) ?: return null
            val chain = KeyChain.getCertificateChain(context, alias) ?: return null
            if (chain.isEmpty()) return null

            val keyManager = KeyChainKeyManager(alias, privateKey, chain)

            val trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            trustManagerFactory.init(null as KeyStore?)
            val trustManagers = trustManagerFactory.trustManagers
            val x509TrustManager = trustManagers.first { it is X509TrustManager } as X509TrustManager

            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(arrayOf(keyManager), arrayOf(x509TrustManager), SecureRandom())

            baseClient.newBuilder()
                .sslSocketFactory(sslContext.socketFactory, x509TrustManager)
                .build()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun getAuthHeader(): String? {
        val user = preferenceManager.getWebDavUser()
        val pass = preferenceManager.getWebDavPass()
        if (user.isEmpty() || pass.isEmpty()) return null
        return Credentials.basic(user, pass)
    }

    private fun getBaseUrl(): String {
        var url = preferenceManager.getWebDavUrl().trim()
        if (url.isEmpty()) return ""
        if (!url.startsWith("http")) url = "https://$url"
        if (!url.endsWith("/")) url += "/"
        return url
    }

    private fun getRemoteFilePath() = getBaseUrl() + "liked_songs.json"

    private fun getDetailedErrorMessage(e: Exception): String {
        val msg = e.localizedMessage ?: e.message ?: ""
        return when {
            msg.contains("400") || msg.contains("Bad Request") ->
                "HTTP 400 Bad Request. If your server requires mutual TLS, please select a Client Certificate in Settings."
            e is java.net.UnknownHostException -> "Server not found. Check the URL."
            e is java.net.SocketTimeoutException -> "Connection timed out. The server might be down."
            e is java.net.ConnectException -> "Connection refused. Check the URL and your internet."
            e is SSLException -> "TLS handshake failed. If your server requires mutual TLS, please select a Client Certificate in Settings."
            e is IOException -> e.localizedMessage ?: e.message ?: "Network error"
            else -> e.toString()
        }
    }

    suspend fun sync() = withContext(Dispatchers.IO) {
        if (!preferenceManager.isWebDavEnabled()) return@withContext
        val url = getBaseUrl()
        if (url.isEmpty()) return@withContext

        _isSyncing.value = true
        try {
            downloadAndMergeInternal()
            uploadInternal()
            preferenceManager.setWebDavError(null)
        } catch (e: Exception) {
            preferenceManager.setWebDavError(getDetailedErrorMessage(e))
            e.printStackTrace()
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun downloadAndMerge() = withContext(Dispatchers.IO) {
        if (!preferenceManager.isWebDavEnabled()) return@withContext
        if (getBaseUrl().isEmpty()) return@withContext

        _isSyncing.value = true
        try {
            downloadAndMergeInternal()
            preferenceManager.setWebDavError(null)
        } catch (e: Exception) {
            preferenceManager.setWebDavError(getDetailedErrorMessage(e))
            e.printStackTrace()
        } finally {
            _isSyncing.value = false
        }
    }

    private suspend fun downloadAndMergeInternal() {
        val remoteUrl = getRemoteFilePath()
        val auth = getAuthHeader()

        val request = Request.Builder()
            .url(remoteUrl)
            .apply { auth?.let { header("Authorization", it) } }
            .get()
            .build()

        getOkHttpClient().newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                var content = response.body?.string()
                if (!content.isNullOrEmpty()) {
                    val encryptionKey = preferenceManager.getWebDavEncryptionKey()
                    if (encryptionKey.isNotEmpty()) {
                        try {
                            content = CryptoUtils.decrypt(content, encryptionKey)
                        } catch (decErr: Exception) {
                            throw IOException("Decryption failed. Incorrect encryption password?")
                        }
                    }
                    repository.importLikedSongsFromJson(content)
                }
            } else if (response.code != 404) {
                val msg = response.message.ifEmpty { "HTTP ${response.code}" }
                throw IOException("Download failed: $msg")
            }
        }
    }

    suspend fun upload() = withContext(Dispatchers.IO) {
        if (!preferenceManager.isWebDavEnabled()) return@withContext
        if (getBaseUrl().isEmpty()) return@withContext
        
        _isSyncing.value = true
        try {
            uploadInternal()
            preferenceManager.setWebDavError(null)
        } catch (e: Exception) {
            preferenceManager.setWebDavError(getDetailedErrorMessage(e))
            e.printStackTrace()
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun testConnection(): Result<Unit> = withContext(Dispatchers.IO) {
        val url = getBaseUrl()
        if (url.isEmpty()) return@withContext Result.failure(Exception("URL is empty"))

        try {
            val testFileUrl = url + "wtmd_test.txt"
            val auth = getAuthHeader()
            val testContent = "WTMD Connection Test ${System.currentTimeMillis()}"

            // 1. Upload
            val putRequest = Request.Builder()
                .url(testFileUrl)
                .apply { auth?.let { header("Authorization", it) } }
                .put(testContent.toRequestBody("text/plain".toMediaType()))
                .build()

            getOkHttpClient().newCall(putRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = response.message.ifEmpty { "HTTP ${response.code}" }
                    throw IOException("Upload failed: $msg")
                }
            }

            // 2. Download
            val getRequest = Request.Builder()
                .url(testFileUrl)
                .apply { auth?.let { header("Authorization", it) } }
                .get()
                .build()

            var downloadedContent: String? = null
            getOkHttpClient().newCall(getRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = response.message.ifEmpty { "HTTP ${response.code}" }
                    throw IOException("Download failed: $msg")
                }
                downloadedContent = response.body?.string()
            }

            if (downloadedContent != testContent) {
                throw IOException("Data integrity check failed (content mismatch)")
            }

            // 3. Delete (cleanup)
            val deleteRequest = Request.Builder()
                .url(testFileUrl)
                .apply { auth?.let { header("Authorization", it) } }
                .delete()
                .build()

            getOkHttpClient().newCall(deleteRequest).execute().use { }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(getDetailedErrorMessage(e)))
        }
    }

    private suspend fun uploadInternal() {
        val remoteUrl = getRemoteFilePath()
        val auth = getAuthHeader()
        val tempUrl = "$remoteUrl.tmp"

        var json = repository.exportLikedSongsToJson()
        val encryptionKey = preferenceManager.getWebDavEncryptionKey()
        if (encryptionKey.isNotEmpty()) {
            json = CryptoUtils.encrypt(json, encryptionKey)
        }

        // 1. Upload to temp file
        val putRequest = Request.Builder()
            .url(tempUrl)
            .apply { auth?.let { header("Authorization", it) } }
            .put(json.toRequestBody("application/json".toMediaType()))
            .build()

        getOkHttpClient().newCall(putRequest).execute().use { response ->
            if (!response.isSuccessful) {
                val msg = response.message.ifEmpty { "HTTP ${response.code}" }
                throw IOException("Temp upload failed: $msg")
            }
        }
        
        // 2. Check if we need to backup the existing file
        val headRequest = Request.Builder()
            .url(remoteUrl)
            .apply { auth?.let { header("Authorization", it) } }
            .head()
            .build()

        getOkHttpClient().newCall(headRequest).execute().use { response ->
            if (response.isSuccessful) {
                val lastModifiedStr = response.header("Last-Modified")
                if (lastModifiedStr != null) {
                    val lastModified = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US).parse(lastModifiedStr)
                    if (lastModified != null) {
                        val oneWeekAgo = Date(System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L)
                        if (lastModified.before(oneWeekAgo)) {
                            backupRemoteFile(remoteUrl, auth)
                        }
                    }
                }
            }
        }

        // 3. Move temp file to final destination
        val moveRequest = Request.Builder()
            .url(tempUrl)
            .apply { auth?.let { header("Authorization", it) } }
            .header("Destination", remoteUrl)
            .header("Overwrite", "T")
            .method("MOVE", null)
            .build()

        getOkHttpClient().newCall(moveRequest).execute().use { response ->
            if (!response.isSuccessful) {
                val msg = response.message.ifEmpty { "HTTP ${response.code}" }
                throw IOException("Move failed: $msg")
            }
        }
    }

    private fun backupRemoteFile(remoteUrl: String, auth: String?) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val backupUrl = remoteUrl.replace(".json", "_$dateStr.json")
        
        val moveRequest = Request.Builder()
            .url(remoteUrl)
            .apply { auth?.let { header("Authorization", it) } }
            .header("Destination", backupUrl)
            .header("Overwrite", "T")
            .method("MOVE", null)
            .build()

        try {
            getOkHttpClient().newCall(moveRequest).execute().use { }
        } catch (e: Exception) {
            // MOVE is optional, ignore failures
        }
    }
}
