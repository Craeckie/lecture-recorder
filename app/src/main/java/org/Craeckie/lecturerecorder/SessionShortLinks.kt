package org.Craeckie.lecturerecorder

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

// One remembered lecture session: the name from its short link
// (https://lt2srv.iar.kit.edu/webapi/shorten/<name>) and when it was last opened, so the
// list can show the most recently used session first.
data class SessionShortLink(val name: String, val lastOpened: Long)

// Pure name<->URL logic for the "list of sessions" feature -- see CaptureModes for the
// sibling pattern (a pure object plus a thin persistence wrapper). Kept separate from
// MainActivity so it is unit-testable off-device like CaptureModes and MicRoutingGate are.
object SessionShortLinks {
    const val DEFAULT_HOST = "lt2srv.iar.kit.edu"
    private const val PATH_PREFIX = "/webapi/shorten/"
    private const val APP_LINK_HOST = "lectureviewer.app.link"

    // Hosts running the same lecture-translator site: DEFAULT_HOST and any one-label subdomain
    // of lecture-translator.carnegie-ai.com. The label pattern is strict on purpose, because
    // the page that loads gets the microphone: a bare endsWith() would also accept
    // "evil.com\.lecture-translator...", which the WebView opens as evil.com.
    private val TENANT_HOST = Regex("""[a-z0-9-]+\.lecture-translator\.carnegie-ai\.com""")

    private fun isKnownHost(host: String) = host == DEFAULT_HOST || TENANT_HOST.matches(host)

    // A session is identified by a single string "id": the bare short-link name for
    // DEFAULT_HOST (so lists stored before there were other hosts stay valid),
    // "<host>/<name>" for any other host. A bare name typed by hand can never contain '/',
    // so the two forms cannot collide.

    private fun hostOf(url: String): String? {
        val rest = when {
            url.startsWith("https://") -> url.removePrefix("https://")
            url.startsWith("http://") -> url.removePrefix("http://")
            else -> return null
        }
        return rest.substringBefore('/').substringBefore('?').substringBefore('#')
    }

    // Accepts either a full https://<known host>/webapi/shorten/<name> URL or a bare
    // <name> typed/pasted by hand (taken as DEFAULT_HOST). Rejects everything else -- other
    // hosts, other paths on these hosts (in particular /present/<id>, which is deliberately
    // not collected: that id is what redactSessionIds strips, and a presenter page can't be
    // reopened after End Lecture anyway), and an empty name.
    //
    // Plain string parsing rather than android.net.Uri: this object is exercised by a bare
    // JVM unit test (SessionShortLinksTest), where Android framework classes throw
    // "not mocked" -- the same reason CaptureModes never touches one.
    fun nameFrom(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.contains("://")) {
            return trimmed.takeIf { it.isNotEmpty() && !it.contains('/') }
        }
        val host = hostOf(trimmed)?.takeIf(::isKnownHost) ?: return null
        val withoutScheme = trimmed.substringAfter("://")
        val slashIndex = withoutScheme.indexOf('/')
        val pathAndQuery = if (slashIndex < 0) "" else withoutScheme.substring(slashIndex)
        val path = pathAndQuery.substringBefore('?').substringBefore('#')
        if (!path.startsWith(PATH_PREFIX)) return null
        val name = path.removePrefix(PATH_PREFIX).trim('/')
        if (name.isEmpty() || name.contains('/')) return null
        return if (host == DEFAULT_HOST) name else "$host/$name"
    }

    fun urlFor(id: String): String {
        val host = id.substringBefore('/', missingDelimiterValue = "")
        return if (isKnownHost(host)) {
            "https://$host$PATH_PREFIX${id.substringAfter('/')}"
        } else {
            "https://$DEFAULT_HOST$PATH_PREFIX$id"
        }
    }

    private fun decode(s: String): String =
        try { java.net.URLDecoder.decode(s, "UTF-8") } catch (_: IllegalArgumentException) { s }

    // Turns whatever a link/share handed us into the URL the WebView should load, or null if
    // it is not ours. Accepts a known-host URL as is, and unwraps the lectureviewer.app.link
    // wrapper (Branch) via its link_record parameter -- no network call to Branch. Only the
    // known hosts are ever returned, so the wrapper cannot be used to open a foreign site.
    fun resolve(input: String): String? {
        val url = input.trim()
        val host = hostOf(url) ?: return null
        if (isKnownHost(host)) return url
        if (host != APP_LINK_HOST) return null
        val query = url.substringAfter('?', "").substringBefore('#')
        val record = query.split('&')
            .firstOrNull { it.startsWith("link_record=") }
            ?.removePrefix("link_record=")
            ?.let(::decode)
            ?.trim() ?: return null
        val target = if (record.contains("://")) record else "https://$record"
        val targetHost = hostOf(target) ?: return null
        return target.takeIf { isKnownHost(targetHost) && it.startsWith("https://") }
    }

    // First http(s) URL in a shared text blob, for the SEND filter.
    fun firstUrl(text: String): String? =
        Regex("""https?://[^\s<>"]+""").find(text)?.value

    // Pure: moves/inserts `name` to the front with lastOpened = now, deduplicated by name.
    // Takes and returns a plain list so the store (below) and tests can share this without
    // either depending on Android.
    fun remember(entries: List<SessionShortLink>, name: String, now: Long): List<SessionShortLink> {
        val rest = entries.filterNot { it.name == name }
        return listOf(SessionShortLink(name, now)) + rest
    }
}

// Persists the remembered session list across launches, the same shape as
// CaptureModePreference: one SharedPreferences file, JSON in a single string value. Exposes
// plain reads/writes rather than Compose state directly, so the composable holding the live
// list (shared by the start screen and the in-site chip) owns exactly one source of truth.
class SessionShortLinkStore(context: Context) {
    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<SessionShortLink> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                SessionShortLink(obj.getString("name"), obj.getLong("lastOpened"))
            }
        } catch (e: Exception) {
            Log.w(LOG_TAG, "Discarding unreadable session-link list: ${e.message}")
            emptyList()
        }
    }

    private fun save(entries: List<SessionShortLink>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(JSONObject().put("name", entry.name).put("lastOpened", entry.lastOpened))
        }
        prefs.edit().putString(KEY_ENTRIES, array.toString()).apply()
    }

    // Returns the updated list so the caller can push it straight into Compose state
    // without a second load().
    fun remember(name: String, now: Long = System.currentTimeMillis()): List<SessionShortLink> {
        val updated = SessionShortLinks.remember(load(), name, now)
        save(updated)
        Log.i(LOG_TAG, "Session short link remembered: $name")
        return updated
    }

    fun removeAll(names: Set<String>): List<SessionShortLink> {
        val updated = load().filterNot { it.name in names }
        save(updated)
        return updated
    }

    private companion object {
        const val PREFS_NAME = "session-links"
        const val KEY_ENTRIES = "entries"
    }
}
