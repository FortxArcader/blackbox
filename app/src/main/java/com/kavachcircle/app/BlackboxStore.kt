package com.kavachcircle.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local JSON persistence for BLACKBOX: officer profile & PINs, preserved cases,
 * immutable evidence file copies, human review decisions, hash-chained audit trail,
 * AI provider configuration, and IoT endpoint settings.
 */
object BlackboxStore {
    private const val PREFS = "blackbox_prefs"
    private const val STATE_FILE = "blackbox_state_v1.json"

    const val AI_GROQ = "GROQ"
    const val AI_CUSTOM = "CUSTOM"
    const val AI_OFFLINE = "OFFLINE"

    private const val SECRET_GROQ_KEY = "groq_api_key"
    private const val SECRET_CUSTOM_KEY = "custom_api_key"

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ------------------------------------------------------------------ officer auth

    fun officerName(c: Context): String = p(c).getString("officer_name", "") ?: ""
    fun officerBadge(c: Context): String = p(c).getString("officer_badge", "") ?: ""
    fun setOfficer(c: Context, name: String, badge: String) {
        p(c).edit().putString("officer_name", name.trim()).putString("officer_badge", badge.trim()).apply()
    }

    private fun salt(c: Context): String {
        var s = p(c).getString("pin_salt", "") ?: ""
        if (s.isEmpty()) {
            s = CryptoUtils.randomSalt()
            p(c).edit().putString("pin_salt", s).apply()
        }
        return s
    }

    fun isSetupComplete(c: Context): Boolean =
        officerName(c).isNotEmpty() && (p(c).getString("pin_main", "") ?: "").isNotEmpty()

    fun setPins(c: Context, mainPin: String, duressPin: String) {
        val s = salt(c)
        val ed = p(c).edit().putString("pin_main", CryptoUtils.hashPin(s, mainPin))
        if (duressPin.length == 4 && duressPin != mainPin) {
            ed.putString("pin_duress", CryptoUtils.hashPin(s, duressPin))
        } else {
            ed.remove("pin_duress")
        }
        ed.apply()
    }

    /** Returns 0 = wrong, 1 = officer PIN, 2 = covert duress PIN. */
    fun checkPin(c: Context, pin: String): Int {
        val h = CryptoUtils.hashPin(salt(c), pin)
        val main = p(c).getString("pin_main", null)
        val duress = p(c).getString("pin_duress", null)
        return when {
            main != null && h == main -> 1
            duress != null && h == duress -> 2
            else -> 0
        }
    }

    // ------------------------------------------------------------------ AI & IoT settings

    fun aiProvider(c: Context): String = p(c).getString("ai_provider", AI_GROQ) ?: AI_GROQ
    fun setAiProvider(c: Context, v: String) = p(c).edit().putString("ai_provider", v).apply()

    fun groqModel(c: Context): String = p(c).getString("groq_model", "llama-3.3-70b-versatile") ?: "llama-3.3-70b-versatile"
    fun setGroqModel(c: Context, m: String) = p(c).edit().putString("groq_model", m.trim()).apply()

    fun groqKey(c: Context): String = SecretStore.get(c, SECRET_GROQ_KEY)
    fun setGroqKey(c: Context, key: String) = SecretStore.put(c, SECRET_GROQ_KEY, key)

    fun customEndpoint(c: Context): String = p(c).getString("custom_url", "") ?: ""
    fun setCustomEndpoint(c: Context, url: String) = p(c).edit().putString("custom_url", url.trim()).apply()

    fun customModel(c: Context): String = p(c).getString("custom_model", "blackbox-local-v1") ?: "blackbox-local-v1"
    fun setCustomModel(c: Context, m: String) = p(c).edit().putString("custom_model", m.trim()).apply()

    fun customKey(c: Context): String = SecretStore.get(c, SECRET_CUSTOM_KEY)
    fun setCustomKey(c: Context, key: String) = SecretStore.put(c, SECRET_CUSTOM_KEY, key)

    fun iotEndpoint(c: Context): String = p(c).getString("iot_url", "http://192.168.4.1") ?: "http://192.168.4.1"
    fun setIotEndpoint(c: Context, url: String) = p(c).edit().putString("iot_url", url.trim()).apply()

    fun iotSimulator(c: Context): Boolean = p(c).getBoolean("iot_sim", true)
    fun setIotSimulator(c: Context, sim: Boolean) = p(c).edit().putBoolean("iot_sim", sim).apply()

    fun activeCaseId(c: Context): String = p(c).getString("active_case_id", "") ?: ""
    fun setActiveCaseId(c: Context, id: String) = p(c).edit().putString("active_case_id", id).apply()

    fun showUtc(c: Context): Boolean = p(c).getBoolean("show_utc", false)
    fun setShowUtc(c: Context, utc: Boolean) = p(c).edit().putBoolean("show_utc", utc).apply()

    // ------------------------------------------------------------------ preserved file copies

