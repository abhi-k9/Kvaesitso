package de.mm20.launcher2.webdav

import de.mm20.launcher2.ktx.decodeUrl
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.takeFrom
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource
import java.io.StringReader

/**
 * Shared file search for the Nextcloud and ownCloud clients. The caller supplies an
 * authenticated client and its user’s file root. DAV properties supply file identity and
 * display metadata.
 */
object WebDavApi {
    suspend fun search(
        webDavUrl: String,
        username: String,
        query: String,
        client: HttpClient
    ): List<WebDavFile> {
        return execute(client) {
            method = HttpMethod("SEARCH")
            url(webDavUrl)
            setBody(searchBody(username, query))
        }
    }

    internal fun searchBody(username: String, query: String) = """
            <?xml version="1.0" encoding="UTF-8"?>
             <d:searchrequest xmlns:d="DAV:" xmlns:oc="http://owncloud.org/ns">
                 <d:basicsearch>
                     <d:select>
                         <d:prop>
                             <oc:fileid/>
                             <d:displayname/>
                             <d:getcontenttype/>
                             <d:resourcetype/>
                             <oc:size/>
                             <oc:owner-display-name/>
                         </d:prop>
                     </d:select>
                     <d:from>
                         <d:scope>
                             <d:href>/files/${xmlText(username)}</d:href>
                             <d:depth>infinity</d:depth>
                         </d:scope>
                     </d:from>
                     <d:where>
                         <d:like>
                             <d:prop>
                                 <d:displayname/>
                             </d:prop>
                             <d:literal>%${xmlText(query)}%</d:literal>
                         </d:like>
                     </d:where>
                     <d:orderby/>
                </d:basicsearch>
            </d:searchrequest>
        """.trimIndent()

    fun getSearchRequestBody(query: String): String {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <oc:search-files
                xmlns:a="DAV:"
                xmlns:oc="http://owncloud.org/ns">
                <a:prop>
                    <oc:fileid/>
                    <a:displayname/>
                    <a:getcontenttype/>
                    <a:resourcetype/>
                    <oc:size/>
                    <oc:owner-display-name/>
                </a:prop>
                <oc:search>
                    <oc:pattern>${xmlText(query)}</oc:pattern>
                    <oc:limit>20</oc:limit>
                </oc:search>
            </oc:search-files>
        """.trimIndent()
    }

    suspend fun searchReport(
        webDavUrl: String,
        username: String,
        query: String,
        client: HttpClient
    ): List<WebDavFile> {
        return execute(client) {
            method = HttpMethod("REPORT")
            url {
                takeFrom(webDavUrl)
                appendPathSegments("files", username)
            }
            setBody(getSearchRequestBody(query))
        }
    }

    private fun xmlText(value: String) =
        value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private suspend fun execute(
        client: HttpClient,
        request: HttpRequestBuilder.() -> Unit,
    ): List<WebDavFile> = withContext(Dispatchers.IO) {
        try {
            val response = client.request {
                request()
                contentType(ContentType.Text.Xml)
            }
            if (!response.status.isSuccess()) return@withContext emptyList()
            response.bodyAsChannel().toInputStream().use(::parseFiles)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A failed search must not log server addresses, filenames or account details.
            emptyList()
        }
    }

    internal fun parseFiles(input: InputStream): List<WebDavFile> {
        val builder = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
        }.newDocumentBuilder()
        builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
        val document = builder.parse(input)
        val responses = document.getElementsByTagNameNS(Dav, "response")
        return buildList {
            for (i in 0 until responses.length) {
                val response = responses.item(i) as? Element ?: continue
                val href = response.text(Dav, "href") ?: continue
                val id = response.text(Cloud, "fileid")?.toLongOrNull() ?: continue
                val name = response.text(Dav, "displayname")
                    ?: href.trimEnd('/').substringAfterLast("/").decodeUrl("utf8")
                    ?: continue
                val directory = response.getElementsByTagNameNS(Dav, "collection").length > 0
                add(WebDavFile(
                    id = id,
                    name = name,
                    url = href,
                    isDirectory = directory,
                    mimeType = response.text(Dav, "getcontenttype")
                        ?: if (directory) "inode/directory" else "application/octet-stream",
                    size = response.text(Cloud, "size")?.toLongOrNull() ?: 0L,
                    owner = response.text(Cloud, "owner-display-name"),
                ))
            }
        }
    }

    private fun Element.text(namespace: String, name: String) =
        getElementsByTagNameNS(namespace, name).item(0)?.textContent?.takeIf(String::isNotEmpty)

    private const val Dav = "DAV:"
    private const val Cloud = "http://owncloud.org/ns"
}
