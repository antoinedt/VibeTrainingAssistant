package com.vibetraining.assistant.data

import android.content.Context
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.ByteArrayContent
import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val HTTP_TIMEOUT_MS = 20_000
private const val DRIVE_FOLDER_ID = "16tc_gd-7k8kuBN-QjLuqfIUQ4SrGkGPs"
private const val COMPARE_HTML_NAME = "training_comparison.html"
// Base names of versioned files. The app always uses the highest-numbered one:
// `<base>.<ext>` is version 0, `<base>_<n>.<ext>` is version n. This lets a new
// version be added without overwriting the previous file.
private const val TRAINING_DATA_BASE = "training_data"
private const val COACH_NOTES_BASE = "coach_notes"
private const val COMPARE_NOTES_BASE = "compare_notes"
private const val TRAINING_DATA_NAME = "training_data.js"
// Derived, coach-facing plan: base actuals + each week's overlay prescription.
// Overwritten in place (never versioned, never hand-edited). The coaching
// Routine should read THIS instead of the raw base so it sees the same plan
// the athlete sees — including the prescribed session for a week in progress.
private const val COACH_ASSEMBLED_NAME = "training_assembled.js"
// Per-week overlay files (week_NN.js). Folded over the base training_data at
// read time for the view paths so a single week can be revised by uploading one
// small file. See weekOverlayFiles / assembleTrainingData.
private const val WEEK_OVERLAY_PREFIX = "week_"
// Per-week athlete input written when a week is closed ("End week"): the coach
// reads week_input_<n>.json as its own guidance channel, separate from the
// Strava-driven training data and the coach's own notes.
private const val WEEK_INPUT_BASE = "week_input"

// On-demand coaching: the app fires a Claude Code Routine through its per-routine
// /fire endpoint. The URL and bearer token live in this small JSON file in the
// Drive folder ({"url","token","text"?}) rather than in the APK, so the secret
// stays in the user's private Drive and can be rotated without a rebuild.
private const val ROUTINE_TRIGGER_NAME = "routine_trigger.json"
private const val ROUTINE_BETA_HEADER = "experimental-cc-routine-2026-04-01"
private const val ANTHROPIC_VERSION = "2023-06-01"
// Optional Claude Code Routine that plans a Chicago week on demand ({"url","token"}).
private const val CHICAGO_TRIGGER_NAME = "chicago_routine_trigger.json"

// Bundled Compare template (still rendered by the app). The Training Log
// template is required to live in Drive — see fetchTrainingHtml.
private const val COMPARE_ASSET = "training_comparison.html"
private const val TRAINING_DATA_PLACEHOLDER = "/*__TRAINING_DATA__*/"
private const val COACH_DATA_PLACEHOLDER = "__COACH_DATA__"

/**
 * Script injected into the Training Log page at fetch time (not baked into the
 * Drive template) so per-activity action buttons — "Edit ratings & notes" and
 * "Coach review this run" — appear in the popup, but only inside the app where
 * the AndroidBridge is present. It wraps the template's openPopup to track the
 * current logged run and hands its Strava id back to native
 * (TrainingScreen.onEditActivity / onCoachActivity) when tapped. Kept app-side
 * so the feature ships with the APK and doesn't depend on re-uploading the
 * Drive-hosted template.
 */
private const val POPUP_BUTTONS_INJECTION = """
<script>
(function(){
  if(!window.AndroidBridge) return;
  if(typeof openPopup!=='function') return;
  var EDIT_CLS={easy:1,tempo:1,long:1,'race-r':1};
  var CUR=null;
  var pop=document.querySelector('#popup .popup');
  if(!pop) return;
  function mkBtn(label, accent){
    var b=document.createElement('button');
    b.textContent=label;
    b.style.cssText='display:none;width:100%;margin-top:10px;background:#0d1020;border:1px solid #1e2540;border-left:3px solid '+accent+';border-radius:8px;padding:11px 14px;cursor:pointer;color:#a8c0e8;font-size:.82rem;font-weight:700;font-family:inherit;text-align:left;letter-spacing:.3px;';
    pop.appendChild(b);
    return b;
  }
  var editBtn=window.AndroidBridge.editActivity ? mkBtn('✎ Edit ratings & notes','var(--easy)') : null;
  var coachBtn=window.AndroidBridge.coachActivity ? mkBtn('🧠 Coach review this run','var(--bike)') : null;
  if(editBtn) editBtn.onclick=function(){ if(CUR!=null){ AndroidBridge.editActivity(String(CUR)); document.getElementById('popup').classList.remove('open'); } };
  if(coachBtn) coachBtn.onclick=function(){ if(CUR!=null){ AndroidBridge.coachActivity(String(CUR)); document.getElementById('popup').classList.remove('open'); } };
  var orig=openPopup;
  window.openPopup=function(idx){
    orig(idx);
    var e=(typeof ACT_DATA!=='undefined')?ACT_DATA[idx]:null;
    CUR=(e&&e.a&&e.a.strava_id!=null&&EDIT_CLS[e.a.cls])?e.a.strava_id:null;
    var show=(CUR!=null)?'block':'none';
    if(editBtn) editBtn.style.display=show;
    if(coachBtn) coachBtn.style.display=show;
  };
})();
</script>
"""

