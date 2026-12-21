package de.mm20.launcher2.nextcloud

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import de.mm20.launcher2.serialization.Json
import de.mm20.launcher2.webdav.WebDavApi
import de.mm20.launcher2.webdav.WebDavFile
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.basicAuth
import io.ktor.client.request.delete
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLParserException
import io.ktor.http.parameters
import io.ktor.http.path
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class NextcloudApiHelper(val context: Context) {

    // Sign-in can target a different account or server. Only account operations use saved credentials.
    private val loginClient by lazy {
        HttpClient {
            install(ContentNegotiation) {
                json(Json.Lenient)
            }
        }
    }

    private val httpClient by lazy {
        loginClient.config {
            defaultRequest {
                val user = getUserName()
                val token = getToken()
                if (user != null && token != null) {
                    basicAuth(user, token)
                }
            }
        }
    }

    private val preferences by lazy {
        createPreferences()
    }

    private fun createPreferences(catchErrors: Boolean = true): SharedPreferences {
        try {
            val masterKey =
                MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            return EncryptedSharedPreferences.create(
                context,
                "nextcloud",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            if (!catchErrors) throw e
            // The preferences can't be read, e.g. after Android restored them on another device
            // without their key. Deleting only the file would keep them in Android's in-memory
            // cache, and the retry would fail the same way.
            context.deleteSharedPreferences("nextcloud")
            return createPreferences(false)
        }
    }

    fun getLoginIntent(): Intent {
        return Intent(context, LoginActivity::class.java)
    }

    fun login(activity: Activity) {
        activity.startActivity(getLoginIntent())
    }


    /**
     * Perform a POST request to the /index.php/login/v2 endpoint of the given Nextcloud server
     * and return the response. Returns null if an error occurs.
     */
    internal suspend fun startLoginFlow(serverUrl: String): LoginFlowResponse? {
        val response = try {
            loginClient.post {
                url {
                    takeFrom(serverUrl)
                    path("index.php", "login", "v2")
                }
                header(HttpHeaders.UserAgent, context.getString(R.string.app_name))
            }
        } catch (e: IOException) {
            Log.w("NextcloudApiHelper", "HTTP error")
            null
        } catch (e: URLParserException) {
            // Invalid URL
            Log.w("NextcloudApiHelper", "HTTP error")
            null
        } catch (e: IllegalArgumentException) {
            // Invalid URL (rejected by OkHttp, e.g. invalid host)
            Log.w("NextcloudApiHelper", "HTTP error")
            null
        }
        if (response?.status != HttpStatusCode.OK) {
            Log.w("NextcloudApiHelper", "Sign-in status: ${response?.status?.value}")
            return null
        }

        return try {
            response.body<LoginFlowResponse>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Not SerializationException: body() throws JsonConvertException for invalid JSON, and
            // NoTransformationFoundException if the response isn't JSON at all
            Log.w("NextcloudApiHelper", "Invalid response body")
            null
        }
    }

    /** Poll the endpoint issued for this browser sign-in to retrieve the resulting app password. */
    internal suspend fun pollLoginFlow(loginFlow: LoginFlowResponse): LoginPollResponse? {
        val response = try {
            loginClient.submitForm(
                url = loginFlow.poll.endpoint,
                formParameters = parameters {
                    append("token", loginFlow.poll.token)
                }
            )
        } catch (e: IOException) {
            Log.w("NextcloudApiHelper", "HTTP error")
            null
        }
        if (response?.status != HttpStatusCode.OK) {
            Log.w("NextcloudApiHelper", "Sign-in status: ${response?.status?.value}")
            return null
        }

        return try {
            response.body<LoginPollResponse>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Not SerializationException: body() throws JsonConvertException for invalid JSON, and
            // NoTransformationFoundException if the response isn't JSON at all
            Log.w("NextcloudApiHelper", "Invalid response body")
            null
        }
    }

    suspend fun getLoggedInUser(): NcUser? {
        val server = getServer()
        val username = getUserName()
        val token = getToken()

        if (server == null || username == null || token == null) {
            return null
        }

        val displayName = getDisplayName() ?: return null

        return NcUser(
            displayName,
            username
        )
    }

    /**
     * Returns the user's display name or user name if the user is logged in and their token has
     * not been revoked,
     * returns null if they are not logged in.
     */
    private suspend fun getDisplayName(): String? {

        val displayname = preferences.getString("displayname", null)
        if (displayname != null) {
            return displayname
        }

        val server = getServer() ?: return null

        val response = try {
            httpClient.get {
                url {
                    takeFrom(server)
                    path("ocs", "v1.php", "cloud", "user")
                    parameter("format", "json")
                }
                header("OCS-APIRequest", "true")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Log.w("NextcloudApiHelper", "HTTP error")
            return getUserName()
        }

        if (response.status == HttpStatusCode.Unauthorized) {
            // Token has been revoked
            logout()
            return null
        }
        if (response.status != HttpStatusCode.OK) {
            // Don't log out on temporary server errors
            return getUserName()
        }
        val body = try {
            response.body<UserReponse>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Not SerializationException: body() throws JsonConvertException for invalid JSON, and
            // NoTransformationFoundException if the response isn't JSON at all
            Log.w("NextcloudApiHelper", "Invalid response body")
            return getUserName()
        }

        return withContext(Dispatchers.IO) {
            val name = body.ocs.data.displayName

            preferences.edit {
                putString("displayname", name)
            }

            return@withContext name
                ?: getUserName()
        }
    }

    fun getServer(): String? {
        return preferences.getString("server", null)
    }

    fun getUserName(): String? {
        return preferences.getString("username", null)
    }

    private fun getToken(): String? {
        return preferences.getString("token", null)
    }

    internal fun setServer(server: String, username: String, token: String) {
        preferences.edit {
            putString("server", server)
            putString("username", username)
            putString("token", token)
            remove("displayname")
        }
    }

    suspend fun logout() {
        val server = getServer()
        val username = getUserName()
        val token = getToken()
        if (server == null || username == null || token == null) return
        withContext(Dispatchers.IO) {
            try {
                httpClient.delete {
                    url {
                        takeFrom(server)
                        path("ocs", "v2.php", "core", "apppassword")
                    }
                    header("OCS-APIREQUEST", "true")
                }
            } catch (e: IOException) {
                Log.w("NextcloudApiHelper", "Error during Nextcloud logout")
            }
        }
        preferences.edit {
            putString("server", null)
            putString("username", null)
            putString("token", null)
            putString("displayname", null)
        }
    }

    val files by lazy {
        FilesApi()
    }

    inner class FilesApi internal constructor() {
        suspend fun search(query: String): List<WebDavFile> {
            val server = getServer() ?: return emptyList()
            val username = getUserName() ?: return emptyList()
            return WebDavApi.search("$server/remote.php/dav/", username, query, httpClient)
        }
    }
}