package de.mm20.launcher2.webdav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.xml.parsers.DocumentBuilderFactory

class WebDavApiTest {
    @Test fun bothSearchMethodsPreserveLiteralText() {
        val query = "A & B ]]> <today>"
        fun field(xml: String, name: String) = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder().parse(xml.byteInputStream()).getElementsByTagName(name).item(0).textContent
        val body = WebDavApi.searchBody("A&B", query)
        assertEquals("/files/A&B", field(body, "d:href"))
        assertEquals("%$query%", field(body, "d:literal"))
        assertEquals(query, field(WebDavApi.getSearchRequestBody(query), "oc:pattern"))
    }

    @Test fun prefixesAndWhitespaceDoNotChangeFileIdentityOrType() {
        val xml = """
            <multistatus xmlns="DAV:" xmlns:cloud="http://owncloud.org/ns">
                <response><href>/missing-id</href></response>
                <response><href>/My%20Notes/</href>
                    <propstat><prop><cloud:fileid>5</cloud:fileid>
                        <resourcetype>
                            <collection/>
                        </resourcetype>
                    </prop></propstat>
                </response>
                <response><href>/a</href><cloud:fileid>6</cloud:fileid><displayname>A &amp; B</displayname>
                    <resourcetype> </resourcetype><cloud:size>17</cloud:size></response>
            </multistatus>
        """.trimIndent()
        val files = WebDavApi.parseFiles(xml.byteInputStream())
        assertEquals(listOf("My Notes", "A & B"), files.map { it.name })
        assertTrue(files.first().isDirectory)
        assertEquals("application/octet-stream", files.last().mimeType)
        assertEquals(17L, files.last().size)
    }
}