/** Outcome of opening the Compare screen: the HTML to render plus whether the
 *  insights were freshly generated and written back to Drive. */
data class CompareResult(val html: String, val regenerated: Boolean)

/** Lightweight week descriptor for the "End week" picker. */
data class WeekSummary(val n: Int, val dates: String, val status: String)

/** A file's text with the Drive version number it had when it was read. */
data class DriveCopy(val text: String, val version: Long)

class DriveService(private val context: Context) : MirrorRemote {

    private fun buildDrive(): Drive? {
        val account = GoogleSignIn.getLastSignedInAccount(context) ?: return null
        // Full Drive scope: read the training data/log and write the regenerated
        // comparison back to the folder.
        val credential = GoogleAccountCredential.usingOAuth2(
            context, listOf(DriveScopes.DRIVE)
        ).also { it.selectedAccount = account.account }
        // Each request gives up on its own after 20 s. The callers' own time limits stop
        // waiting but can't stop a request already sent, so without this a write could
        // still land long after the app said it didn't.
        val init = HttpRequestInitializer { request ->
            credential.initialize(request)
            request.connectTimeout = HTTP_TIMEOUT_MS
            request.readTimeout = HTTP_TIMEOUT_MS
        }
        return Drive.Builder(NetHttpTransport(), GsonFactory.getDefaultInstance(), init)
            .setApplicationName("VibeTrainingAssistant")
            .build()
    }

    /**
     * The newest file with this name in the folder. When there are several (another tool can
     * make a second copy), the most recently changed one is used, every time, and the name is
     * listed in [DriveDuplicates] so Settings can say so.
     */
    private fun findFileId(drive: Drive, fileName: String): String? {
        val files = drive.files().list()
            .setQ("'$DRIVE_FOLDER_ID' in parents and name = '${fileName.replace("'", "\\'")}' and trashed = false")
            .setOrderBy("modifiedTime desc")
            .setFields("files(id, name, modifiedTime)")
            .execute()
            .files.orEmpty()
        DriveDuplicates.report(fileName, files.size)
        return files.firstOrNull()?.id
    }

    private fun versionOf(drive: Drive, id: String): Long =
        drive.files().get(id).setFields("version").execute().version
            ?: error("Drive didn't give a version for this file")

    /** Creates the file if absent, otherwise overwrites its contents in place. */
    private fun uploadBytes(drive: Drive, fileName: String, bytes: ByteArray, mimeType: String) {
        val media = ByteArrayContent(mimeType, bytes)
        val existingId = findFileId(drive, fileName)
        if (existingId != null) {
            drive.files().update(existingId, com.google.api.services.drive.model.File(), media).execute()
        } else {
            val metadata = com.google.api.services.drive.model.File().apply {
                name = fileName
                parents = listOf(DRIVE_FOLDER_ID)
            }
            drive.files().create(metadata, media).setFields("id").execute()
        }
    }

    private fun uploadText(drive: Drive, fileName: String, content: String, mimeType: String) =
        uploadBytes(drive, fileName, content.toByteArray(Charsets.UTF_8), mimeType)

    private fun downloadText(drive: Drive, fileName: String): String {
        val id = findFileId(drive, fileName) ?: error("File '$fileName' not found in Drive folder")
        return downloadById(drive, id)
    }

    private fun downloadById(drive: Drive, id: String): String =
        drive.files().get(id).executeMediaAsInputStream().use { it.bufferedReader().readText() }

    // ── folder listing + on-disk content cache ──────────────────────────────
    // The view path used to make a separate list() call per file base and then
    // download every file (incl. ~10 per-week overlays) on every open — slow.
    // Instead: list the whole folder once, resolve everything from that listing,
    // and download only files whose content we don't already have cached.

    private data class DriveFile(val id: String, val name: String, val modifiedTime: String?)

    /** Every non-trashed file in the training folder, in one paged request. */
    private fun listFolder(drive: Drive): List<DriveFile> {
        val out = ArrayList<DriveFile>()
        var pageToken: String? = null
        do {
            val resp = drive.files().list()
                .setQ("'$DRIVE_FOLDER_ID' in parents and trashed = false")
                .setFields("nextPageToken, files(id, name, modifiedTime)")
                .setPageSize(1000)
                .setPageToken(pageToken)
                .execute()
            resp.files.forEach { out.add(DriveFile(it.id, it.name, it.modifiedTime?.toStringRfc3339())) }
            pageToken = resp.nextPageToken
        } while (!pageToken.isNullOrEmpty())
        return out
    }

