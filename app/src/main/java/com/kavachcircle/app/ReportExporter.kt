package com.kavachcircle.app

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Exports a print-ready HTML Forensic Case Brief or JSON evidence bundle with SHA-256 hashes,
 * timeline reconstruction, confirmed vs rejected findings, AI draft summary, and limitations.
 */
object ReportExporter {

    private fun esc(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun shareHtmlReport(c: Context, fc: ForensicCase, audit: List<AuditEntry>) {
        val dir = File(c.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "BLACKBOX_${fc.code}_report.html")
        val bench = ForensicsEngine.runBenchmark(listOf(fc))
        val html = buildString {
            append("<!doctype html><html><head><meta charset='utf-8'>")
            append("<meta name='viewport' content='width=device-width,initial-scale=1'>")
            append("<title>BLACKBOX Forensic Report - ${esc(fc.code)}</title>")
            append("<style>body{font-family:Poppins,system-ui,sans-serif;background:#f4f6fb;color:#0f172a;padding:24px;line-height:1.5;max-width:920px;margin:auto}")
            append(".card{background:#fff;border-radius:16px;padding:18px 20px;margin:14px 0;box-shadow:0 2px 10px rgba(15,23,42,.06)}")
            append(".hero{background:linear-gradient(135deg,#0f1f4b,#4f46e5);color:#fff;border-radius:20px;padding:24px}")
            append("table{width:100%;border-collapse:collapse;font-size:13px}th,td{padding:8px 10px;border-bottom:1px solid #e2e8f0;text-align:left;vertical-align:top}")
            append(".pill{display:inline-block;padding:2px 8px;border-radius:999px;font-size:11px;font-weight:700}")
            append(".high{background:#fdecef;color:#b91c1c}.med{background:#fef3dc;color:#b45309}.unc{background:#eef2ff;color:#4338ca}.ok{background:#e5f7f1;color:#065f46}")
            append("code{font-family:monospace;font-size:11.5px;background:#f1f5f9;padding:2px 5px;border-radius:6px}</style></head><body>")

            append("<div class='hero'><div style='font-size:11px;letter-spacing:.1em;opacity:.85'>BLACKBOX · SURAKSHIT BHARAT DIGITAL EVIDENCE REPORT</div>")
            append("<h1 style='margin:6px 0'>${esc(fc.code)} — ${esc(fc.title)}</h1>")
            append("<p style='margin:4px 0;opacity:.9'>${esc(fc.summary)}</p>")
            append("<p style='font-size:12px;opacity:.85'>Officer: ${esc(fc.officerBadge)} · Synthetic Data: ${fc.isSynthetic} · Generated: ${ForensicsEngine.formatFull(System.currentTimeMillis(), false)}</p></div>")

            if (fc.aiBrief.isNotBlank()) {
                append("<div class='card'><h2>AI-Assisted Investigator Brief <span class='pill unc'>DRAFT — VERIFY SOURCE</span></h2>")
                append("<p style='white-space:pre-wrap'>${esc(fc.aiBrief)}</p>")
                append("<p style='font-size:12px;color:#64748b'>Provider: ${esc(fc.aiBriefMeta)}</p></div>")
            }

            append("<div class='card'><h2>Findings & Human Review</h2>")
            append("<p>True Issues: <b>${bench.truePositives}</b> · Remaining Unrejected False Alarms: <b>${bench.falsePositives}</b></p>")
            append("<table><tr><th>ID</th><th>Confidence</th><th>Finding</th><th>Citations</th><th>Review</th></tr>")
            fc.findings.forEach { f ->
                val cls = when (f.level) {
                    ConfidenceLevel.HIGH -> "high"
                    ConfidenceLevel.MEDIUM -> "med"
                    ConfidenceLevel.UNCERTAIN -> "unc"
                }
                val rCls = when (f.reviewState) {
                    ReviewState.CONFIRMED -> "ok"
                    ReviewState.REJECTED -> "high"
                    ReviewState.PENDING -> "unc"
                }
                append("<tr><td><b>${esc(f.id)}</b></td><td><span class='pill $cls'>${f.level.label} ${f.confidencePct}%</span></td>")
                append("<td><b>${esc(f.title)}</b><br>${esc(f.explanation)}<br><small style='color:#64748b'>Limit: ${esc(f.uncertaintyNote)}</small>")
                if (f.reviewerNote.isNotBlank()) append("<br><small><b>Officer Note:</b> ${esc(f.reviewerNote)}</small>")
                append("</td><td>${esc(f.citedIds.joinToString(", "))}</td><td><span class='pill $rCls'>${esc(f.reviewState.label)}</span></td></tr>")
            }
            append("</table></div>")

            append("<div class='card'><h2>Preserved Timeline & Chain of Custody (SHA-256)</h2>")
            append("<table><tr><th>ID</th><th>Source</th><th>UTC Time</th><th>Event</th><th>Hash</th></tr>")
            fc.records.sortedBy { if (it.timestampUtcMs == 0L) Long.MAX_VALUE else it.timestampUtcMs }.forEach { r ->
                append("<tr><td><b>${esc(r.id)}</b></td><td>${esc(r.source.label)}<br><small>${esc(r.sourceFile)}:L${r.sourceLine}</small></td>")
                append("<td>${esc(r.rawTimeText)}</td><td><b>${esc(r.title)}</b><br><small>${esc(r.rawPayload)}</small></td>")
                append("<td><code>${esc(CryptoUtils.shortHash(r.sha256))}</code></td></tr>")
            }
            append("</table></div>")

            append("<div class='card'><h2>Known Limitations & Responsible Use</h2>")
            append("<ul><li>AI/LLM summaries are assistive drafts only and require human verification against the cited source record.</li>")
            append("<li>Indoor GPS pings with &le; 4 satellites can drift 30–60m and are intentionally flagged UNCERTAIN.</li>")
            append("<li>All built-in demo records are synthetic; no personal or real case data is included.</li></ul></div>")

            append("<div class='card'><h2>Audit Trail (Recent)</h2><table><tr><th>Time</th><th>Actor</th><th>Action</th><th>Hash</th></tr>")
            audit.take(15).forEach { a ->
                append("<tr><td>${ForensicsEngine.formatShort(a.timestampMs, false)}</td><td>${esc(a.actor)}</td>")
                append("<td><b>${esc(a.action)}</b> — ${esc(a.detail)}</td><td><code>${esc(CryptoUtils.shortHash(a.hash))}</code></td></tr>")
            }
            append("</table></div></body></html>")
        }
        file.writeText(html, Charsets.UTF_8)
        shareFile(c, file, "text/html", "BLACKBOX Report ${fc.code}")
    }

    fun shareJsonBundle(c: Context, fc: ForensicCase) {
        val dir = File(c.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "BLACKBOX_${fc.code}_bundle.json")
        val o = JSONObject().apply {
            put("tool", "BLACKBOX Forensic Platform")
            put("caseCode", fc.code)
            put("title", fc.title)
            put("synthetic", fc.isSynthetic)
            put("exportedAtUtc", ForensicsEngine.formatFull(System.currentTimeMillis(), true))
            put("records", JSONArray().apply {
                fc.records.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id)
                        put("source", r.source.code)
                        put("file", r.sourceFile)
                        put("line", r.sourceLine)
                        put("rawTime", r.rawTimeText)
                        put("rawPayload", r.rawPayload)
                        put("sha256", r.sha256)
                        put("prevHash", r.prevHash)
                    })
                }
            })
            put("findings", JSONArray().apply {
                fc.findings.forEach { f ->
                    put(JSONObject().apply {
                        put("id", f.id)
                        put("type", f.type)
                        put("confidencePct", f.confidencePct)
                        put("level", f.level.label)
                        put("citations", JSONArray(f.citedIds))
                        put("reviewState", f.reviewState.name)
                        put("reviewerNote", f.reviewerNote)
                    })
                }
            })
        }
        file.writeText(o.toString(2), Charsets.UTF_8)
        shareFile(c, file, "application/json", "BLACKBOX JSON ${fc.code}")
    }

    private fun shareFile(c: Context, file: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.fileprovider", file)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        c.startActivity(Intent.createChooser(i, title))
    }
}