    fun preserveCopy(c: Context, caseId: String, fileName: String, content: String): String {
        val dir = File(c.applicationContext.filesDir, "evidence/$caseId")
        if (!dir.exists()) dir.mkdirs()
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val out = File(dir, "${System.currentTimeMillis()}_$safeName")
        out.writeText(content, Charsets.UTF_8)
        return out.name
    }

    // ------------------------------------------------------------------ cases + audit state

    private var cachedCases: MutableList<ForensicCase>? = null
    private var cachedAudit: MutableList<AuditEntry>? = null

    private fun stateFile(c: Context) = File(c.applicationContext.filesDir, STATE_FILE)

    @Synchronized
    private fun ensureLoaded(c: Context) {
        if (cachedCases != null && cachedAudit != null) return
        val cases = ArrayList<ForensicCase>()
        val audit = ArrayList<AuditEntry>()
        val f = stateFile(c)
        if (f.exists()) {
            try {
                val root = JSONObject(f.readText(Charsets.UTF_8))
                val cArr = root.optJSONArray("cases") ?: JSONArray()
                for (i in 0 until cArr.length()) {
                    cases.add(decodeCase(cArr.getJSONObject(i)))
                }
                val aArr = root.optJSONArray("audit") ?: JSONArray()
                for (i in 0 until aArr.length()) {
                    val o = aArr.getJSONObject(i)
                    audit.add(
                        AuditEntry(
                            timestampMs = o.optLong("t"),
                            actor = o.optString("actor"),
                            action = o.optString("action"),
                            detail = o.optString("detail"),
                            hash = o.optString("hash")
                        )
                    )
                }
            } catch (_: Exception) {
                cases.clear()
                audit.clear()
            }
        }
        if (cases.isEmpty()) {
            val seeds = SyntheticCases.buildAll(officerBadge(c).ifBlank { "IO-104" })
            cases.addAll(seeds)
            val genesis = AuditEntry(
                System.currentTimeMillis(),
                "SYSTEM",
                "WORKSPACE_INIT",
                "Loaded ${seeds.size} synthetic Surakshit Bharat benchmark cases.",
                CryptoUtils.sha256("GENESIS|BLACKBOX")
            )
            audit.add(genesis)
            cachedCases = cases
            cachedAudit = audit
            if (activeCaseId(c).isEmpty()) setActiveCaseId(c, seeds.first().id)
            save(c)
            return
        }
        cachedCases = cases
        cachedAudit = audit
        if (activeCaseId(c).isEmpty() || cases.none { it.id == activeCaseId(c) }) {
            setActiveCaseId(c, cases.first().id)
        }
    }

    @Synchronized
    fun cases(c: Context): MutableList<ForensicCase> {
        ensureLoaded(c)
        return cachedCases!!
    }

    @Synchronized
    fun activeCase(c: Context): ForensicCase {
        val list = cases(c)
        val id = activeCaseId(c)
        return list.firstOrNull { it.id == id } ?: list.first()
    }

    @Synchronized
    fun auditLog(c: Context): List<AuditEntry> {
        ensureLoaded(c)
        return cachedAudit!!.toList()
    }

    @Synchronized
    fun addAudit(c: Context, action: String, detail: String, actorOverride: String? = null) {
        ensureLoaded(c)
        val prev = cachedAudit!!.firstOrNull()?.hash ?: "GENESIS"
        val actor = actorOverride ?: officerBadge(c).ifBlank { officerName(c).ifBlank { "OFFICER" } }
        val ts = System.currentTimeMillis()
        val h = CryptoUtils.sha256("$prev|$ts|$actor|$action|$detail")
        cachedAudit!!.add(0, AuditEntry(ts, actor, action, detail, h))
        while (cachedAudit!!.size > 80) cachedAudit!!.removeAt(cachedAudit!!.lastIndex)
        save(c)
    }

