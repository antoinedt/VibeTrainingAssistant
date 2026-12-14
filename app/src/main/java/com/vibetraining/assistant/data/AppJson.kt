package com.vibetraining.assistant.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

/**
 * The one JSON setup for the app's own files (Chicago log, activity list, plan changes,
 * custom bike workouts, gym files). Unknown fields are kept out of the way so older and
 * newer versions of a file still load.
 */
@OptIn(ExperimentalSerializationApi::class)
object AppJson {
    val compact: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }
    val pretty: Json = Json(compact) {
        prettyPrint = true
        prettyPrintIndent = "  "
    }
}
