package com.epi.nfctester.trace

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy

/** JSON for session and trace files: pretty printed, snake case, stable key order (07 section 4). */
object SessionJson {
    val json: Json = Json {
        namingStrategy = JsonNamingStrategy.SnakeCase
        prettyPrint = true
        prettyPrintIndent = "  "
        explicitNulls = false
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(file: SessionFile): String = json.encodeToString(SessionFile.serializer(), file) + "\n"

    fun decode(text: String): SessionFile = json.decodeFromString(SessionFile.serializer(), text)
}
