package com.vibetraining.assistant.gym.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.vibetraining.assistant.data.AppJson
import com.vibetraining.assistant.data.DriveMirror
import com.vibetraining.assistant.data.MirrorResult
import kotlinx.serialization.Serializable
import java.io.File

data class SaveFolderInfo(
    val uriString: String,
    val displayLabel: String
)

data class SessionSaveResult(
    val session: CompletedSession,
    val savedToUserFolder: Boolean,
    val userFolderFileName: String? = null,
    val errorMessage: String? = null
)

/**
 * Gym data lives like the rest of the app: on the phone (the app's own storage, used right away)
 * with a copy in the VibeTrainingAssistant Drive folder:
 *
 *  - gym_settings.json   {updatedAt, settings}
 *  - gym_templates.json  {updatedAt, templates}
 *  - gym_trainings.json  {sessions:[…], deleted:[ids]}
 *
 * The folder picked in the standalone VibeGym app is only read: its files are copied in once, the
 * first time this version runs, and can be copied again from Settings. Nothing there is changed.
 */
class GymRepository(private val context: Context) {

    // The old VibeGym folder pointer (kept so its files can be copied in; never written to).
    private val prefs = context.getSharedPreferences("vibegym_folder_ref", Context.MODE_PRIVATE)
    private val root = File(context.filesDir, "gym")
    private val trainingsDir = File(root, TRAININGS_SUBFOLDER)
    private val settingsFile = File(root, "$SETTINGS_BASE_NAME.json")
    private val templatesFile = File(root, "$TEMPLATES_BASE_NAME.json")
    private val metaFile = File(root, "sync.json")

    companion object {
        private const val KEY_SAVE_FOLDER_URI = "save_folder_tree_uri"
        private const val SETTINGS_BASE_NAME = "vibegym_settings"
        private const val TEMPLATES_BASE_NAME = "vibegym_templates"
        private const val TRAININGS_SUBFOLDER = "trainings"
        private val RESERVED_FILES = setOf("$SETTINGS_BASE_NAME.json", "$TEMPLATES_BASE_NAME.json")

        const val DRIVE_SETTINGS = "gym_settings.json"
        const val DRIVE_TEMPLATES = "gym_templates.json"
        const val DRIVE_TRAININGS = "gym_trainings.json"
    }

    @Serializable
    private data class Meta(
        val settingsAt: Long = 0,
        val templatesAt: Long = 0,
        val deleted: List<String> = emptyList(),
        val importedOldFolder: Boolean = false,
    )

    @Serializable private data class SettingsCopy(val updatedAt: Long = 0, val settings: AppSettings = AppSettings())
    @Serializable private data class TemplatesCopy(val updatedAt: Long = 0, val templates: List<SessionTemplate> = emptyList())
    @Serializable private data class TrainingsCopy(val sessions: List<CompletedSession> = emptyList(), val deleted: List<String> = emptyList())

    init {
        trainingsDir.mkdirs()
        if (!readMeta().importedOldFolder && getSaveFolderInfo() != null) importFromOldFolder()
    }

    private fun readMeta(): Meta = runCatching {
        AppJson.compact.decodeFromString(Meta.serializer(), metaFile.readText())
    }.getOrDefault(Meta())

    private fun writeMeta(m: Meta) = runCatching { metaFile.writeText(AppJson.compact.encodeToString(Meta.serializer(), m)) }

    // --- The old VibeGym folder (read only) ---

    fun getSaveFolderInfo(): SaveFolderInfo? {
        val raw = prefs.getString(KEY_SAVE_FOLDER_URI, null) ?: return null
        val uri = Uri.parse(raw)
        val hasPerm = context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        if (!hasPerm) return null
        val dir = DocumentFile.fromTreeUri(context, uri)
        if (dir == null || !dir.exists() || !dir.isDirectory) return null
        return SaveFolderInfo(uriString = raw, displayLabel = formatTreeUriLabel(uri))
    }