    /** Highest-versioned `<base>.<ext>` / `<base>_<n>.<ext>` in the listing; between two
     *  files with the same name, the one changed last. */
    private fun latestVersion(files: List<DriveFile>, base: String, ext: String): DriveFile? {
        val regex = Regex("^" + Regex.escape(base) + "(?:_(\\d+))?\\." + Regex.escape(ext) + "$")
        return files
            .mapNotNull { f -> regex.matchEntire(f.name)?.let { f to (it.groupValues[1].toIntOrNull() ?: 0) } }
            .maxWithOrNull(compareBy({ it.second }, { it.first.modifiedTime.orEmpty() }))
            ?.first
    }

    /** week-number → highest-version overlay file, from the listing. */
    private fun weekOverlayFiles(files: List<DriveFile>): Map<Int, DriveFile> {
        val rx = Regex("^${WEEK_OVERLAY_PREFIX}(\\d{2})(?:_(\\d+))?\\.js$")
        val best = HashMap<Int, Pair<Int, DriveFile>>()
        for (f in files) {
            val m = rx.matchEntire(f.name) ?: continue
            val week = m.groupValues[1].toInt()
            val ver = m.groupValues[2].toIntOrNull() ?: 0
            val cur = best[week]
            if (cur == null || ver > cur.first) best[week] = ver to f
        }
        return best.mapValues { it.value.second }
    }

    private fun cacheDir(): File = File(context.cacheDir, "drivecache").apply { mkdirs() }

    /**
     * Content of a file, served from disk when we already have this exact
     * (id, modifiedTime) — Drive content is immutable for a given version, and an
     * in-place update bumps modifiedTime, so this can never return stale data.
     * Falls back to a direct download on any cache miss/error.
     */
    private fun cachedDownload(drive: Drive, file: DriveFile): String {
        val mtime = file.modifiedTime ?: return downloadById(drive, file.id)
        val cached = File(cacheDir(), file.id + "_" + mtime.hashCode())
        runCatching { if (cached.exists()) return cached.readText(Charsets.UTF_8) }
        val content = downloadById(drive, file.id)
        runCatching {
            // Drop older cached versions of this file id, then store the new one.
            cacheDir().listFiles { f -> f.name.startsWith(file.id + "_") }?.forEach { it.delete() }
            cached.writeText(content, Charsets.UTF_8)
        }
        return content
    }

    /**
     * Id of the highest-numbered file matching `<base>.<ext>` / `<base>_<n>.<ext>`
     * in the folder (bare name counts as version 0), or null if none exist.
     */
    private fun latestVersionId(drive: Drive, base: String, ext: String): String? {
        val regex = Regex("^" + Regex.escape(base) + "(?:_(\\d+))?\\." + Regex.escape(ext) + "$")
        val files = drive.files().list()
            .setQ("'$DRIVE_FOLDER_ID' in parents and name contains '$base' and trashed = false")
            .setFields("files(id, name)")
            .execute().files
        return files
            .mapNotNull { f -> regex.matchEntire(f.name)?.let { f to (it.groupValues[1].toIntOrNull() ?: 0) } }
            .maxByOrNull { it.second }
            ?.first?.id
    }

    /**
     * Highest version number of `<base>.<ext>` / `<base>_<n>.<ext>` in the folder
     * (a bare name counts as version 0), or -1 if none exist or on any error.
     * Lets the UI poll for a fired Routine's output: capture this before firing,
     * then wait for it to climb. Never throws.
     */
    private suspend fun latestVersionNumber(base: String, ext: String): Int =
        withContext(Dispatchers.IO) {
            runCatching {
                val drive = buildDrive() ?: return@runCatching -1
                val regex = Regex("^" + Regex.escape(base) + "(?:_(\\d+))?\\." + Regex.escape(ext) + "$")
                drive.files().list()
                    .setQ("'$DRIVE_FOLDER_ID' in parents and name contains '$base' and trashed = false")
                    .setFields("files(id, name)")
                    .execute().files
                    .mapNotNull { f -> regex.matchEntire(f.name)?.let { it.groupValues[1].toIntOrNull() ?: 0 } }
                    .maxOrNull() ?: -1
            }.getOrDefault(-1)
        }

    /** Highest coach_notes*.json version in the folder (-1 if none). */
    suspend fun coachNotesVersion(): Int = latestVersionNumber(COACH_NOTES_BASE, "json")

    /** Highest compare_notes*.json version in the folder (-1 if none). */
    suspend fun compareNotesVersion(): Int = latestVersionNumber(COMPARE_NOTES_BASE, "json")

