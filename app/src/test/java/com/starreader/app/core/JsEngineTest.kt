package com.starreader.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsEngineTest {

    @Test
    fun bridgeFunctionsAndJavaPackageFallback() {
        val store = mutableMapOf<String, String>()
        val out = JsEngine.eval(
            """
            java.put("headers", JSON.stringify({"headers":{"a":"b"}}));
            var h = java.get("headers");
            var s = java.md5Encode("abc");
            var hasUtil = java.util.ArrayList ? 1 : 0;
            h + "|" + s + "|" + hasUtil;
            """.trimIndent(),
            emptyMap(),
            store,
        )
        val text = JsEngine.asString(out)
        assertTrue(text, text.contains("{\"headers\":{\"a\":\"b\"}}"))
        assertTrue(text, text.contains("900150983cd24fb0d6963f7d28e17f72"))
        assertTrue(text, text.endsWith("|1"))
        assertEquals("{\"headers\":{\"a\":\"b\"}}", store["headers"])
    }

    @Test
    fun jsonResultBinding() {
        val out = JsEngine.eval(
            "var result = JSON.parse(resultJson); result.data.books.length + ':' + result.data.books[0].title",
            mapOf("resultJson" to "{\"data\":{\"books\":[{\"title\":\"T1\"}]}}"),
            mutableMapOf(),
        )
        assertEquals("1:T1", JsEngine.asString(out))
    }

    @Test
    fun javaImporterWithBase64() {
        val out = JsEngine.eval(
            """
            var javaImport = new JavaImporter();
            javaImport.importPackage(Packages.java.lang, Packages.java.util);
            with(javaImport) {
                Base64.getDecoder().decode("aGVsbG8=").length;
            }
            """.trimIndent(),
            emptyMap(),
            mutableMapOf(),
        )
        assertEquals("5", JsEngine.asString(out))
    }

    @Test
    fun arrayResultConversion() {
        val out = JsEngine.eval("['a', 'b', 'c']", emptyMap(), mutableMapOf())
        assertTrue(out is List<*>)
        assertEquals(listOf("a", "b", "c"), out)
    }
}
