package com.vibetraining.assistant.gym.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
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
 * Folder-first repository: ALL user data (settings, session templates, and completed workout logs)
 * is stored strictly as JSON files inside the user-selected SAF folder. Nothing is stored in the
 * app's internal filesDir.
 */
class GymRepository(private val context: Context) {

    // Stores only the persisted SAF folder URI pointer (no workout, template, or settings data).
    private val prefs = context.getSharedPreferences("vibegym_folder_ref", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_SAVE_FOLDER_URI = "save_folder_tree_uri"
        private const val SETTINGS_BASE_NAME = "vibegym_settings"
        private const val TEMPLATES_BASE_NAME = "vibegym_templates"
        private const val TRAININGS_SUBFOLDER = "trainings"
        private val RESERVED_FILES = setOf(
            "$SETTINGS_BASE_NAME.json",
            "$TEMPLATES_BASE_NAME.json"
        )
    }

    init {
        purgeLegacyInternalAppFiles()
    }

    /**
     * In the standalone VibeGym app this deleted leftover internal files from older versions.
     * Inside Vibe Training there are no such files, and the internal folder is shared with the
     * other sections, so this now does nothing.
     */
    fun purgeLegacyInternalAppFiles() = Unit

    // --- User-Selected Storage Folder (Storage Access Framework) ---