    @Synchronized
    fun save(c: Context) {
        val cs = cachedCases ?: return
        val au = cachedAudit ?: return
        try {
            val root = JSONObject()
            val cArr = JSONArray()
            cs.forEach { cArr.put(encodeCase(it)) }
            root.put("cases", cArr)
            val aArr = JSONArray()
            au.forEach {
                aArr.put(
                    JSONObject()
                        .put("t", it.timestampMs)
                        .put("actor", it.actor)
                        .put("action", it.action)
                        .put("detail", it.detail)
                        .put("hash", it.hash)
                )
            }
            root.put("audit", aArr)
            val f = stateFile(c)
            val tmp = File(f.parentFile, "$STATE_FILE.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            tmp.renameTo(f)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun resetSyntheticCases(c: Context) {
        val seeds = SyntheticCases.buildAll(officerBadge(c).ifBlank { "IO-104" })
        cachedCases = seeds.toMutableList()
        setActiveCaseId(c, seeds.first().id)
        addAudit(c, "CASES_RESET", "Reloaded ${seeds.size} clean synthetic benchmark cases.")
    }

    @Synchronized
    fun wipeAll(c: Context) {
        p(c).edit().clear().apply()
        SecretStore.put(c, SECRET_GROQ_KEY, "")
        SecretStore.put(c, SECRET_CUSTOM_KEY, "")
        stateFile(c).delete()
        cachedCases = null
        cachedAudit = null
    }

    // ------------------------------------------------------------------ JSON codecs

    private fun encodeCase(fc: ForensicCase): JSONObject = JSONObject().apply {
        put("id", fc.id)
        put("code", fc.code)
        put("title", fc.title)
        put("summary", fc.summary)
        put("isSynthetic", fc.isSynthetic)
        put("createdAtMs", fc.createdAtMs)
        put("officerBadge", fc.officerBadge)
        put("groundTruthNote", fc.groundTruthNote)
        put("aiBrief", fc.aiBrief)
        put("aiBriefMeta", fc.aiBriefMeta)
        put("records", JSONArray().apply {
            fc.records.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("source", r.source.code)
                    put("sourceFile", r.sourceFile)
                    put("sourceLine", r.sourceLine)
                    put("ts", r.timestampUtcMs)
                    put("tz", r.originalTimezone)
                    put("rawTime", r.rawTimeText)
                    put("title", r.title)
                    put("detail", r.detail)
                    put("rawPayload", r.rawPayload)
                    put("sha256", r.sha256)
                    put("prevHash", r.prevHash)
                    put("intakeAt", r.intakeAtMs)
                    put("meta", JSONObject().apply {
                        r.metadata.forEach { (k, v) -> put(k, v) }
                    })
                })
            }
        })
        put("findings", JSONArray().apply {
            fc.findings.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id)
                    put("type", f.type)
                    put("title", f.title)
                    put("explanation", f.explanation)
                    put("confidencePct", f.confidencePct)
                    put("level", f.level.name)
                    put("citedIds", JSONArray().apply { f.citedIds.forEach { put(it) } })
                    put("uncertaintyNote", f.uncertaintyNote)
                    put("expected", f.expectedGroundTruth)
                    put("reviewState", f.reviewState.name)
                    put("reviewerNote", f.reviewerNote)
                    put("reviewedAtMs", f.reviewedAtMs)
                    put("aiDraftNote", f.aiDraftNote)
                })
            }
        })
    }

    private fun decodeCase(o: JSONObject): ForensicCase {
        val records = ArrayList<EvidenceRecord>()
        val rArr = o.optJSONArray("records") ?: JSONArray()
        for (i in 0 until rArr.length()) {
            val r = rArr.getJSONObject(i)
            val metaMap = LinkedHashMap<String, String>()
            val mo = r.optJSONObject("meta")
            if (mo != null) {
                val keys = mo.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    metaMap[k] = mo.optString(k)
                }
            }
            records.add(
                EvidenceRecord(
                    id = r.optString("id"),
                    source = EvidenceSource.fromCode(r.optString("source")),
                    sourceFile = r.optString("sourceFile"),
                    sourceLine = r.optInt("sourceLine"),
                    timestampUtcMs = r.optLong("ts"),
                    originalTimezone = r.optString("tz", "UTC"),
                    rawTimeText = r.optString("rawTime"),
                    title = r.optString("title"),
                    detail = r.optString("detail"),
                    rawPayload = r.optString("rawPayload"),
                    sha256 = r.optString("sha256"),
                    prevHash = r.optString("prevHash"),
                    metadata = metaMap,
                    intakeAtMs = r.optLong("intakeAt")
                )
            )
        }
        val findings = ArrayList<Finding>()
        val fArr = o.optJSONArray("findings") ?: JSONArray()
        for (i in 0 until fArr.length()) {
            val f = fArr.getJSONObject(i)
            val cIds = ArrayList<String>()
            val cArr = f.optJSONArray("citedIds") ?: JSONArray()
            for (j in 0 until cArr.length()) cIds.add(cArr.optString(j))
            findings.add(
                Finding(
                    id = f.optString("id"),
                    type = f.optString("type"),
                    title = f.optString("title"),
                    explanation = f.optString("explanation"),
                    confidencePct = f.optInt("confidencePct"),
                    level = try { ConfidenceLevel.valueOf(f.optString("level")) } catch (_: Exception) { ConfidenceLevel.MEDIUM },
                    citedIds = cIds,
                    uncertaintyNote = f.optString("uncertaintyNote"),
                    expectedGroundTruth = f.optString("expected"),
                    reviewState = ReviewState.fromName(f.optString("reviewState")),
                    reviewerNote = f.optString("reviewerNote"),
                    reviewedAtMs = f.optLong("reviewedAtMs"),
                    aiDraftNote = f.optString("aiDraftNote")
                )
            )
        }
        return ForensicCase(
            id = o.optString("id"),
            code = o.optString("code"),
            title = o.optString("title"),
            summary = o.optString("summary"),
            isSynthetic = o.optBoolean("isSynthetic", true),
            createdAtMs = o.optLong("createdAtMs"),
            officerBadge = o.optString("officerBadge"),
            records = records,
            findings = findings,
            groundTruthNote = o.optString("groundTruthNote"),
            aiBrief = o.optString("aiBrief"),
            aiBriefMeta = o.optString("aiBriefMeta")
        )
    }
}
