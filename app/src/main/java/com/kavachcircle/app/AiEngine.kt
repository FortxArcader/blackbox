package com.kavachcircle.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Pluggable AI provider interface so BLACKBOX can seamlessly switch between:
 *   1. Groq Cloud (Llama 3.3 70B / 3.1 8B — free & fast)
 *   2. Custom / Local AI Model endpoint (Ollama, FastAPI, fine-tuned model)
 *   3. Offline deterministic forensics fallback (zero internet required)
 *
 * FUTURE ON-DEVICE MODEL HOOK:
 * Implement AiProvider using TensorFlow Lite / ONNX Runtime / MediaPipe LLM Inference
 * and register it inside AiEngine.activeProvider(context).
 */
interface AiProvider {
    val label: String
    fun isConfigured(): Boolean
    fun query(systemPrompt: String, userPrompt: String, timeoutMs: Int = 20_000): Result<String>
}

/** OpenAI-compatible chat completions provider (Groq free tier & custom local servers). */
class OpenAiCompatProvider(
    private val endpointUrl: String,
    private val modelName: String,
    private val apiKey: String,
    override val label: String,
    private val requireKey: Boolean = true
) : AiProvider {

    override fun isConfigured(): Boolean =
        endpointUrl.startsWith("http") && (!requireKey || apiKey.isNotBlank())

    override fun query(systemPrompt: String, userPrompt: String, timeoutMs: Int): Result<String> {
        return try {
            val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
            }
            val body = JSONObject().apply {
                put("model", modelName)
                put("temperature", 0.2)
                put("max_tokens", 550)
                put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                })
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(body.toString())
                it.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respText = if (stream != null) BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() } else ""
            if (code !in 200..299) {
                val msg = try {
                    JSONObject(respText).optJSONObject("error")?.optString("message").orEmpty()
                } catch (_: Exception) { "" }
                return Result.failure(RuntimeException("HTTP $code ${msg.ifBlank { respText.take(120) }}"))
            }
            val text = JSONObject(respText)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()
            if (text.isEmpty()) Result.failure(RuntimeException("Empty response from $label"))
            else Result.success(text)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

object AiEngine {
    private const val GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"
    private val pool = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun activeProvider(c: Context): AiProvider? = when (BlackboxStore.aiProvider(c)) {
        BlackboxStore.AI_GROQ -> OpenAiCompatProvider(
            endpointUrl = GROQ_URL,
            modelName = BlackboxStore.groqModel(c),
            apiKey = BlackboxStore.groqKey(c),
            label = "Groq · ${BlackboxStore.groqModel(c)}",
            requireKey = true
        )
        BlackboxStore.AI_CUSTOM -> OpenAiCompatProvider(
            endpointUrl = BlackboxStore.customEndpoint(c),
            modelName = BlackboxStore.customModel(c),
            apiKey = BlackboxStore.customKey(c),
            label = "Custom Model · ${BlackboxStore.customModel(c)}",
            requireKey = false
        )
        else -> null
    }

    fun providerBadge(c: Context): String = when (BlackboxStore.aiProvider(c)) {
        BlackboxStore.AI_GROQ ->
            if (BlackboxStore.groqKey(c).isNotBlank()) "Groq Ready" else "Needs Groq Key"
        BlackboxStore.AI_CUSTOM ->
            if (BlackboxStore.customEndpoint(c).startsWith("http")) "Custom Model" else "Set URL"
        else -> "Offline Only"
    }

    fun askCase(
        c: Context,
        fc: ForensicCase,
        question: String,
        onResult: (AiResponse) -> Unit
    ) {
        val appCtx = c.applicationContext
        val provider = activeProvider(appCtx)
        if (provider == null || !provider.isConfigured()) {
            onResult(ForensicsEngine.localQueryFallback(fc, question))
            return
        }
        val sys = buildSystemPrompt()
        val usr = buildCaseContext(fc) + "\n\nINVESTIGATOR QUESTION:\n$question"
        val start = System.currentTimeMillis()
        pool.execute {
            val res = provider.query(sys, usr)
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            val response = res.fold(
                onSuccess = { text ->
                    val cites = extractCitations(text, fc)
                    AiResponse(
                        answer = text,
                        citations = cites,
                        providerLabel = provider.label,
                        uncertaintyNote = "AI-assisted draft — verify every cited [Record ID] against the original preserved copy.",
                        isFallback = false,
                        latencyMs = elapsed
                    )
                },
                onFailure = { err ->
                    val fb = ForensicsEngine.localQueryFallback(fc, question)
                    fb.copy(
                        providerLabel = "Offline Fallback (${err.message?.take(42) ?: "unreachable"})",
                        latencyMs = elapsed
                    )
                }
            )
            main.post { onResult(response) }
        }
    }

    fun testConnection(c: Context, onResult: (Boolean, String) -> Unit) {
        val provider = activeProvider(c.applicationContext)
        if (provider == null) {
            onResult(true, "Offline mode active — deterministic forensics engine ready.")
            return
        }
        if (!provider.isConfigured()) {
            onResult(false, "Please enter a valid API key or custom endpoint URL first.")
            return
        }
        pool.execute {
            val start = System.currentTimeMillis()
            val res = provider.query(
                "Reply with exactly: OK",
                "Ping",
                timeoutMs = 12_000
            )
            val ms = System.currentTimeMillis() - start
            main.post {
                res.fold(
                    onSuccess = { onResult(true, "Connected to ${provider.label} in ${ms}ms") },
                    onFailure = { onResult(false, it.message ?: "Connection failed") }
                )
            }
        }
    }

    private fun buildSystemPrompt(): String =
        "You are BLACKBOX, an AI digital-evidence assistant for investigators in India. " +
            "Rules:\n" +
            "1. Answer ONLY using the preserved evidence records and deterministic findings provided.\n" +
            "2. ALWAYS cite exact record IDs in square brackets, e.g. [P-01], [D-02], [I-01].\n" +
            "3. If something is NOT present in the evidence, reply clearly: \"Not found in preserved evidence.\"\n" +
            "4. Explicitly state uncertainty, weak GPS signals, or possible false alarms.\n" +
            "5. Never accuse a person of guilt; stay factual, concise (max 6 short bullets), and easy to verify."

    private fun buildCaseContext(fc: ForensicCase): String = buildString {
        append("CASE: ${fc.code} — ${fc.title}\n")
        append("SYNTHETIC_DATA: ${fc.isSynthetic}\n")
        append("\nPRESERVED EVIDENCE RECORDS:\n")
        fc.records.take(35).forEach { r ->
            append("[${r.id}] ${r.source.code} | ${r.sourceFile}:L${r.sourceLine} | ${r.rawTimeText} | ${r.title} | RAW=${r.rawPayload}\n")
        }
        append("\nDETERMINISTIC FINDINGS:\n")
        fc.findings.forEach { f ->
            append("- ${f.id} (${f.type}, ${f.level.label} ${f.confidencePct}%, review=${f.reviewState.name}): ${f.title}. ${f.explanation} Citations=${f.citedIds.joinToString(",")}\n")
        }
    }

    private fun extractCitations(text: String, fc: ForensicCase): List<String> {
        val valid = fc.records.map { it.id }.toSet()
        return Regex("\\[([PDI]-\\d{2})]").findAll(text)
            .map { it.groupValues[1] }
            .filter { it in valid }
            .distinct()
            .toList()
    }
}
