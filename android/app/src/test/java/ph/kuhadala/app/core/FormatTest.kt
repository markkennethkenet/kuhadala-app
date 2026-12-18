package ph.kuhadala.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {
    @Test
    fun `formats centavos as pesos with grouping`() {
        assertEquals("₱0.00", formatPeso(0))
        assertEquals("₱0.05", formatPeso(5))
        assertEquals("₱85.00", formatPeso(8500))
        assertEquals("₱1,234.50", formatPeso(123450))
        assertEquals("₱100,000.00", formatPeso(10_000_000))
        assertEquals("-₱30.00", formatPeso(-3000))
    }

    @Test
    fun `parses typed prices into exact centavos`() {
        assertEquals(8500, parsePesoToCentavos("85"))
        assertEquals(8550, parsePesoToCentavos("85.5"))
        assertEquals(8555, parsePesoToCentavos("85.55"))
        assertEquals(125000, parsePesoToCentavos("1,250.00"))
        assertEquals(12550, parsePesoToCentavos(" ₱125.50 "))
        // 0.1 + 0.2 style floating-point errors must not happen.
        assertEquals(30, parsePesoToCentavos("0.30"))
    }

    @Test
    fun `rejects invalid or non-positive prices`() {
        assertNull(parsePesoToCentavos(""))
        assertNull(parsePesoToCentavos("abc"))
        assertNull(parsePesoToCentavos("0"))
        assertNull(parsePesoToCentavos("0.00"))
        assertNull(parsePesoToCentavos("-5"))
        assertNull(parsePesoToCentavos("12.345"))
        assertNull(parsePesoToCentavos("1e3"))
        assertNull(parsePesoToCentavos("1234567"))
    }

    @Test
    fun `round-trips centavos through the editable form`() {
        for (c in listOf(1, 99, 100, 8550, 12000, 10_000_000)) {
            assertEquals(c, parsePesoToCentavos(centavosToInput(c)))
        }
        assertEquals("85.50", centavosToInput(8550))
    }

    @Test
    fun `accepts Philippine mobile numbers in common formats`() {
        assertTrue(isValidPhMobile("09171234567"))
        assertTrue(isValidPhMobile("0917 123 4567"))
        assertTrue(isValidPhMobile("0917-123-4567"))
        assertTrue(isValidPhMobile("+639171234567"))
        assertTrue(isValidPhMobile("639171234567"))
        assertFalse(isValidPhMobile("9171234567"))
        assertFalse(isValidPhMobile("0817123456"))
        assertFalse(isValidPhMobile("091712345678"))
        assertFalse(isValidPhMobile(""))
    }

    @Test
    fun `validates email shape`() {
        assertTrue(isValidEmail("juan@example.com"))
        assertTrue(isValidEmail("  juan@example.com "))
        assertFalse(isValidEmail("juan@"))
        assertFalse(isValidEmail("juan example.com"))
    }
}
