package dev.rodrigo.hzmonitor.screen

import org.json.JSONObject

/** Private, bounded IPC/storage format. No free-form command text crosses the binder. */
object ScreenCodec {
    private fun size(value: ScreenSize) = JSONObject().put("w", value.width).put("h", value.height)
    private fun size(value: JSONObject) = ScreenSize(value.getInt("w"), value.getInt("h"))
    fun request(value: ScreenRequest) = JSONObject().apply {
        value.size?.let { put("size", size(it)) }
        value.density?.let { put("density", it) }
        put("resetSize", value.resetSize); put("resetDensity", value.resetDensity)
    }
    fun request(value: JSONObject) = ScreenRequest(
        value.optJSONObject("size")?.let(::size),
        if (value.has("density")) value.getInt("density") else null,
        value.optBoolean("resetSize"), value.optBoolean("resetDensity"),
    )
    fun snapshot(value: ScreenSnapshot) = JSONObject().apply {
        put("defaultSize", size(value.defaultSize)); put("defaultDensity", value.defaultDensity)
        value.overrideSize?.let { put("overrideSize", size(it)) }
        value.overrideDensity?.let { put("overrideDensity", it) }
    }
    fun snapshot(value: JSONObject) = ScreenSnapshot(size(value.getJSONObject("defaultSize")),
        value.optJSONObject("overrideSize")?.let(::size), value.getInt("defaultDensity"),
        if (value.has("overrideDensity")) value.getInt("overrideDensity") else null)
    fun backup(value: ScreenBackup) = JSONObject().put("before", snapshot(value.before))
        .put("sizeChanged", value.sizeChanged).put("densityChanged", value.densityChanged)
    fun backup(value: JSONObject) = ScreenBackup(snapshot(value.getJSONObject("before")),
        value.getBoolean("sizeChanged"), value.getBoolean("densityChanged"))
    fun session(value: ScreenSession): String = JSONObject().apply {
        put("phase", value.phase.name); put("token", value.token); put("deadline", value.deadline)
        value.snapshot?.let { put("snapshot", snapshot(it)) }
        value.backup?.let { put("backup", backup(it)) }
        put("message", value.message)
    }.toString()
    fun session(value: String): ScreenSession = JSONObject(value).let {
        ScreenSession(ScreenPhase.valueOf(it.getString("phase")),
            it.optString("token").takeIf(String::isNotEmpty), it.optLong("deadline"),
            it.optJSONObject("snapshot")?.let(::snapshot), it.optJSONObject("backup")?.let(::backup),
            it.optString("message").takeIf(String::isNotEmpty))
    }
}