    fun setSaveFolderUri(treeUri: Uri): SaveFolderInfo {
        runCatching { context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefs.edit().putString(KEY_SAVE_FOLDER_URI, treeUri.toString()).apply()
        return SaveFolderInfo(uriString = treeUri.toString(), displayLabel = formatTreeUriLabel(treeUri))
    }

    private fun formatTreeUriLabel(uri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        if (!docId.isNullOrBlank()) {
            val clean = docId.substringAfter("primary:", docId)
            return if (clean.isBlank()) "Internal Storage" else clean
        }
        return DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment ?: "Selected Folder"
    }

    private fun readDoc(doc: DocumentFile): String? = runCatching {
        context.contentResolver.openInputStream(doc.uri)?.use { it.bufferedReader().readText() }
    }.getOrNull()

    /**
     * Copies sessions, templates and settings from the old VibeGym folder. Sessions already here
     * are kept; templates and settings are copied only when this phone has none of its own yet.
     * Returns how many sessions were added.
     */
    fun importFromOldFolder(): Result<Int> = runCatching {
        val info = getSaveFolderInfo() ?: error("Pick the old VibeGym folder first")
        val dir = DocumentFile.fromTreeUri(context, Uri.parse(info.uriString)) ?: error("Can't open that folder")
        val known = loadAllCompletedSessions().map { it.id }.toSet()
        var added = 0
        fun scan(d: DocumentFile, top: Boolean) = d.listFiles().forEach { doc ->
            val name = doc.name ?: return@forEach
            if (!doc.isFile || !name.endsWith(".json", ignoreCase = true)) return@forEach
            if (top && name.lowercase() in RESERVED_FILES) return@forEach
            val raw = readDoc(doc) ?: return@forEach
            val s = runCatching { GymJson.decodeSession(raw) }.getOrNull() ?: return@forEach
            if (s.id in known) return@forEach
            writeSessionFile(s)
            added++
        }
        dir.findFile(TRAININGS_SUBFOLDER)?.takeIf { it.isDirectory }?.let { scan(it, false) }
        scan(dir, true)
        if (!templatesFile.exists()) dir.findFile("$TEMPLATES_BASE_NAME.json")?.let(::readDoc)?.let { raw ->
            runCatching { GymJson.decodeTemplates(raw.replace("\"STRENGTH\"", "\"FULL_BODY\"")) }.getOrNull()
                ?.let { saveTemplates(it) }
        }
        if (!settingsFile.exists()) dir.findFile("$SETTINGS_BASE_NAME.json")?.let(::readDoc)?.let { raw ->
            runCatching { GymJson.decodeSettings(raw.replace("\"BENCH\"", "\"FLAT_BENCH\", \"ADJUSTABLE_BENCH\"")) }.getOrNull()
                ?.let { saveSettings(it) }
        }
        writeMeta(readMeta().copy(importedOldFolder = true))
        added
    }

    // --- Settings ---

    fun loadSettings(): AppSettings = runCatching {
        GymJson.decodeSettings(settingsFile.readText().replace("\"BENCH\"", "\"FLAT_BENCH\", \"ADJUSTABLE_BENCH\""))
    }.getOrElse { AppSettings() }

    fun saveSettings(settings: AppSettings): Result<String> = runCatching {
        settingsFile.writeText(GymJson.encodeSettings(settings))
        writeMeta(readMeta().copy(settingsAt = System.currentTimeMillis()))
        settingsFile.name
    }

    // --- Session templates ---

    fun loadTemplates(): List<SessionTemplate> {
        if (!templatesFile.exists()) return ExerciseCatalog.defaultTemplates()
        return runCatching {
            GymJson.decodeTemplates(templatesFile.readText().replace("\"STRENGTH\"", "\"FULL_BODY\""))
        }.getOrElse { ExerciseCatalog.defaultTemplates() }
    }

    fun saveTemplates(templates: List<SessionTemplate>): Result<String> = runCatching {
        templatesFile.writeText(GymJson.encodeTemplates(templates))
        writeMeta(readMeta().copy(templatesAt = System.currentTimeMillis()))
        templatesFile.name
    }

    fun restoreMissingStarterTemplates(): Result<Pair<List<SessionTemplate>, Int>> {
        val current = loadTemplates()
        val existingIds = current.map { it.id }.toSet()
        val missing = ExerciseCatalog.defaultTemplates().filter { it.id !in existingIds }
        if (missing.isEmpty()) return Result.success(current to 0)
        val merged = current + missing
        return saveTemplates(merged).map { merged to missing.size }
    }

    // --- Completed trainings ---

    fun loadAllCompletedSessions(): List<CompletedSession> =
        (trainingsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: emptyArray())
            .mapNotNull { f ->
                runCatching { GymJson.decodeSession(f.readText()).copy(savedFileName = "$TRAININGS_SUBFOLDER/${f.name}") }.getOrNull()
            }
            .associateBy { it.id }.values
            .sortedByDescending { it.completedAt }

    private fun writeSessionFile(session: CompletedSession): String {
        val base = (session.savedFileName?.substringAfterLast("/") ?: GymFormatters.suggestedJsonFileName(session))
            .removeSuffix(".json")
        val normalized = session.copy(
            totalVolume = GymFormatters.calculateTotalVolume(session.exercises),
            savedFileName = "$TRAININGS_SUBFOLDER/$base.json"
        )
        File(trainingsDir, "$base.json").writeText(GymJson.encodeSession(normalized))
        return "$TRAININGS_SUBFOLDER/$base.json"
    }

    fun saveCompletedSession(session: CompletedSession): SessionSaveResult = runCatching {
        val rel = writeSessionFile(session)
        SessionSaveResult(
            session = session.copy(
                totalVolume = GymFormatters.calculateTotalVolume(session.exercises),
                savedFileName = rel
            ),
            savedToUserFolder = true,
            userFolderFileName = rel
        )
    }.getOrElse { err ->
        SessionSaveResult(session = session, savedToUserFolder = false, errorMessage = err.message ?: "Couldn't save the session")
    }

    fun exportSessionToUri(session: CompletedSession, targetUri: Uri): Result<Unit> = runCatching {
        val jsonText = GymJson.encodeSession(session.copy(totalVolume = GymFormatters.calculateTotalVolume(session.exercises)))
        context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
            out.write(jsonText.toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open destination file for writing")
    }

    fun importSessionFromUri(sourceUri: Uri): Result<CompletedSession> = runCatching {
        val raw = context.contentResolver.openInputStream(sourceUri)?.use { it.bufferedReader().readText() }
            ?: error("Unable to read selected file")
        val saved = saveCompletedSession(GymJson.decodeSession(raw))
        if (!saved.savedToUserFolder) error(saved.errorMessage ?: "Could not save the imported training")
        saved.session
    }

    fun deleteCompletedSession(session: CompletedSession): Result<Boolean> = runCatching {
        var deleted = false
        (trainingsDir.listFiles() ?: emptyArray()).forEach { f ->
            val id = runCatching { GymJson.decodeSession(f.readText()).id }.getOrNull()
            if (id == session.id && f.delete()) deleted = true
        }
        val meta = readMeta()
        writeMeta(meta.copy(deleted = (meta.deleted + session.id).distinct()))
        deleted
    }

    // --- Drive copy ---

    /**
     * Brings in what's newer in Drive, then writes the merged data back to Drive. Each Drive
     * file is written only after it was read: when one can't be read, or its copy can't be
     * understood, it is left as it is and this throws, so the phone's copy never overwrites it.
     * Returns true when something on the phone changed.
     */
    suspend fun syncWithDrive(): Boolean {
        var changed = false
        var meta = readMeta()
        val results = mutableListOf<MirrorResult>()
        var unreadable = false

        results += DriveMirror.sync(context, DRIVE_SETTINGS) { raw ->
            if (raw != null) {
                val remote = runCatching { AppJson.compact.decodeFromString(SettingsCopy.serializer(), raw) }.getOrNull()
                    ?: run { unreadable = true; return@sync null }
                if (remote.updatedAt > meta.settingsAt) {
                    settingsFile.writeText(GymJson.encodeSettings(remote.settings))
                    meta = meta.copy(settingsAt = remote.updatedAt); changed = true
                }
            }
            if (!settingsFile.exists()) null  // nothing of ours to add
            else AppJson.pretty.encodeToString(SettingsCopy.serializer(), SettingsCopy(meta.settingsAt, loadSettings()))
        }
        results += DriveMirror.sync(context, DRIVE_TEMPLATES) { raw ->
            if (raw != null) {
                val remote = runCatching { AppJson.compact.decodeFromString(TemplatesCopy.serializer(), raw) }.getOrNull()
                    ?: run { unreadable = true; return@sync null }
                if (remote.updatedAt > meta.templatesAt && remote.templates.isNotEmpty()) {
                    templatesFile.writeText(GymJson.encodeTemplates(remote.templates))
                    meta = meta.copy(templatesAt = remote.updatedAt); changed = true
                }
            }
            if (!templatesFile.exists()) null
            else AppJson.pretty.encodeToString(TemplatesCopy.serializer(), TemplatesCopy(meta.templatesAt, loadTemplates()))
        }
        results += DriveMirror.sync(context, DRIVE_TRAININGS) { raw ->
            if (raw != null) {
                val remote = runCatching { AppJson.compact.decodeFromString(TrainingsCopy.serializer(), raw) }.getOrNull()
                    ?: run { unreadable = true; return@sync null }
                val deleted = (meta.deleted + remote.deleted).toSet()
                meta = meta.copy(deleted = deleted.toList())
                val known = loadAllCompletedSessions().map { it.id }.toSet()
                remote.sessions.filter { it.id !in known && it.id !in deleted }.forEach { writeSessionFile(it); changed = true }
                loadAllCompletedSessions().filter { it.id in deleted }.forEach { deleteCompletedSession(it); changed = true }
            }
            AppJson.pretty.encodeToString(
                TrainingsCopy.serializer(),
                TrainingsCopy(loadAllCompletedSessions().map { it.copy(savedFileName = null) }, meta.deleted)
            )
        }
        writeMeta(meta)
        if (unreadable) error("a gym file in Google Drive couldn't be read, so it was left as it is")
        results.firstOrNull { it in PROBLEMS }?.let { error(syncProblem(it)) }
        return changed
    }

    /** Writes the phone's gym data to Drive, merged with what Drive holds right then. */
    suspend fun push() {
        syncWithDrive()
    }

    private val PROBLEMS = setOf(MirrorResult.READ_FAILED, MirrorResult.WRITE_FAILED, MirrorResult.KEPT_CHANGING)

    private fun syncProblem(r: MirrorResult): String = when (r) {
        MirrorResult.READ_FAILED -> "Google Drive couldn't be read, so nothing was written there"
        MirrorResult.WRITE_FAILED -> "Google Drive didn't take the copy"
        MirrorResult.KEPT_CHANGING -> "the gym files in Google Drive kept changing; try again"
        else -> "unknown error"
    }
}