    fun getSaveFolderInfo(): SaveFolderInfo? {
        val raw = prefs.getString(KEY_SAVE_FOLDER_URI, null) ?: return null
        val uri = Uri.parse(raw)
        val hasPerm = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isWritePermission
        }
        if (!hasPerm) return null
        val dir = DocumentFile.fromTreeUri(context, uri)
        if (dir == null || !dir.exists() || !dir.isDirectory) return null
        return SaveFolderInfo(
            uriString = raw,
            displayLabel = formatTreeUriLabel(uri)
        )
    }

    fun setSaveFolderUri(treeUri: Uri): SaveFolderInfo {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        prefs.edit().putString(KEY_SAVE_FOLDER_URI, treeUri.toString()).apply()
        purgeLegacyInternalAppFiles()
        return SaveFolderInfo(
            uriString = treeUri.toString(),
            displayLabel = formatTreeUriLabel(treeUri)
        )
    }

    private fun getRootTreeDir(): DocumentFile? {
        val info = getSaveFolderInfo() ?: return null
        val dir = DocumentFile.fromTreeUri(context, Uri.parse(info.uriString))
        return if (dir != null && dir.exists() && dir.isDirectory) dir else null
    }

    private fun getOrCreateTrainingsDir(root: DocumentFile): DocumentFile {
        val existing = root.findFile(TRAININGS_SUBFOLDER)
        if (existing != null && existing.isDirectory) return existing
        return root.createDirectory(TRAININGS_SUBFOLDER) ?: root
    }

    private fun formatTreeUriLabel(uri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        if (!docId.isNullOrBlank()) {
            val clean = docId.substringAfter("primary:", docId)
            return if (clean.isBlank()) "Internal Storage" else clean
        }
        val docFile = DocumentFile.fromTreeUri(context, uri)
        return docFile?.name ?: uri.lastPathSegment ?: "Selected Folder"
    }

    private fun findJsonFile(dir: DocumentFile, baseName: String): DocumentFile? {
        return dir.findFile("$baseName.json")
            ?: dir.findFile(baseName)
            ?: dir.listFiles().firstOrNull {
                val n = it.name ?: return@firstOrNull false
                it.isFile && (n.equals("$baseName.json", ignoreCase = true) || n.equals(baseName, ignoreCase = true))
            }
    }

    private fun readText(doc: DocumentFile): String? = runCatching {
        context.contentResolver.openInputStream(doc.uri)?.use { input ->
            input.bufferedReader().readText()
        }
    }.getOrNull()

    private fun writeJsonFile(dir: DocumentFile, baseNameWithoutExt: String, jsonText: String): Result<String> = runCatching {
        val cleanBase = baseNameWithoutExt.removeSuffix(".json")
        val existing = findJsonFile(dir, cleanBase)
        val target = existing
            ?: dir.createFile("application/json", cleanBase)
            ?: error("Could not create $cleanBase.json in selected folder")

        context.contentResolver.openOutputStream(target.uri, "wt")?.use { out ->
            out.write(jsonText.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: error("Could not write to ${target.name ?: cleanBase}")

        target.name ?: "$cleanBase.json"
    }

    // --- App Settings (Saved exclusively in <Folder>/vibegym_settings.json) ---

    fun loadSettings(): AppSettings {
        val root = getRootTreeDir() ?: return AppSettings()
        val doc = findJsonFile(root, SETTINGS_BASE_NAME)
        if (doc == null) {
            val defaults = AppSettings()
            saveSettings(defaults)
            return defaults
        }
        val raw = readText(doc) ?: return AppSettings()
        return runCatching {
            val migrated = raw.replace("\"BENCH\"", "\"FLAT_BENCH\", \"ADJUSTABLE_BENCH\"")
            GymJson.decodeSettings(migrated)
        }.getOrElse { AppSettings() }
    }

    fun saveSettings(settings: AppSettings): Result<String> {
        val root = getRootTreeDir()
            ?: return Result.failure(IllegalStateException("Select a storage folder first to save settings"))
        return writeJsonFile(root, SETTINGS_BASE_NAME, GymJson.encodeSettings(settings))
    }

    // --- Training Session Templates (Saved exclusively in <Folder>/vibegym_templates.json) ---

    fun loadTemplates(): List<SessionTemplate> {
        val root = getRootTreeDir() ?: return ExerciseCatalog.defaultTemplates()
        val doc = findJsonFile(root, TEMPLATES_BASE_NAME)
        if (doc == null) {
            val defaults = ExerciseCatalog.defaultTemplates()
            saveTemplates(defaults)
            return defaults
        }
        val raw = readText(doc) ?: return ExerciseCatalog.defaultTemplates()
        return runCatching {
            val migrated = raw.replace("\"STRENGTH\"", "\"FULL_BODY\"")
            GymJson.decodeTemplates(migrated)
        }.getOrElse { ExerciseCatalog.defaultTemplates() }
    }

    fun saveTemplates(templates: List<SessionTemplate>): Result<String> {
        val root = getRootTreeDir()
            ?: return Result.failure(IllegalStateException("Select a storage folder first to save sessions"))
        return writeJsonFile(root, TEMPLATES_BASE_NAME, GymJson.encodeTemplates(templates))
    }

    fun restoreMissingStarterTemplates(): Result<Pair<List<SessionTemplate>, Int>> {
        val root = getRootTreeDir()
            ?: return Result.failure(IllegalStateException("Select a storage folder first"))
        val current = loadTemplates()
        val existingIds = current.map { it.id }.toSet()
        val missing = ExerciseCatalog.defaultTemplates().filter { it.id !in existingIds }
        if (missing.isEmpty()) return Result.success(current to 0)
        val merged = current + missing
        return writeJsonFile(root, TEMPLATES_BASE_NAME, GymJson.encodeTemplates(merged))
            .map { merged to missing.size }
    }

    // --- Completed Trainings (Saved exclusively in <Folder>/trainings/*.json) ---

    fun loadAllCompletedSessions(): List<CompletedSession> {
        val root = getRootTreeDir() ?: return emptyList()
        val byId = LinkedHashMap<String, CompletedSession>()

        fun scanDir(dir: DocumentFile, relativePrefix: String) {
            dir.listFiles().forEach { doc ->
                val name = doc.name ?: return@forEach
                if (!doc.isFile || !name.endsWith(".json", ignoreCase = true)) return@forEach
                if (relativePrefix.isEmpty() && name.lowercase() in RESERVED_FILES) return@forEach
                val raw = readText(doc) ?: return@forEach
                runCatching {
                    val parsed = GymJson.decodeSession(raw).copy(
                        savedFileName = if (relativePrefix.isEmpty()) name else "$relativePrefix/$name"
                    )
                    byId[parsed.id] = parsed
                }
            }
        }

        // Scan <Folder>/trainings/ first, plus any legacy workout .json files at root of <Folder>/
        root.findFile(TRAININGS_SUBFOLDER)?.takeIf { it.isDirectory }?.let { sub ->
            scanDir(sub, TRAININGS_SUBFOLDER)
        }
        scanDir(root, "")

        return byId.values.sortedByDescending { it.completedAt }
    }

    fun saveCompletedSession(session: CompletedSession): SessionSaveResult {
        val rawFileName = session.savedFileName?.substringAfterLast("/")
            ?: GymFormatters.suggestedJsonFileName(session)
        val baseName = rawFileName.removeSuffix(".json")
        val normalized = session.copy(
            totalVolume = GymFormatters.calculateTotalVolume(session.exercises),
            savedFileName = "$TRAININGS_SUBFOLDER/$baseName.json"
        )
        val root = getRootTreeDir()
            ?: return SessionSaveResult(
                session = normalized.copy(savedFileName = null),
                savedToUserFolder = false,
                errorMessage = "No storage folder selected — choose a folder to save this training."
            )

        val trainingsDir = getOrCreateTrainingsDir(root)
        val jsonText = GymJson.encodeSession(normalized)
        return writeJsonFile(trainingsDir, baseName, jsonText).fold(
            onSuccess = { writtenName ->
                val relPath = if (trainingsDir.uri == root.uri) writtenName else "$TRAININGS_SUBFOLDER/$writtenName"
                SessionSaveResult(
                    session = normalized.copy(savedFileName = relPath),
                    savedToUserFolder = true,
                    userFolderFileName = relPath
                )
            },
            onFailure = { err ->
                SessionSaveResult(
                    session = normalized,
                    savedToUserFolder = false,
                    errorMessage = err.message ?: "Failed to save JSON to selected folder"
                )
            }
        )
    }

    fun exportSessionToUri(session: CompletedSession, targetUri: Uri): Result<Unit> = runCatching {
        val normalized = session.copy(
            totalVolume = GymFormatters.calculateTotalVolume(session.exercises)
        )
        val jsonText = GymJson.encodeSession(normalized)
        context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
            out.write(jsonText.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: error("Unable to open destination file for writing")
    }

    fun importSessionFromUri(sourceUri: Uri): Result<CompletedSession> = runCatching {
        if (getRootTreeDir() == null) {
            error("Select a storage folder first before importing")
        }
        val raw = context.contentResolver.openInputStream(sourceUri)?.use { input ->
            input.bufferedReader().readText()
        } ?: error("Unable to read selected file")
        val parsed = GymJson.decodeSession(raw)
        val saved = saveCompletedSession(parsed)
        if (!saved.savedToUserFolder) {
            error(saved.errorMessage ?: "Could not save imported training to folder")
        }
        saved.session
    }

    fun deleteCompletedSession(session: CompletedSession): Result<Boolean> = runCatching {
        val root = getRootTreeDir()
            ?: error("Storage folder is not accessible")

        var deleted = false
        val savedRel = session.savedFileName
        if (!savedRel.isNullOrBlank()) {
            val fileOnly = savedRel.substringAfterLast("/")
            val trainingsDir = root.findFile(TRAININGS_SUBFOLDER)?.takeIf { it.isDirectory }
            if (trainingsDir != null) {
                val f = trainingsDir.findFile(fileOnly)
                if (f != null && f.delete()) deleted = true
            }
            if (!deleted) {
                val f = root.findFile(fileOnly)
                if (f != null && f.delete()) deleted = true
            }
        }

        // Fallback scan by session ID in case the file was renamed in the folder
        if (!deleted) {
            val dirs = listOfNotNull(
                root.findFile(TRAININGS_SUBFOLDER)?.takeIf { it.isDirectory },
                root
            )
            for (dir in dirs) {
                for (doc in dir.listFiles()) {
                    val name = doc.name ?: continue
                    if (!doc.isFile || !name.endsWith(".json", ignoreCase = true)) continue
                    if (dir.uri == root.uri && name.lowercase() in RESERVED_FILES) continue
                    val raw = readText(doc) ?: continue
                    val parsedId = runCatching { GymJson.decodeSession(raw).id }.getOrNull()
                    if (parsedId == session.id && doc.delete()) {
                        deleted = true
                        break
                    }
                }
                if (deleted) break
            }
        }

        deleted
    }
}
