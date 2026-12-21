package de.mm20.launcher2.sdk.permissions

import androidx.datastore.core.CorruptionException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

class PermissionsSerializerTest {
    @Test fun grantsSurviveRoundTripAndDefaultToEmpty() = runBlocking {
        val permissions = PermissionData(setOf("launcher.one", "launcher.two"))
        val bytes = ByteArrayOutputStream()
        PermissionsSerializer.writeTo(permissions, bytes)
        assertEquals(permissions, PermissionsSerializer.readFrom(bytes.toByteArray().inputStream()))
        assertEquals(emptySet<String>(), PermissionsSerializer.defaultValue.granted)
    }

    @Test fun transientReadFailureDoesNotResetGrants() {
        val failure = IOException("busy")
        val stream = object : InputStream() {
            override fun read(): Int = throw failure
        }
        assertSame(failure, assertThrows(IOException::class.java) {
            runBlocking { PermissionsSerializer.readFrom(stream) }
        })
        assertThrows(CorruptionException::class.java) {
            runBlocking { PermissionsSerializer.readFrom("{".byteInputStream()) }
        }
    }
}
