package com.starreader.app.core

import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.ImporterTopLevel
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.NativeJSON
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.WrapFactory
import org.mozilla.javascript.Wrapper
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

/**
 * Rhino 执行环境：为 Legado 书源中的 `@js:` / `<js>` / `jsLib` 提供脚本能力，
 * 并注入 `java` 桥接对象（ajax / md5Encode / put / get / getVariable 等）。
 */
object JsEngine {

    private val factory = object : ContextFactory() {
        override fun makeContext(): Context {
            val cx = super.makeContext()
            cx.optimizationLevel = -1
            cx.languageVersion = Context.VERSION_ES6
            cx.wrapFactory = WrapFactory().apply { isJavaPrimitiveWrap = false }
            return cx
        }
    }

    fun eval(
        code: String,
        bindings: Map<String, Any?>,
        store: MutableMap<String, String>,
        jsLib: String = "",
    ): Any? {
        val cx = factory.enterContext()
        try {
            val scope = ImporterTopLevel(cx)
            val originalJava = ScriptableObject.getProperty(scope, "java")
            val bridge = Bridge(cx, scope, store)
            bridge.setParentScope(scope)
            if (originalJava is Scriptable) bridge.setPrototype(originalJava)
            ScriptableObject.putProperty(scope, "java", bridge)
            ScriptableObject.putProperty(scope, "source", bridge)
            for ((key, value) in bindings) {
                val js = when (value) {
                    null -> null
                    is String, is Number, is Boolean -> value
                    else -> Context.javaToJS(value, scope)
                }
                ScriptableObject.putProperty(scope, key, js)
            }
            // 容错：剥离调用方可能传入的 @js: / <js> 规则包裹，避免非法字符导致语法错误
            var clean = code.trim()
            if (clean.startsWith("@js:")) clean = clean.removePrefix("@js:").trim()
            if (clean.startsWith("<js>")) {
                val end = clean.lastIndexOf("</js>")
                clean = if (end > 4) clean.substring(4, end).trim() else clean.removePrefix("<js>").trim()
            }
            val script = if (jsLib.isBlank()) clean else "$jsLib\n$clean"
            val result = cx.evaluateString(scope, script, "starreader", 1, null)
            return convert(cx, scope, result)
        } finally {
            Context.exit()
        }
    }

    fun asString(value: Any?): String = when (val v = value) {
        null -> ""
        is String -> v
        is Double -> if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
        is Number, is Boolean -> v.toString()
        is List<*> -> v.joinToString("") { asString(it) }
        else -> v.toString()
    }

    private fun convert(cx: Context, scope: Scriptable, value: Any?): Any? = when (value) {
        null, is Undefined -> null
        is Wrapper -> convert(cx, scope, value.unwrap())
        is NativeArray -> (0 until value.length.toInt()).map { index -> convert(cx, scope, value.get(index, value)) }
        is NativeObject -> {
            val text = runCatching { NativeJSON.stringify(cx, scope, value, null, null) }.getOrNull()
            if (text == null || text is Undefined) null else text.toString()
        }
        is CharSequence -> value.toString()
        is Number, is Boolean -> value
        else -> value.toString()
    }

    private fun argText(args: Array<Any?>, index: Int): String {
        val value = args.getOrNull(index) ?: return ""
        return when (value) {
            null, is Undefined -> ""
            is CharSequence -> value.toString()
            else -> Context.toString(value)
        }
    }

    private fun argBytes(args: Array<Any?>, index: Int): ByteArray {
        val value = args.getOrNull(index) ?: return ByteArray(0)
        return runCatching { Context.jsToJava(value, ByteArray::class.java) as? ByteArray }
            .getOrNull() ?: ByteArray(0)
    }

