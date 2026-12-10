package com.mineskin4d.core.json

sealed interface JsonValue {
  fun toJsonString(pretty: Boolean = true, indent: Int = 0): String
}

data object JsonNull : JsonValue {
  override fun toJsonString(pretty: Boolean, indent: Int): String = "null"
}

data class JsonBool(val value: Boolean) : JsonValue {
  override fun toJsonString(pretty: Boolean, indent: Int): String = if (value) "true" else "false"
}

data class JsonNumber(val value: Double) : JsonValue {
  override fun toJsonString(pretty: Boolean, indent: Int): String {
    val asLong = value.toLong()
    return if (value == asLong.toDouble()) asLong.toString() else value.toString()
  }
}

data class JsonString(val value: String) : JsonValue {
  override fun toJsonString(pretty: Boolean, indent: Int): String = buildString {
    append('"')
    for (ch in value) {
      when (ch) {
        '"' -> append("\\\"")
        '\\' -> append("\\\\")
        '\b' -> append("\\b")
        '\u000C' -> append("\\f")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '\t' -> append("\\t")
        else -> {
          if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
        }
      }
    }
    append('"')
  }
}

data class JsonArray(val items: List<JsonValue>) : JsonValue {
  override fun toJsonString(pretty: Boolean, indent: Int): String {
    if (items.isEmpty()) return "[]"
    if (!pretty) return items.joinToString(prefix = "[", postfix = "]", separator = ",") { it.toJsonString(false, 0) }
    val pad = "  ".repeat(indent + 1)
    val closePad = "  ".repeat(indent)
    return buildString {
      append("[\n")
      items.forEachIndexed { idx, item ->
        append(pad).append(item.toJsonString(true, indent + 1))
        if (idx < items.lastIndex) append(',')
        append('\n')
      }
      append(closePad).append(']')
    }
  }
}

data class JsonObject(val entries: Map<String, JsonValue>) : JsonValue {
  operator fun get(key: String): JsonValue? = entries[key]
  fun optObject(key: String): JsonObject? = entries[key] as? JsonObject
  fun optArray(key: String): JsonArray? = entries[key] as? JsonArray
  fun optString(key: String): String? = (entries[key] as? JsonString)?.value
  fun optDouble(key: String): Double? = (entries[key] as? JsonNumber)?.value
  fun optInt(key: String): Int? = optDouble(key)?.toInt()
  fun optBool(key: String): Boolean? = (entries[key] as? JsonBool)?.value

  override fun toJsonString(pretty: Boolean, indent: Int): String {
    if (entries.isEmpty()) return "{}"
    if (!pretty) {
      return entries.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
        "${JsonString(k).toJsonString(false, 0)}:${v.toJsonString(false, 0)}"
      }
    }
    val pad = "  ".repeat(indent + 1)
    val closePad = "  ".repeat(indent)
    return buildString {
      append("{\n")
      val list = entries.entries.toList()
      list.forEachIndexed { idx, (k, v) ->
        append(pad)
          .append(JsonString(k).toJsonString(false, 0))
          .append(": ")
          .append(v.toJsonString(true, indent + 1))
        if (idx < list.lastIndex) append(',')
        append('\n')
      }
      append(closePad).append('}')
    }
  }
}

object JsonCodec {
  fun parse(input: String): JsonValue {
    val parser = Parser(input)
    val value = parser.parseValue()
    parser.skipWhitespace()
    if (!parser.isEof()) {
      throw IllegalArgumentException("Unexpected trailing JSON content at position ${parser.pos}")
    }
    return value
  }

  private class Parser(private val src: String) {
    var pos: Int = 0

    fun isEof(): Boolean = pos >= src.length

    fun skipWhitespace() {
      while (pos < src.length) {
        val c = src[pos]
        if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
          pos++
        } else if (c == '/' && pos + 1 < src.length && src[pos + 1] == '/') {
          // Support JSONC single-line comments often found in Bedrock samples
          pos += 2
          while (pos < src.length && src[pos] != '\n') pos++
        } else if (c == '/' && pos + 1 < src.length && src[pos + 1] == '*') {
          pos += 2
          while (pos + 1 < src.length && !(src[pos] == '*' && src[pos + 1] == '/')) pos++
          pos = (pos + 2).coerceAtMost(src.length)
        } else {
          break
        }
      }
    }

    fun parseValue(): JsonValue {
      skipWhitespace()
      if (isEof()) throw IllegalArgumentException("Unexpected end of JSON")
      return when (val ch = src[pos]) {
        '{' -> parseObject()
        '[' -> parseArray()
        '"' -> JsonString(parseString())
        't' -> {
          expect("true")
          JsonBool(true)
        }
        'f' -> {
          expect("false")
          JsonBool(false)
        }
        'n' -> {
          expect("null")
          JsonNull
        }
        '-', in '0'..'9' -> parseNumber()
        else -> throw IllegalArgumentException("Unexpected character '$ch' at position $pos")
      }
    }

