package dev.rodrigo.hzmonitor.screen

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** App-private user data; never reapplied automatically, and unrelated to per-app Hz profiles. */
data class ScreenSavedData(
    val presets: List<ScreenPreset> = emptyList(),
    val previous: ScreenBackup? = null,
    val recovery: ScreenBackup? = null,
    val recoveryToken: String? = null,
    val recoveryOrigin: ScreenBackup? = null,
)

class ScreenStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "screen-configurations.json"))
    var loadError: String? = null
        private set
    var data: ScreenSavedData = load()
        private set

    @Synchronized fun update(change: (ScreenSavedData) -> ScreenSavedData) {
        check(loadError == null) { requireNotNull(loadError) }
        val next = change(data)
        require(next.presets.size <= 100) { "O limite é de 100 configurações salvas." }
        require(next.presets.map { it.id }.distinct().size == next.presets.size)
        next.presets.forEach(ScreenPreset::validate)
        val json = JSONObject().put("version", 1).put("presets", JSONArray().apply {
            next.presets.forEach { value -> put(JSONObject().put("id", value.id).put("name", value.name)
                .put("legend", value.legend).put("request", ScreenCodec.request(value.request))) }
        }).apply {
            next.previous?.let { put("previous", ScreenCodec.backup(it)) }
            next.recovery?.let { put("recovery", ScreenCodec.backup(it)) }
            put("recoveryToken", next.recoveryToken)
            next.recoveryOrigin?.let { put("recoveryOrigin", ScreenCodec.backup(it)) }
        }
        val output = file.startWrite()
        try {
            output.write(json.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
            data = next
        } catch (error: Exception) {
            file.failWrite(output)
            throw IllegalStateException("Não foi possível salvar. Nenhuma nova configuração foi gravada.", error)
        }
    }

    private fun load(): ScreenSavedData = try {
        val bytes = try { file.readFully() } catch (_: java.io.FileNotFoundException) { null }
        if (bytes == null) ScreenSavedData() else {
            check(bytes.size <= 262_144) { "Arquivo de configurações maior que o esperado." }
            val json = JSONObject(bytes.toString(Charsets.UTF_8))
            check(json.getInt("version") == 1) { "Versão das configurações não reconhecida." }
            val array = json.getJSONArray("presets")
            check(array.length() <= 100)
            val presets = (0 until array.length()).map { index ->
                array.getJSONObject(index).let { ScreenPreset(it.getString("id"), it.getString("name"),
                    it.optString("legend"), ScreenCodec.request(it.getJSONObject("request"))).also(ScreenPreset::validate) }
            }
            check(presets.map { it.id }.distinct().size == presets.size)
            ScreenSavedData(presets, json.optJSONObject("previous")?.let(ScreenCodec::backup),
                json.optJSONObject("recovery")?.let(ScreenCodec::backup),
                json.optString("recoveryToken").takeIf(String::isNotEmpty),
                json.optJSONObject("recoveryOrigin")?.let(ScreenCodec::backup))
        }
    } catch (_: Exception) {
        loadError = "Não foi possível ler as configurações salvas. O arquivo original foi preservado."
        ScreenSavedData()
    }
}
