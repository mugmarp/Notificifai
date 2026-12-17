package com.notifvault.app

import com.notifvault.app.util.PinHasher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PinHasherTest {

    @Test
    fun `hash produces unique salted digests and verifies matching pin`() {
        val first = PinHasher.hash("2468")
        val second = PinHasher.hash("2468")

        assertNotEquals(first, second)
        assertTrue(PinHasher.verify("2468", first))
        assertTrue(PinHasher.verify("2468", second))
        assertFalse(PinHasher.verify("1357", first))
    }

    @Test
    fun `verify rejects malformed stored hashes safely`() {
        assertFalse(PinHasher.verify("1234", ""))
        assertFalse(PinHasher.verify("1234", "missing-separator"))
        assertFalse(PinHasher.verify("1234", "not:valid:base64"))
        assertFalse(PinHasher.verify("1234", "!!!:???"))
    }
}