    private fun expect(token: String) {
      if (!src.startsWith(token, pos)) {
        throw IllegalArgumentException("Expected '$token' at position $pos")
      }
      pos += token.length
    }

    private fun parseObject(): JsonObject {
      pos++ // '{'
      val map = LinkedHashMap<String, JsonValue>()
      skipWhitespace()
      if (pos < src.length && src[pos] == '}') {
        pos++
        return JsonObject(map)
      }
      while (true) {
        skipWhitespace()
        if (pos >= src.length || src[pos] != '"') {
          throw IllegalArgumentException("Expected string key at position $pos")
        }
        val key = parseString()
        skipWhitespace()
        if (pos >= src.length || src[pos] != ':') {
          throw IllegalArgumentException("Expected ':' at position $pos")
        }
        pos++
        val value = parseValue()
        map[key] = value
        skipWhitespace()
        if (pos >= src.length) throw IllegalArgumentException("Unterminated JSON object")
        when (src[pos]) {
          ',' -> {
            pos++
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') {
              pos++
              return JsonObject(map)
            }
          }
          '}' -> {
            pos++
            return JsonObject(map)
          }
          else -> throw IllegalArgumentException("Expected ',' or '}' at position $pos")
        }
      }
    }

    private fun parseArray(): JsonArray {
      pos++ // '['
      val list = ArrayList<JsonValue>()
      skipWhitespace()
      if (pos < src.length && src[pos] == ']') {
        pos++
        return JsonArray(list)
      }
      while (true) {
        list.add(parseValue())
        skipWhitespace()
        if (pos >= src.length) throw IllegalArgumentException("Unterminated JSON array")
        when (src[pos]) {
          ',' -> {
            pos++
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') {
              pos++
              return JsonArray(list)
            }
          }
          ']' -> {
            pos++
            return JsonArray(list)
          }
          else -> throw IllegalArgumentException("Expected ',' or ']' at position $pos")
        }
      }
    }

    private fun parseString(): String {
      pos++ // '"'
      val sb = StringBuilder()
      while (pos < src.length) {
        val ch = src[pos++]
        when (ch) {
          '"' -> return sb.toString()
          '\\' -> {
            if (pos >= src.length) throw IllegalArgumentException("Unterminated escape at $pos")
            when (val esc = src[pos++]) {
              '"' -> sb.append('"')
              '\\' -> sb.append('\\')
              '/' -> sb.append('/')
              'b' -> sb.append('\b')
              'f' -> sb.append('\u000C')
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'u' -> {
                if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape at $pos")
                val hex = src.substring(pos, pos + 4)
                sb.append(hex.toInt(16).toChar())
                pos += 4
              }
              else -> sb.append(esc)
            }
          }
          else -> sb.append(ch)
        }
      }
      throw IllegalArgumentException("Unterminated string")
    }

    private fun parseNumber(): JsonNumber {
      val start = pos
      if (src[pos] == '-') pos++
      while (pos < src.length && src[pos] in '0'..'9') pos++
      if (pos < src.length && src[pos] == '.') {
        pos++
        while (pos < src.length && src[pos] in '0'..'9') pos++
      }
      if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
        pos++
        if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
        while (pos < src.length && src[pos] in '0'..'9') pos++
      }
      val numStr = src.substring(start, pos)
      return JsonNumber(numStr.toDouble())
    }
  }
}

fun jsonObjectOf(vararg pairs: Pair<String, Any?>): JsonObject {
  val map = LinkedHashMap<String, JsonValue>()
  for ((k, v) in pairs) {
    map[k] = toJsonValue(v)
  }
  return JsonObject(map)
}

fun jsonArrayOf(vararg items: Any?): JsonArray = JsonArray(items.map { toJsonValue(it) })

fun toJsonValue(value: Any?): JsonValue =
  when (value) {
    null -> JsonNull
    is JsonValue -> value
    is Boolean -> JsonBool(value)
    is Number -> JsonNumber(value.toDouble())
    is String -> JsonString(value)
    is Iterable<*> -> JsonArray(value.map { toJsonValue(it) })
    is Map<*, *> -> {
      val map = LinkedHashMap<String, JsonValue>()
      for ((k, v) in value) {
        if (k != null) map[k.toString()] = toJsonValue(v)
      }
      JsonObject(map)
    }
    else -> JsonString(value.toString())
  }
