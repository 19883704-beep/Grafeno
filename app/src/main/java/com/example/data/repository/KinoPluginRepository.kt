package com.example.data.repository

import android.util.Log
import com.example.data.local.KinoPluginEntity
import com.example.data.local.LumaCineDao
import com.example.sandbox.plugins.KinoPluginAddressParser
import com.example.sandbox.plugins.KinoPluginListing
import com.example.sandbox.plugins.KinoPluginListingSource
import com.example.sandbox.plugins.KinoPluginManifest
import com.example.sandbox.plugins.KinoPluginManifestParser
import com.example.sandbox.plugins.KinoPluginNetwork
import com.example.sandbox.plugins.KinoPluginSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.encodeToString

data class InstalledKinoPlugin(
    val manifest: KinoPluginManifest,
    val address: String,
    val entryCode: String,
    val approvedHosts: Set<String>,
    val settings: Map<String, String>,
    val enabled: Boolean,
    val installedAtMs: Long,
)

data class KinoPluginInstallPreview(
    val source: KinoPluginSource,
    val manifest: KinoPluginManifest,
    val entryCode: String,
)

class KinoPluginRepository(
    private val dao: LumaCineDao,
    private val network: KinoPluginNetwork = KinoPluginNetwork(),
) {
    val installedPlugins: Flow<List<InstalledKinoPlugin>> =
        dao.observeKinoPlugins().map { plugins -> plugins.map(::toInstalledPlugin) }

    suspend fun getStoreListings(source: KinoPluginListingSource): List<KinoPluginListing> {
        val (url, rootKey) = when (source) {
            KinoPluginListingSource.KINO ->
                "https://raw.githubusercontent.com/kinotvapp/kino-plugins/main/catalog.json" to "plugins"
            KinoPluginListingSource.COMMUNITY ->
                "https://raw.githubusercontent.com/kinotvapp/kino-plugins/main/index.json" to "entries"
        }
        val content = network.getText(
            url = url,
            allowedHosts = listOf("raw.githubusercontent.com"),
            maxBytes = STORE_INDEX_MAX_BYTES,
        )
        val root = parseObject(content, "El índice de plugins no tiene un formato válido.")
        val entries = root[rootKey] as? JsonArray
            ?: throw IllegalArgumentException("El índice de plugins no contiene una lista de entradas.")
        return entries.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val categories = obj.stringArray("categories")
            val tags = obj.stringArray("tags")
            if ("movies" !in categories && "anime" !in categories &&
                tags.none {
                    it.equals("movies", true) || it.contains("película", true) ||
                        it.equals("anime", true)
                }
            ) {
                return@mapNotNull null
            }
            if (obj.stringArray("requires").isNotEmpty()) return@mapNotNull null

            val address = obj.string("address")
                ?: obj.string("repo")
                ?: return@mapNotNull null
            val normalizedAddress = try {
                KinoPluginAddressParser.parse(address).address
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Omitiendo entrada con dirección inválida en $url", e)
                return@mapNotNull null
            }
            val id = obj.string("id") ?: normalizedAddress.substringBefore('@')
            val name = obj.string("name") ?: return@mapNotNull null
            val icon = obj.string("icon")
            val safeIcon = icon?.let { candidate ->
                try {
                    KinoPluginAddressParser.requirePublicHttpsUri(candidate)
                    candidate
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "Ignorando icono no público para $id", e)
                    null
                }
            }
            KinoPluginListing(
                id = id,
                address = normalizedAddress,
                name = name.take(80),
                description = obj.string("description").orEmpty().take(300),
                author = obj.string("author")?.take(100),
                iconUrl = safeIcon,
                version = obj.string("version"),
                source = source,
            )
        }.distinctBy(KinoPluginListing::id)
    }

    suspend fun prepareInstall(input: String): KinoPluginInstallPreview {
        val source = KinoPluginAddressParser.parse(input)
        val manifestHost = KinoPluginAddressParser.requirePublicHttpsUri(source.manifestUrl).host
            ?: error("No se pudo determinar el host del manifiesto.")
        val manifestJson = network.getText(
            url = source.manifestUrl,
            allowedHosts = listOf(manifestHost),
            maxBytes = MANIFEST_MAX_BYTES,
        )
        val manifest = KinoPluginManifestParser.parse(
            rawJson = manifestJson,
            manifestUrl = source.manifestUrl,
        )
        val entry = network.getText(
            url = manifest.entryUrl,
            allowedHosts = listOf(manifestHost),
            maxBytes = ENTRY_MAX_BYTES,
        )
        validateEntry(manifest, entry)
        return KinoPluginInstallPreview(source, manifest, entry)
    }

    suspend fun install(
        preview: KinoPluginInstallPreview,
        approvedHosts: Set<String>,
    ) {
        require(approvedHosts.isNotEmpty()) { "Aprueba al menos un host antes de instalar el plugin." }
        require(approvedHosts.all { approved ->
            preview.manifest.hosts.any { declared -> declared.equals(approved, ignoreCase = true) }
        }) {
            "El plugin no declaró uno de los hosts aprobados."
        }
        val existing = dao.getKinoPlugin(preview.manifest.id)
        if (existing != null && existing.address != preview.source.address) {
            throw IllegalArgumentException("Ya existe un plugin instalado con ese id desde otra dirección.")
        }
        dao.upsertKinoPlugin(
            KinoPluginEntity(
                id = preview.manifest.id,
                address = preview.source.address,
                manifestUrl = preview.manifest.manifestUrl,
                manifestJson = preview.manifest.rawJson,
                entryCode = preview.entryCode,
                approvedHostsJson = Json.encodeToString(approvedHosts.sorted()),
                settingsJson = existing?.settingsJson ?: Json.encodeToString(
                    preview.manifest.settings.mapNotNull { setting ->
                        setting.defaultValue?.let { setting.key to it }
                    }.toMap(),
                ),
                enabled = true,
                installedAtMs = existing?.installedAtMs ?: System.currentTimeMillis(),
            ),
        )
    }

    suspend fun remove(pluginId: String) {
        dao.deleteKinoPlugin(pluginId)
    }

    suspend fun setEnabled(pluginId: String, enabled: Boolean) {
        require(dao.getKinoPlugin(pluginId) != null) { "El plugin ya no está instalado." }
        dao.setKinoPluginEnabled(pluginId, enabled)
    }

    suspend fun setSettings(pluginId: String, settings: Map<String, String>) {
        val plugin = dao.getKinoPlugin(pluginId)
            ?: throw IllegalArgumentException("El plugin ya no está instalado.")
        val manifest = KinoPluginManifestParser.parse(plugin.manifestJson, plugin.manifestUrl)
        val allowedKeys = manifest.settings.map { it.key }.toSet()
        require(settings.keys.all { it in allowedKeys }) {
            "Se intentó guardar un ajuste que el plugin no declaró."
        }
        val settingsByKey = manifest.settings.associateBy { it.key }
        require(settings.all { (key, value) ->
            val setting = settingsByKey.getValue(key)
            setting.type != "select" || setting.options.any { it.value == value }
        }) {
            "Un ajuste de selección no coincide con las opciones declaradas por el plugin."
        }
        require(settings.values.all { it.length <= 4_096 }) {
            "Un ajuste del plugin supera el límite permitido."
        }
        dao.upsertKinoPlugin(plugin.copy(settingsJson = Json.encodeToString(settings)))
    }

    suspend fun getInstalled(pluginId: String): InstalledKinoPlugin? =
        dao.getKinoPlugin(pluginId)?.let(::toInstalledPlugin)

    private fun toInstalledPlugin(entity: KinoPluginEntity): InstalledKinoPlugin {
        val manifest = KinoPluginManifestParser.parse(
            rawJson = entity.manifestJson,
            manifestUrl = entity.manifestUrl,
        )
        val approvedHosts = try {
            Json.decodeFromString<List<String>>(entity.approvedHostsJson).toSet()
        } catch (e: Exception) {
            throw IllegalStateException("No se pudieron leer los permisos guardados del plugin ${entity.id}.", e)
        }
        val settings = try {
            Json.decodeFromString<Map<String, String>>(entity.settingsJson)
        } catch (e: Exception) {
            throw IllegalStateException("No se pudieron leer los ajustes guardados del plugin ${entity.id}.", e)
        }
        val allowedSettingKeys = manifest.settings.map { it.key }.toSet()
        require(settings.keys.all { it in allowedSettingKeys }) {
            "Los ajustes guardados del plugin ${entity.id} ya no coinciden con su manifiesto."
        }
        require(approvedHosts.all { approved ->
            manifest.hosts.any { it.equals(approved, ignoreCase = true) }
        }) {
            "Los permisos guardados del plugin ${entity.id} ya no coinciden con su manifiesto."
        }
        return InstalledKinoPlugin(
            manifest = manifest,
            address = entity.address,
            entryCode = entity.entryCode,
            approvedHosts = approvedHosts,
            settings = settings,
            enabled = entity.enabled,
            installedAtMs = entity.installedAtMs,
        )
    }

    private fun validateEntry(manifest: KinoPluginManifest, code: String) {
        require(code.toByteArray(Charsets.UTF_8).size <= ENTRY_MAX_BYTES) {
            "El archivo del plugin supera el límite de 1 MB."
        }
        require(!IMPORT_STATEMENT.containsMatchIn(code)) {
            "El archivo del plugin no puede importar módulos externos."
        }
        manifest.capabilities.filter { it in REQUIRED_EXPORT_CAPABILITIES }.forEach { capability ->
            require(EXPORT_FUNCTION(capability).containsMatchIn(code)) {
                "El plugin declara '$capability' pero no exporta esa función."
            }
        }
    }

    private fun parseObject(content: String, errorMessage: String): JsonObject =
        try {
            Json.parseToJsonElement(content).jsonObject
        } catch (e: Exception) {
            throw IllegalArgumentException(errorMessage, e)
        }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.stringArray(key: String): List<String> {
        val array = this[key] as? JsonArray ?: return emptyList()
        return array.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    }

    private companion object {
        const val TAG = "KinoPluginRepository"
        const val STORE_INDEX_MAX_BYTES = 2 * 1024 * 1024
        const val MANIFEST_MAX_BYTES = 16 * 1024
        const val ENTRY_MAX_BYTES = 1024 * 1024
        val REQUIRED_EXPORT_CAPABILITIES = setOf("search", "home", "episodes", "resolve")
        val IMPORT_STATEMENT = Regex("(?m)^\\s*import\\s")
        val EXPORT_FUNCTION = { name: String ->
            Regex("\\bexport\\s+(?:async\\s+)?function\\s+$name\\s*\\(")
        }
    }
}