    private fun md5(text: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    private class Bridge(
        private val cx: Context,
        private val scope: Scriptable,
        private val store: MutableMap<String, String>,
    ) : ScriptableObject() {

        init {
            define("ajax") { args -> ajax(args) }
            define("ajaxAll") { args -> ajax(args) }
            define("put") { args ->
                val key = argText(args, 0)
                val value = argText(args, 1)
                if (key.isNotBlank()) store[key] = value
                value
            }
            define("get") { args -> store[argText(args, 0)] ?: "" }
            // 原项目 BaseSource.getVariable()：优先返回发现页传入的临时变量（分类 args）
            define("getVariable") { args ->
                store["__temporaryVariable"]?.takeIf { it.isNotBlank() }
                    ?: store["__sourceVariable"] ?: ""
            }
            define("putVariable") { args ->
                val value = argText(args, 0)
                store["__sourceVariable"] = value
                value
            }
            define("setVariable") { args -> argText(args, 0).also { store["__sourceVariable"] = it } }
            define("md5Encode") { args -> md5(argText(args, 0)) }
            define("md5Encode16") { args -> md5(argText(args, 0)).substring(8, 24) }
            define("sha256Encode") { args ->
                val digest = MessageDigest.getInstance("SHA-256").digest(argText(args, 0).toByteArray(Charsets.UTF_8))
                digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
            }
            define("base64Encode") { args ->
                Base64.getEncoder().encodeToString(argText(args, 0).toByteArray(Charsets.UTF_8))
            }
            define("base64Decode") { args ->
                runCatching { String(Base64.getDecoder().decode(argText(args, 0)), Charsets.UTF_8) }.getOrDefault("")
            }
            define("base64DecodeToByteArray") { args ->
                val bytes = runCatching { Base64.getDecoder().decode(argText(args, 0)) }.getOrDefault(ByteArray(0))
                Context.javaToJS(bytes, scope)
            }
            define("base64EncodeToString") { args ->
                Base64.getEncoder().encodeToString(argBytes(args, 0))
            }
            define("hexDecodeToByteArray") { args ->
                val hex = argText(args, 0).trim()
                val bytes = runCatching {
                    ByteArray(hex.length / 2) { index -> hex.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
                }.getOrDefault(ByteArray(0))
                Context.javaToJS(bytes, scope)
            }
            define("strToBytes") { args ->
                Context.javaToJS(argText(args, 0).toByteArray(Charsets.UTF_8), scope)
            }
            define("bytesToStr") { args -> String(argBytes(args, 0), Charsets.UTF_8) }
            define("urlEncode") { args ->
                runCatching { URLEncoder.encode(argText(args, 0), "UTF-8") }.getOrDefault(argText(args, 0))
            }
            define("timeFormat") { args ->
                val time = argText(args, 0).toLongOrNull() ?: 0L
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(time))
            }
            define("getString") { args -> resolvePath(argText(args, 0)) }
            define("htmlFormat") { args -> argText(args, 0) }
            define("log") { args -> argText(args, 0) }
            define("toast") { args -> argText(args, 0) }
            define("getCookie") { args -> store["__cookie"] ?: "" }
            // 原项目 BaseSource 登录态接口；无登录 UI 时返回空串
            define("getLoginInfo") { args -> "" }
            define("getLoginHeader") { args -> "" }
        }

        override fun getClassName(): String = "JavaBridge"

        private fun define(name: String, body: (Array<Any?>) -> Any?) {
            val function = object : BaseFunction() {
                override fun call(cx: Context, scope: Scriptable, thisObj: Scriptable?, args: Array<Any?>): Any? =
                    body(args)

                override fun getFunctionName(): String = name
            }
            function.setParentScope(scope)
            put(name, this, function)
        }

        private fun resolvePath(path: String): String {
            val result = ScriptableObject.getProperty(scope, "result") ?: return ""
            val text = when (result) {
                is Wrapper -> asString(result.unwrap())
                else -> asString(result)
            }
            if (path.isBlank()) return text
            val element = runCatching {
                var current = kotlinx.serialization.json.Json.parseToJsonElement(text)
                for (segment in path.trim().trimStart('$', '.').split('.')) {
                    val key = segment.substringBefore('[')
                    if (key.isNotBlank()) {
                        current = (current as? kotlinx.serialization.json.JsonObject)?.get(key)
                            ?: return@runCatching null
                    }
                    val index = Regex("\\[(\\d+)\\]").find(segment)?.groupValues?.get(1)?.toIntOrNull()
                    if (index != null) {
                        current = (current as? kotlinx.serialization.json.JsonArray)?.getOrNull(index)
                            ?: return@runCatching null
                    }
                }
                current
            }.getOrNull()
            return when (element) {
                null -> ""
                is kotlinx.serialization.json.JsonPrimitive -> element.content
                else -> element.toString()
            }
        }

        private fun ajax(args: Array<Any?>): Any? {
            val raw = argText(args, 0)
            if (raw.isBlank()) return ""
            return runCatching { SourceEngine.blockingRequest(raw, store) }
                .getOrElse { error ->
                    store["__lastAjaxError"] = "${error.message ?: "ajax failed"} · ${raw.substringBefore(",")}"
                    ""
                }
        }
    }
}
