package com.kavachcircle.app

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Three 100% synthetic digital evidence cases built for the Surakshit Bharat Innovation Challenge.
 * No real personal data, phone numbers, or actual case records are included anywhere.
 */
object SyntheticCases {
    private const val IST_OFFSET_MS = 19_800_000L // +05:30

    private fun utcMs(isoUtc: String): Long = try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(isoUtc)?.time ?: 0L
    } catch (_: Exception) { 0L }

    private fun formatIst(utc: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'IST'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT+05:30")
        }.format(Date(utc))

    private fun chain(
        list: MutableList<EvidenceRecord>,
        id: String,
        source: EvidenceSource,
        file: String,
        line: Int,
        utc: Long,
        tz: String,
        title: String,
        detail: String,
        raw: String,
        meta: Map<String, String> = emptyMap(),
        corruptHash: Boolean = false
    ) {
        val prev = list.lastOrNull()?.sha256 ?: "GENESIS"
        val realHash = CryptoUtils.chainHash(prev, id, file, raw)
        val storedHash = if (corruptHash) "deadbeef" + realHash.drop(8) else realHash
        val rawTime = if (utc == 0L) "MISSING_TIMESTAMP" else if (tz == "IST") formatIst(utc) else
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date(utc))
        list.add(
            EvidenceRecord(
                id = id,
                source = source,
                sourceFile = file,
                sourceLine = line,
                timestampUtcMs = utc,
                originalTimezone = tz,
                rawTimeText = rawTime,
                title = title,
                detail = detail,
                rawPayload = raw,
                sha256 = storedHash,
                prevHash = prev,
                metadata = meta
            )
        )
    }

    fun buildAll(officerBadge: String): List<ForensicCase> = listOf(
        caseCoercion(officerBadge),
        caseTampered(officerBadge),
        caseNoisyFalseAlarm(officerBadge)
    )

    /** Case A: Clean multi-source scam coercion chain + missing 11-min log gap. */
    private fun caseCoercion(badge: String): ForensicCase {
        val recs = ArrayList<EvidenceRecord>()
        chain(recs, "P-01", EvidenceSource.PHONE, "phone_events_synth.json", 4,
            utcMs("2026-12-20T15:00:00Z"), "IST",
            "Incoming VoIP call started", "Unknown caller labeled 'Fake CBI Desk' (synthetic).",
            "{\"event\":\"call_start\",\"caller\":\"SYNTH-UNKNOWN-01\",\"duration_sec\":1920}",
            mapOf("tag" to "CALL_START", "duration_min" to "32"))
        chain(recs, "I-01", EvidenceSource.IOT, "iot_blackbox_sd.csv", 12,
            utcMs("2026-12-20T15:02:10Z"), "UTC",
            "Hardware GPS checkpoint", "Device stationary at Sector 125 Demo Site (8 sats).",
            "12,2026-12-20T15:02:10Z,28.5442,77.3330,8,SEALED,SHOCK=0",
            mapOf("lat" to "28.5442", "lng" to "77.3330", "sats" to "8", "seal" to "SEALED"))
        chain(recs, "P-02", EvidenceSource.PHONE, "phone_events_synth.json", 11,
            utcMs("2026-12-20T15:24:00Z"), "IST",
            "Remote app opened during call", "AnyDesk launched while call P-01 was active.",
            "{\"event\":\"app_fg\",\"pkg\":\"com.anydesk.anydeskandroid\",\"on_call\":true}",
            mapOf("tag" to "REMOTE_APP", "app" to "AnyDesk"))
        chain(recs, "P-03", EvidenceSource.PHONE, "phone_events_synth.json", 17,
            utcMs("2026-12-20T15:28:30Z"), "IST",
            "Payment app opened during call", "Paytm opened 4m after AnyDesk session began.",
            "{\"event\":\"app_fg\",\"pkg\":\"net.one97.paytm\",\"on_call\":true}",
            mapOf("tag" to "PAYMENT_APP", "app" to "Paytm"))
        chain(recs, "D-01", EvidenceSource.DOC_SMS, "sms_bank_synth.csv", 2,
            utcMs("2026-12-20T15:29:45Z"), "IST",
            "Bank OTP SMS received", "Synthetic OTP alert arrived during live call.",
            "SYNTH-BANK,OTP 482910 for UPI transfer INR 50000 to SYN-ACC-99.",
            mapOf("tag" to "OTP", "amount" to "50000"))
        chain(recs, "D-02", EvidenceSource.DOC_SMS, "sms_bank_synth.csv", 3,
            utcMs("2026-12-20T15:30:20Z"), "IST",
            "UPI debit alert INR 50,000", "Transfer completed 35s after OTP arrival.",
            "SYNTH-BANK,A/C XXXX1234 debited INR 50000.00 Ref#SB88412.",
            mapOf("tag" to "DEBIT", "amount" to "50000"))
        chain(recs, "P-04", EvidenceSource.PHONE, "phone_events_synth.json", 24,
            utcMs("2026-12-20T15:32:00Z"), "IST",
            "Call ended", "Total duration: 32 minutes 00 seconds.",
            "{\"event\":\"call_end\",\"duration_sec\":1920}",
            mapOf("tag" to "CALL_END"))
        chain(recs, "I-02", EvidenceSource.IOT, "iot_blackbox_sd.csv", 19,
            utcMs("2026-12-20T15:46:30Z"), "UTC",
            "IoT tamper seal opened", "Enclosure reed switch triggered after 14m gap.",
            "19,2026-12-20T15:46:30Z,28.5443,77.3331,8,BREACHED,SHOCK=1",
            mapOf("lat" to "28.5443", "lng" to "77.3331", "sats" to "8", "seal" to "BREACHED", "shock" to "1"))

        val fc = ForensicCase(
            id = "case_sb_01",
            code = "SB-2026-01",
            title = "Digital Arrest Coercion Chain",
            summary = "Synthetic multi-source case combining phone events, bank SMS CSV, and IoT Blackbox seal telemetry.",
            isSynthetic = true,
            createdAtMs = utcMs("2026-12-20T15:50:00Z"),
            officerBadge = badge,
            records = recs,
            groundTruthNote = "Expected: Coercion sequence, 14m timeline gap, and IoT enclosure tamper."
        )
        ForensicsEngine.analyze(fc)
        return fc
    }

    /** Case B: Clock spoofing (+14m 20s) + edited CSV SHA-256 tamper + duplicate row. */
    private fun caseTampered(badge: String): ForensicCase {
        val recs = ArrayList<EvidenceRecord>()
        chain(recs, "I-01", EvidenceSource.IOT, "iot_rtc_anchor.csv", 5,
            utcMs("2026-12-21T09:00:00Z"), "UTC",
            "IoT GPS atomic UTC anchor", "Hardware GPS/RTC recorded checkpoint CP-2 at 09:00:00 UTC.",
            "5,2026-12-21T09:00:00Z,28.5450,77.3341,9,SEALED,CP=CP-2",
            mapOf("tag" to "CHECKPOINT", "cp" to "CP-2", "lat" to "28.5450", "lng" to "77.3341", "sats" to "9"))
        chain(recs, "P-01", EvidenceSource.PHONE, "device_clock_log.json", 8,
            utcMs("2026-12-21T09:14:20Z"), "IST",
            "Phone logged checkpoint CP-2", "Device clock claims 14:44:20 IST (shifted +14m 20s vs GPS!).",
            "{\"event\":\"checkpoint_scan\",\"cp\":\"CP-2\",\"device_tz\":\"IST\",\"phone_epoch_skew\":true}",
            mapOf("tag" to "CHECKPOINT", "cp" to "CP-2", "drift_ref" to "I-01"))
        chain(recs, "D-01", EvidenceSource.DOC_SMS, "bank_export_copy.csv", 4,
            utcMs("2026-12-21T09:20:00Z"), "IST",
            "Bank transfer row (modified copy)", "Synthetic row edited post-intake: amount changed 15000 -> 1500.",
            "4,2026-12-21T14:50:00,UPI_DEBIT,INR_1500,REF9012_EDITED",
            mapOf("tag" to "DEBIT", "amount" to "1500"),
            corruptHash = true)
        chain(recs, "D-02", EvidenceSource.DOC_SMS, "bank_export_copy.csv", 5,
            utcMs("2026-12-21T09:22:00Z"), "IST",
            "ATM withdrawal SMS", "INR 10,000 withdrawn at Demo ATM #4.",
            "SYNTH-ATM,WDL INR 10000 AT DEMO-ATM-4 REF7721",
            mapOf("tag" to "DUPLICATE_SRC", "sig" to "WDL_10000_DEMO4"))
        chain(recs, "D-03", EvidenceSource.DOC_SMS, "bank_export_copy.csv", 6,
            utcMs("2026-12-21T09:22:03Z"), "IST",
            "ATM withdrawal SMS (duplicate)", "Identical payload re-recorded 3s later.",
            "SYNTH-ATM,WDL INR 10000 AT DEMO-ATM-4 REF7721",
            mapOf("tag" to "DUPLICATE_SRC", "sig" to "WDL_10000_DEMO4"))

        val fc = ForensicCase(
            id = "case_sb_02",
            code = "SB-2026-02",
            title = "Clock Spoof & Edited CSV Tamper",
            summary = "Demonstrates detection of phone clock manipulation (+14m 20s), broken SHA-256 hash chain, and duplicate records.",
            isSynthetic = true,
            createdAtMs = utcMs("2026-12-21T09:40:00Z"),
            officerBadge = badge,
            records = recs,
            groundTruthNote = "Expected: SHA-256 tamper on D-01, +14m 20s clock drift (P-01 vs I-01), duplicate D-02/D-03."
        )
        ForensicsEngine.analyze(fc)
        return fc
    }

    /** Case C: Stress test with indoor GPS jitter (intentional FALSE ALARM) & missing timestamp. */
    private fun caseNoisyFalseAlarm(badge: String): ForensicCase {
        val recs = ArrayList<EvidenceRecord>()
        chain(recs, "I-01", EvidenceSource.IOT, "iot_indoor_test.csv", 3,
            utcMs("2026-12-21T11:00:00Z"), "UTC",
            "Indoor GPS ping #1", "Box placed indoors on lab table (weak signal, 3 sats).",
            "3,2026-12-21T11:00:00Z,28.54400,77.33300,3,SEALED",
            mapOf("lat" to "28.54400", "lng" to "77.33300", "sats" to "3", "indoor_test" to "true"))
        chain(recs, "I-02", EvidenceSource.IOT, "iot_indoor_test.csv", 4,
            utcMs("2026-12-21T11:00:30Z"), "UTC",
            "Indoor GPS ping #2 (drift)", "Weak multipath ping jumped ~49m with only 3 satellites.",
            "4,2026-12-21T11:00:30Z,28.54442,77.33318,3,SEALED",
            mapOf("lat" to "28.54442", "lng" to "77.33318", "sats" to "3", "indoor_test" to "true"))
        chain(recs, "D-01", EvidenceSource.DOC_SMS, "partial_export.txt", 7,
            0L, "UNKNOWN",
            "Corrupted SMS header", "Timestamp missing from exported backup line.",
            "RAW: ...msg='Account check OTP' [TS_CORRUPT]",
            mapOf("tag" to "MISSING_TS"))

        val fc = ForensicCase(
            id = "case_sb_03",
            code = "SB-2026-03",
            title = "Noisy Indoor Stress Test (False Alarm)",
            summary = "Intentionally noisy synthetic data showing how BLACKBOX flags uncertainty instead of overclaiming.",
            isSynthetic = true,
            createdAtMs = utcMs("2026-12-21T11:10:00Z"),
            officerBadge = badge,
            records = recs,
            groundTruthNote = "Expected: Missing timestamp is valid issue; indoor GPS drift is an intentional FALSE ALARM for human rejection."
        )
        ForensicsEngine.analyze(fc)
        return fc
    }
}
