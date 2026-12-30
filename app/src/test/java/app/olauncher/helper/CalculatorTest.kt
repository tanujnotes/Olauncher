package app.olauncher.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorTest {
    @Test
    fun `drawer examples return just the number for copying`() {
        assertEquals("81", calculate("450 * 0.18"))
        assertEquals("360", calculate("24 × 15"))
        assertEquals("50", calculate("150 ÷ 3"))
        assertEquals("165", calculate("120 + 45"))
        assertEquals("-4", calculate("1 − 5"))
    }

    @Test
    fun `respects precedence signs parentheses and left associativity`() {
        assertEquals("14", calculate("2+3*4"))
        assertEquals("-20", calculate(" -(2 + 3) x 4 = "))
        assertEquals("4", calculate("12/3/2 - -2"))
        assertEquals("7", calculate("9-1-1"))
    }

    @Test
    fun `decimal calculations avoid floating point artifacts`() {
        assertEquals("0.3", calculate(".1 + 0.2"))
        assertEquals("1", calculate("1/3*3"))
        assertEquals("0.3333333333", calculate("1/3"))
        assertEquals("123456789123456.1", calculate("123456789123456+.1"))
        assertEquals("0.0000000000005", calculate("1/2000000000000"))
        assertEquals("0.00000001", calculate("1/100000000"))
        assertEquals("0", calculate("-0.2 + .2"))
    }

    @Test
    fun `a trailing operator preserves the completed calculation until the next number`() {
        for (symbol in "+-−*/×÷xX=") {
            assertEquals("81", calculate("450 * 0.18 $symbol  "))
        }
        assertEquals("5", calculate("2+3*"))
        assertEquals("14", calculate("2+3*4"))
        assertEquals("5", calculate("(2+3)/"))
        assertEquals("3", calculate("2+1."))
        assertEquals("3.5", calculate("2+1.5"))
    }

    @Test
    fun `unrelated invalid and unfinished queries have no result`() {
        for (text in listOf("", "123", "(-2)", "1Password", "!1+2", "2 *", "1+2**", "1/0+", "1/0",
            "3/(2-2)", "1+2)", "(1+2", "1.2.3+4", "3 4+1", "1++1", "3+4a", "1+".repeat(101) + "1")) {
            assertNull(text, calculate(text))
        }
    }

    @Test
    fun `numbers and app names stay eligible for auto launch`() {
        for (text in listOf("1", "2048", "1.5", "1p", "1Password", "X", "C++", "F-Droid", "Phone", "!1+2"))
            assertFalse(text, isCalculationInput(text))
    }

    @Test
    fun `arithmetic input is recognized while typing`() {
        for (text in listOf("-1", "450 * ", "1/0", "(2 + 3) × .5", "2x4="))
            assertTrue(text, isCalculationInput(text))
    }
}