    /**
     * Base training_data*.js with any per-week overlays folded in, returned as a
     * `const WEEKS=[…]` string identical in shape to the monolithic file. An
     * overlay (a small `week_NN.js`, v0, or `week_NN_v.js`, vv) is applied by
     * week status:
     *  - `planned` → the overlay replaces the week wholesale (it's pure plan);
     *  - `current` → the overlay is **merged**: logged runs (those with a
     *    `strava_id`) are kept as-is, and the replan fills only the days not yet
     *    logged, so closing/replanning the week in progress survives a sync
     *    without masking real activities;
     *  - `actual` → never touched; completed weeks are real history.
     * Overlays are downloaded (from cache) only for the weeks that use one.
     * Falls back to the raw base.
     */
    private fun assembleTrainingData(drive: Drive, files: List<DriveFile>): String {
        val baseFile = latestVersion(files, TRAINING_DATA_BASE, "js")
            ?: error("No training_data*.js found in the Drive folder")
        val weeks = CompareRenderer.parseWeeks(cachedDownload(drive, baseFile))
        val planFiles = runCatching { weekOverlayFiles(files) }.getOrDefault(emptyMap())
        val doneFiles = runCatching { weekDoneFiles(files) }.getOrDefault(emptyMap())
        val today = java.time.LocalDate.now()
        for (i in 0 until weeks.length()) {
            val bw = weeks.getJSONObject(i)
            val n = bw.optInt("n", -1)
            // Plan: the per-week plan file if present, else the base week's acts.
            val planActs = (planFiles[n]?.let { parseWeekFile(drive, it) } ?: bw)
                .optJSONArray("acts") ?: org.json.JSONArray()
            // Actuals: the per-week done file if present, else the base week's
            // already-logged (strava_id) acts. (Stage 1: done files don't exist
            // yet, so this falls back to base — behaviour-preserving.)
            val doneActs = doneFiles[n]?.let { parseWeekFile(drive, it)?.optJSONArray("acts") }
                ?: SyncReconciler.loggedActs(bw)
            val status = SyncReconciler.statusFor(n, today)
            val acts = when (status) {
                "actual" -> if (doneActs.length() > 0) doneActs else planActs  // what was done
                "current" -> SyncReconciler.mergeDoneIntoPlan(doneActs, planActs)  // done + remaining plan
                else -> planActs  // planned/future
            }
            bw.put("status", status)
            bw.put("acts", acts)
            val (rk, lk) = SyncReconciler.volumeFor(acts)
            bw.put("runKm", rk)
            bw.put("longKm", lk)
        }
        return "// AUTO-GENERATED\n\nconst WEEKS = $weeks;\n"
    }

    /** Parses a per-week plan/done file (`week_NN*.js`) into its JSON object, or
     *  null on any read/parse error. */
    private fun parseWeekFile(drive: Drive, file: DriveFile): org.json.JSONObject? =
        runCatching {
            val s = cachedDownload(drive, file)
            org.json.JSONObject(s.substring(s.indexOf('{'), s.lastIndexOf('}') + 1))
        }.getOrNull()

    /** week-number → highest-version done file (`week_NN_done.js` / `_done_<v>.js`). */
    private fun weekDoneFiles(files: List<DriveFile>): Map<Int, DriveFile> {
        val rx = Regex("^${WEEK_OVERLAY_PREFIX}(\\d{2})_done(?:_(\\d+))?\\.js$")
        val best = HashMap<Int, Pair<Int, DriveFile>>()
        for (f in files) {
            val m = rx.matchEntire(f.name) ?: continue
            val week = m.groupValues[1].toInt()
            val ver = m.groupValues[2].toIntOrNull() ?: 0
            val cur = best[week]
            if (cur == null || ver > cur.first) best[week] = ver to f
        }
        return best.mapValues { it.value.second }
    }

    /** Convenience for callers that only need the assembled data (one listing). */
    private fun readAssembledTrainingData(drive: Drive): String =
        assembleTrainingData(drive, listFolder(drive))

    /**
     * The coach-facing plan. Unlike the view assembly (which drops the overlay
     * for the week in progress so live runs aren't masked), this keeps every
     * week's synced actuals in `acts` AND attaches the overlay's prescribed
     * sessions as `plannedActs`, so the coach can judge a completed run against
     * what was actually prescribed — even for the current week. Future planned
     * weeks just get the overlay as their `acts`.
     */
    private fun assembleForCoach(drive: Drive, files: List<DriveFile>): String {
        val baseFile = latestVersion(files, TRAINING_DATA_BASE, "js")
            ?: error("No training_data*.js found in the Drive folder")
        val weeks = CompareRenderer.parseWeeks(cachedDownload(drive, baseFile))
        val planFiles = runCatching { weekOverlayFiles(files) }.getOrDefault(emptyMap())
        val doneFiles = runCatching { weekDoneFiles(files) }.getOrDefault(emptyMap())
        val today = java.time.LocalDate.now()
        for (i in 0 until weeks.length()) {
            val bw = weeks.getJSONObject(i)
            val n = bw.optInt("n", -1)
            val planActs = (planFiles[n]?.let { parseWeekFile(drive, it) } ?: bw)
                .optJSONArray("acts") ?: org.json.JSONArray()
            val doneActs = doneFiles[n]?.let { parseWeekFile(drive, it)?.optJSONArray("acts") }
                ?: SyncReconciler.loggedActs(bw)
            val status = SyncReconciler.statusFor(n, today)
            bw.put("status", status)
            if (status == "planned") {
                bw.put("acts", planActs)         // future: the plan is the content
            } else {
                bw.put("acts", doneActs)         // done/current: what was actually run
                bw.put("plannedActs", planActs)  // + what was prescribed, to rate against
            }
        }
        return "// AUTO-GENERATED (coach view: actuals + plannedActs)\n\nconst WEEKS = $weeks;\n"
    }

