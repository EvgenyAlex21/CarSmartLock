package org.json

class JSONObject {
    private val values = mutableMapOf<String, Any?>()
    constructor()
    constructor(raw: String)
    constructor(data: Map<String, Any?>) { values.putAll(data) }
    fun put(key: String, value: Any?): JSONObject { values[key] = value; return this }
    fun opt(key: String): Any? = values[key]
    fun optString(key: String): String = opt(key)?.toString() ?: ""
    fun optJSONObject(key: String): JSONObject? = opt(key) as? JSONObject
    fun optJSONArray(key: String): JSONArray? = opt(key) as? JSONArray
    fun keys(): MutableIterator<String> = values.keys.toMutableList().iterator()
    fun names(): JSONArray = JSONArray(values.keys.toList())
    override fun toString(): String = values.toString()
    companion object { val NULL: Any = NullValue }
    private object NullValue
}

class JSONArray(private val values: List<Any?> = emptyList()) {
    fun length(): Int = values.size
    fun optJSONObject(index: Int): JSONObject? = values.getOrNull(index) as? JSONObject
    fun opt(index: Int): Any? = values.getOrNull(index)
    fun optString(index: Int): String = values.getOrNull(index)?.toString() ?: ""
}
