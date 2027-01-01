package app.olauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class TranslationTest {
    private val res = File("src/main/res")
    private val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()

    private fun elements(file: File, tag: String): List<Element> {
        val nodes = parser.parse(file).getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun keys(file: File) = elements(file, "string")
        .filter { it.getAttribute("translatable") != "false" }
        .map {
            val name = it.getAttribute("name")
            assertTrue("Empty $name in $file", it.textContent.isNotBlank())
            name
        }.toSet()

    @Test
    fun `every selectable language has all translatable strings`() {
        val expected = keys(res.resolve("values/strings.xml"))
        val locales = elements(res.resolve("xml/locales_config.xml"), "locale")
        for (locale in locales) {
            val tag = locale.getAttribute("android:name")
            if (tag == "en") continue
            val qualifier = when (tag) {
                "he" -> "iw"
                "id" -> "in"
                else -> tag.replace("-", "-r")
            }
            val actual = keys(res.resolve("values-$qualifier/strings.xml"))
            assertEquals("$tag missing ${expected - actual}, extra ${actual - expected}", expected, actual)
        }
    }
}