    /** Regenerates [COACH_ASSEMBLED_NAME] on Drive when it has drifted from the
     *  current base+overlays. Best-effort — never fails the caller. */
    private fun refreshCoachAssembled(drive: Drive, files: List<DriveFile>) {
        val coachJs = assembleForCoach(drive, files)
        val existing = latestVersion(files, "training_assembled", "js")
            ?.let { runCatching { cachedDownload(drive, it) }.getOrNull() }
        if (existing != coachJs) uploadText(drive, COACH_ASSEMBLED_NAME, coachJs, "text/javascript")
    }

    /** Reads the latest compare_notes*.json overlay (the coach-authored Key
     *  Insights for the Cycle Comparison), or null when none exists. */
    private fun readLatestCompareNotes(drive: Drive): String? =
        latestVersionId(drive, COMPARE_NOTES_BASE, "json")?.let { downloadById(drive, it) }

    private fun loadAsset(name: String): String =
        context.assets.open(name).bufferedReader().use { it.readText() }

    /**
     * Renders the Training Log from the app's own bundled template, injecting
     * the live `training_data.js` downloaded from Drive. This replaces loading
     * the externally-generated HTML so the activity popup reliably shows each
     * activity's full description.
     */
    suspend fun fetchTrainingHtml(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            // One folder listing drives everything below; each file is then served
            // from the on-disk cache unless its Drive version changed. This keeps
            // repeat opens fast even with ~10 per-week overlay files.
            val files = listFolder(drive)
            val dataJs = assembleTrainingData(drive, files)
            // Keep the coach-facing plan file in step with what the athlete sees.
            runCatching { refreshCoachAssembled(drive, files) }
            // Coach analysis lives in a separate, assistant-maintained overlay so
            // it never collides with the Strava-driven training data; the template
            // merges it into each activity/week before rendering.
            val coachJson = latestVersion(files, COACH_NOTES_BASE, "json")
                ?.let { cachedDownload(drive, it) } ?: "{}"
            // The template must live in Drive (so the presentation is updated
            // without an app build, and it's unambiguous which one is in use).
            // No bundled fallback: a missing/invalid template fails loudly so it's
            // obvious the Drive file needs (re)uploading.
            val templateFile = latestVersion(files, "training_log", "html")
                ?: error("Missing training_log.html in your Drive folder. Upload the template (with the data placeholder) there to view Log Chicago 26.")
            val template = cachedDownload(drive, templateFile).takeIf { it.contains(TRAINING_DATA_PLACEHOLDER) }
                ?: error("training_log.html in Drive is missing the data placeholder; re-upload the template.")
            // Kotlin's String.replace(String, String) is a literal replacement,
            // so '$' or '\' in the data are inserted verbatim.
            val page = template
                .replace(TRAINING_DATA_PLACEHOLDER, dataJs)
                .replace(COACH_DATA_PLACEHOLDER, coachJson)
            // Add the in-app per-activity buttons just before </body> (falls back
            // to appending if the tag is absent).
            if (page.contains("</body>")) page.replaceFirst("</body>", "$POPUP_BUTTONS_INJECTION</body>")
            else page + POPUP_BUTTONS_INJECTION
        }
    }

    /**
     * Builds the Cycle Comparison page. Berlin's charts and stats are derived
     * from the live training log every time (Montreal/Chicago are fixed
     * references). The Key Insights come from a coach-authored compare_notes*.json
     * overlay in Drive when present (so the analysis can be regenerated
     * autonomously), falling back to the built-in text. When the data or the
     * overlay has changed since the last build — tracked by a checksum embedded
     * in the page — the fresh page is written back to Drive.
     */
    suspend fun regenerateOrLoadComparison(): Result<CompareResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val drive = buildDrive() ?: error("Not signed in to Google")
                val dataJs = readAssembledTrainingData(drive)
                val compareJson = readLatestCompareNotes(drive)
                // Fold the overlay into the checksum so refreshed insights also
                // trigger a rewrite, not just changed training data.
                val checksum = CompareRenderer.checksum(dataJs + (compareJson ?: ""))
                val facts = CompareRenderer.deriveFacts(CompareRenderer.parseWeeks(dataJs))
                val insights = CompareRenderer.parseInsights(compareJson)
                val template = loadAsset(COMPARE_ASSET)
                val html = CompareRenderer.fillTemplate(template, facts, checksum, insights)

                val existing = runCatching { downloadText(drive, COMPARE_HTML_NAME) }.getOrNull()
                val storedChecksum = existing?.let { CompareRenderer.extractChecksum(it) }
                val changed = storedChecksum == null || storedChecksum != checksum
                if (changed) {
                    runCatching { uploadText(drive, COMPARE_HTML_NAME, html, "text/html") }
                }
                CompareResult(html = html, regenerated = changed)
            }
        }

    override fun isSignedIn(): Boolean = GoogleSignIn.getLastSignedInAccount(context) != null

    /**
     * Reads a file by name with its Drive version. Success with null means the folder has no
     * such file; a failure means it couldn't be read (offline, timeout, Drive error), which
     * callers must not treat as "no file".
     */
    override suspend fun read(name: String): Result<DriveCopy?> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            val id = findFileId(drive, name) ?: return@runCatching null
            // Version first: a change made while the text downloads moves the version, so
            // the write that follows sees it and starts over.
            val version = versionOf(drive, id)
            DriveCopy(downloadById(drive, id), version)
        }
    }

    /**
     * Writes [text] to [name] only when the Drive file is still the one read at
     * [expectedVersion] (null: there was no file then). True when written, false when the
     * file changed or appeared in between, so the caller reads and merges again.
     */
    override suspend fun writeIfUnchanged(name: String, text: String, expectedVersion: Long?): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val drive = buildDrive() ?: error("Not signed in to Google")
                val id = findFileId(drive, name)
                when {
                    id == null && expectedVersion != null -> false  // it was removed: read again
                    id == null -> { uploadText(drive, name, text, "application/json"); true }
                    expectedVersion == null -> false  // it was made in the meantime
                    versionOf(drive, id) != expectedVersion -> false
                    else -> {
                        val media = ByteArrayContent("application/json", text.toByteArray(Charsets.UTF_8))
                        drive.files().update(id, com.google.api.services.drive.model.File(), media).execute()
                        true
                    }
                }
            }
        }

    /**
     * The current training data for the sync/edit flows, with per-week overlays
     * folded in (same view the training log shows) — so the sync match-picker
     * offers the same planned sessions the athlete sees in the plan, not the
     * stale base plan. Writing the reconciled result back simply bakes the
     * current overlays into the base; they re-apply idempotently on next read.
     */
    suspend fun downloadTrainingDataText(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            readAssembledTrainingData(drive)
        }
    }

    /** Writes the reconciled data back over the latest training_data*.js (in
     *  place), or creates `training_data.js` if none exists yet. */
    suspend fun saveTrainingDataText(text: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            val media = ByteArrayContent("text/javascript", text.toByteArray(Charsets.UTF_8))
            val id = latestVersionId(drive, TRAINING_DATA_BASE, "js")
            if (id != null) {
                drive.files().update(id, com.google.api.services.drive.model.File(), media).execute()
            } else {
                uploadText(drive, TRAINING_DATA_NAME, text, "text/javascript")
            }
            Unit  // keep the runCatching result as Result<Unit>
        }
    }

    /**
     * Writes week [n]'s logged activities to a new `week_NN_done*.js` version —
     * the per-week actuals store the assembly reads (falling back to base). Only
     * the runs carrying a `strava_id` are written; the plan lives in `week_NN.js`.
     * A new version is created each time (Drive can't overwrite); the assembly
     * reads the highest. Best-effort — the base file remains a full backup.
     */
    suspend fun saveWeekDone(n: Int, acts: org.json.JSONArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            val nn = "%02d".format(n)
            val base = "week_${nn}_done"
            val next = latestVersionNumber(base, "js") + 1  // -1 (none) → 0 → bare name
            val name = if (next == 0) "$base.js" else "${base}_$next.js"
            val obj = org.json.JSONObject().put("n", n).put("acts", acts)
            uploadText(drive, name, "// week $n — logged activities (auto-written by sync)\n$obj\n", "text/javascript")
            Unit
        }
    }

    /**
     * Fires the coaching Routine on demand by POSTing to its /fire endpoint,
     * returning the new session URL (or "started"). The URL+token come from the
     * app Settings; if either is blank, falls back to a `routine_trigger.json`
     * ({"url","token","text"?}) in the Drive folder. Either way the bearer token
     * lives outside the APK and can be changed without a rebuild.
     */
    suspend fun triggerCoaching(url: String = "", token: String = "", text: String = ""): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                var u = url.trim()
                var t = token.trim()
                var x = text.trim()
                if (u.isBlank() || t.isBlank()) {
                    // Fall back to the Drive-hosted config for anything not supplied.
                    val drive = buildDrive() ?: error("Not signed in to Google")
                    val config = org.json.JSONObject(downloadText(drive, ROUTINE_TRIGGER_NAME))
                    if (u.isBlank()) u = config.optString("url").trim()
                    if (t.isBlank()) t = config.optString("token").trim()
                    if (x.isBlank()) x = config.optString("text").trim()
                }
                if (u.isBlank()) error("No routine URL set — add it in Settings.")
                if (t.isBlank()) error("No routine token set — add it in Settings.")
                postFire(u, t, x.ifBlank { "Run the coaching review now." })
            }
        }

    /** Weeks (number, dates, status) parsed from the live training data, for the
     *  "End week" picker. Ordered as stored (chronological). */
    suspend fun readWeekSummaries(): Result<List<WeekSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            val weeks = CompareRenderer.parseWeeks(readAssembledTrainingData(drive))
            (0 until weeks.length()).map { i ->
                val w = weeks.getJSONObject(i)
                WeekSummary(w.optInt("n", i + 1), w.optString("dates"), w.optString("status"))
            }
        }
    }

    /**
     * Closes a week: writes the athlete's next-week guidelines to
     * `week_input_<n>.json` in Drive (overwriting any prior close of the same
     * week), then fires the coaching Routine to evaluate the week and replan the
     * upcoming weeks. Returns the new coaching session URL (or "started").
     */
    suspend fun endWeek(
        week: Int,
        guidelines: String,
        url: String = "",
        token: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            val payload = org.json.JSONObject()
                .put("week", week)
                .put("guidelines", guidelines.trim())
                .put("closedAt", java.time.Instant.now().toString())
            uploadText(drive, "${WEEK_INPUT_BASE}_$week.json", payload.toString(2), "application/json")
            triggerCoaching(url, token, endWeekTask(week)).getOrThrow()
        }
    }

    // ── Chicago 2027: Plan requests from the Calendar ───────────────────────

    /** Highest chicago_plan_overrides*.json version in the folder (-1 if none). */
    suspend fun chicagoOverridesVersion(): Int = latestVersionNumber(CHICAGO_OVERRIDES_BASE, "json")

    /** The newest Chicago plan file (version, raw JSON), or null when the folder has none. */
    suspend fun readChicagoPlan(): Result<Pair<Int, String>?> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            val f = latestVersion(listFolder(drive), CHICAGO_PLAN_BASE, "json") ?: return@runCatching null
            val ver = Regex("_(\\d+)\\.json$").find(f.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            ver to cachedDownload(drive, f)
        }
    }

    /**
     * The Repas app's data file (repas-donnees.json: dinners and daily drink counts), read from
     * its "Repas" folder in My Drive, else the newest file of that name anywhere. Null when none.
     */
    suspend fun readRepas(): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            fun find(q: String) = drive.files().list().setQ(q).setOrderBy("modifiedTime desc").setPageSize(5)
                .setFields("files(id, name, modifiedTime)").execute().files.orEmpty()
            val folder = find("name = 'Repas' and mimeType = 'application/vnd.google-apps.folder' and 'root' in parents and trashed = false").firstOrNull()
            val f = folder?.let { find("name = 'repas-donnees.json' and '${it.id}' in parents and trashed = false").firstOrNull() }
                ?: find("name = 'repas-donnees.json' and trashed = false").firstOrNull()
                ?: return@runCatching null
            cachedDownload(drive, DriveFile(f.id, f.name, f.modifiedTime?.toStringRfc3339()))
        }
    }

    /** The newest Road to Chicago point rules (version, raw JSON), or null when the folder has none. */
    suspend fun readRoadRules(): Result<Pair<Int, String>?> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            val f = latestVersion(listFolder(drive), com.vibetraining.assistant.road.RoadRulesStore.BASE, "json") ?: return@runCatching null
            val ver = Regex("_(\\d+)\\.json$").find(f.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            ver to cachedDownload(drive, f)
        }
    }

    /** The newest Chicago plan overrides (version, raw JSON), or null when Claude hasn't written any yet. */
    suspend fun readChicagoOverrides(): Result<Pair<Int, String>?> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            val files = listFolder(drive)
            val f = latestVersion(files, CHICAGO_OVERRIDES_BASE, "json") ?: return@runCatching null
            val ver = Regex("_(\\d+)\\.json$").find(f.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            ver to cachedDownload(drive, f)
        }
    }

    /** Plan requests in the folder: week Monday → directives. */
    suspend fun readChicagoRequests(): Result<Map<java.time.LocalDate, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val drive = buildDrive() ?: error("Not signed in to Google")
            val rx = Regex("^" + Regex.escape(CHICAGO_REQUEST_PREFIX) + "(\\d{4}-\\d{2}-\\d{2})\\.json$")
            listFolder(drive).mapNotNull { f ->
                val d = rx.matchEntire(f.name)?.groupValues?.get(1) ?: return@mapNotNull null
                val date = runCatching { java.time.LocalDate.parse(d) }.getOrNull() ?: return@mapNotNull null
                val text = runCatching { org.json.JSONObject(cachedDownload(drive, f)).optString("directives") }.getOrDefault("")
                date to text
            }.toMap()
        }
    }

    /**
     * Saves a Plan request for the week starting [monday] as
     * `chicago_plan_request_<monday>.json` (a new request for the same week
     * replaces the old one), then, when `chicago_routine_trigger.json`
     * ({"url","token"}) exists in the folder, fires that Claude Code Routine so the
     * week is planned right away. Returns true when a Routine was fired, false when
     * the request is only saved for Claude to pick up on its next scheduled check.
     */
    suspend fun submitChicagoPlanRequest(monday: java.time.LocalDate, week: Int, directives: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val drive = buildDrive() ?: error("Not signed in to Google")
                val payload = org.json.JSONObject()
                    .put("weekStart", monday.toString())
                    .put("weekEnd", monday.plusDays(6).toString())
                    .put("planWeek", week)
                    .put("directives", directives.trim())
                    .put("requestedAt", java.time.Instant.now().toString())
                    .put("status", "pending")
                uploadText(drive, "$CHICAGO_REQUEST_PREFIX$monday.json", payload.toString(2), "application/json")
                val trigger = findFileId(drive, CHICAGO_TRIGGER_NAME)?.let {
                    runCatching { org.json.JSONObject(downloadById(drive, it)) }.getOrNull()
                }
                val url = trigger?.optString("url").orEmpty().trim()
                val token = trigger?.optString("token").orEmpty().trim()
                if (url.isBlank() || token.isBlank()) return@runCatching false
                postFire(url, token, chicagoPlanTask(monday, week))
                true
            }
        }

    /** Task handed to a fired planning Routine. */
    private fun chicagoPlanTask(monday: java.time.LocalDate, week: Int): String =
        "Plan the week of $monday (Chicago 2027 plan week $week) for the athlete. " +
        "1) In the Drive folder VibeTrainingAssistant, read $CHICAGO_REQUEST_PREFIX$monday.json for the athlete's directives, " +
        "chicago_log.json for recent activities and check-ins, the newest plan file ($CHICAGO_PLAN_BASE.json or " +
        "${CHICAGO_PLAN_BASE}_<n>.json, highest n wins) for the block's weeks, and the newest $CHICAGO_OVERRIDES_BASE file " +
        "($CHICAGO_OVERRIDES_BASE.json or ${CHICAGO_OVERRIDES_BASE}_<n>.json, highest n wins). " +
        "2) Write a NEW file ${CHICAGO_OVERRIDES_BASE}_<n+1>.json that keeps every earlier day and adds one entry " +
        "per day of that week under \"days\" (a list of {kind: run|bike, title, detail, optional steps " +
        "[{s: seconds, f: fraction of FTP}] for bike sessions}; an empty list is a rest day), a short " +
        "\"weekNotes\" entry keyed by $monday, and $monday added to \"handled\". " +
        "Keep Tuesday and Thursday run-free (office days). Weigh the directives with how recent training went: " +
        "in chicago_log.json each check-in's \"plan\" ({date, slot, kind, title}) is the planned session an activity " +
        "counts for (it may have been done on another day), \"unplanned\": true marks an extra activity, and " +
        "\"comment\" is the athlete's own note on the session. Planned sessions nothing points to were missed. " +
        "Read the comments of the last weeks and let pain, fatigue or sessions that felt too hard shape the week."

    /** Task handed to the coaching Routine when a week is closed. */
    private fun endWeekTask(week: Int): String =
        "The athlete just closed week $week of the Berlin build. " +
        "1) Read week_input_$week.json in the Drive training folder for their guidelines for the coming weeks. " +
        "2) Read the latest training_data (including this week's logged runs — note the new intensity vs effort " +
        "split, plus injury ratings and recaps) and the latest coach_notes overlay. " +
        "3) Evaluate week $week: write a week rating, analysis and updated goal probabilities into a new " +
        "coach_notes overlay version in Drive. " +
        "4) Replan the next ~3–4 upcoming planned weeks as per-week overlay files (week_NN.js, or " +
        "week_NN_<v>.js for a higher version) — one JSON week object each, per your instructions — weighing the " +
        "athlete's guidelines together with your own evaluation (fatigue, the intensity/effort gap, injury signals). " +
        "Keep the peak/taper periodization and the race date intact unless something clearly warrants a change. " +
        "Apply the changes directly by writing the new files."

    private fun postFire(url: String, token: String, text: String): String {
        val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 30_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("anthropic-beta", ROUTINE_BETA_HEADER)
            setRequestProperty("anthropic-version", ANTHROPIC_VERSION)
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            val body = org.json.JSONObject().put("text", text).toString()
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) error("Routine fire failed (HTTP $code): ${resp.take(300)}")
            return org.json.JSONObject(resp).optString("claude_code_session_url")
                .ifBlank { "started" }
        } finally {
            conn.disconnect()
        }
    }
}
