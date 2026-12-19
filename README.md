# Blackbox — Verifiable Digital Evidence Timeline & Contradiction Engine

> **Surakshit Bharat Innovation Challenge — Final Project Blueprint & Technical Specification**  
> **One-line pitch:** *Blackbox turns scattered, messy digital evidence (chats, SMS, PDFs, logs, sensors, and metadata) into one SHA-256-locked, timezone-verified timeline — flagging real contradictions and honest uncertainties for officer verification before using AI to draft a source-cited Case Study & investigative narrative.*

---

## Quick Facts

| Attribute | Specification |
|---|---|
| **Core Problem** | Frontline police & Investigating Officers (IOs) manually reconcile fragmented digital evidence across incompatible formats and timezones, facing heavy FSL backlogs and strict Section 63 BSA (2023) integrity requirements. |
| **Core Pipeline** | Raw Input → Read-Only SHA-256 Vault → Hybrid `.ipynb` / Python Engine (Online LLM ↔ Offline Fallback) → Timezone Alignment → Deterministic Contradiction Engine → Human Verification → AI Case-Study Builder |
| **Core Evidence Formats (MVP)** | 5 structured & unstructured formats: `.txt` (chats), `.csv` (SMS/sensors/ledgers), `.jsonl` (system/app logs), `.pdf` (documents + metadata), `.json`/`.jpg` (media/EXIF metadata) |
| **AI Strategy** | **Hybrid** — Pre-trained AI/LLM handles messy language & narrative drafting; deterministic Python handles hashing, timezones, math, citations, and contradiction rules. |
| **Privacy & Data** | 100% synthetic Indian-context data • Zero real PII • Zero real credentials in code, slides, or external APIs |
| **Offline Resilience** | Automatic local fallback (`Online LLM / Ollama` ↔ `Offline Regex + dateparser + Rule Engine`) if Wi-Fi or an API drops |
| **Legal Positioning** | Station-level triage & **draft Section 63 BSA (2023)-aligned** evidence packaging — *never* replaces FSL forensic imaging or judicial admissibility rulings |

---

## 1. The Problem We Are Solving

Modern cyber-fraud, insider-threat, and criminal cases depend on digital footprints split across incompatible sources — WhatsApp chats, bank SMS, UTC server logs, PDF statements, office badge/GPS sensors, and photo metadata.

### Why This Is Urgent in India
- **Severe Lab & Cyber-Cell Backlogs:** Centralized Forensic Science Labs (FSLs) are overloaded, forcing frontline officers to wait months for correlations while *BNSS* imposes tighter chargesheet timelines.
- **Section 63, Bharatiya Sakshya Adhiniyam (BSA), 2023:** Replaced Section 65B of the Indian Evidence Act. It emphasizes **cryptographic hash values (e.g., SHA-256)** and strict chain-of-custody records — defense counsels routinely challenge missing hashes or misaligned timestamps.
- **Tool & Skill Gap:** Commercial forensic suites (e.g., Cellebrite, Magnet AXIOM) stay in state labs due to licensing cost; station officers resort to error-prone manual spreadsheets.
- **Why Plain Chatbots Fail on Evidence:** Pasting case files into raw ChatGPT risks **hallucinated timestamps, lost citations, broken chain of custody, silent timezone errors, and leaked sensitive data**.

### How Blackbox Helps Police
Blackbox gives frontline officers a **single, auditable, offline-capable workspace** that locks originals read-only, aligns every event onto one IST/UTC timeline, highlights both **high-confidence contradictions** and **low-confidence uncertainties**, keeps the **officer in full control** of every verdict, and *only then* asks AI to generate a **source-cited Case Study & investigative story**.

---

## 2. Digital Evidence Types & Scope Discipline

Judges explicitly warn against spreading thin across unfinished extras. Below is the complete 8-category taxonomy of digital evidence, clearly separating what **Core MVP** handles vs. what stays in **Future / Lab Scope**.

| # | Evidence Category | Examples | MVP File Formats | Scope |
|---|---|---|---|---|
| **1** | **Communication** | WhatsApp/chat exports, SMS alerts, call logs (CDR), email headers (`.eml`) | `.txt`, `.csv` | **IN SCOPE (Core)** |
| **2** | **Documents & Files** | Witness statements, FIR drafts, invoices, bank statements, PDF metadata (`CreationDate`, `ModDate`, author) | `.pdf` | **IN SCOPE (Core)** |
| **3** | **System, App & Network Logs** | Login/auth events, IP logs, API audit trails, cloud timestamps (often UTC or missing `Z`) | `.jsonl`, `.csv` | **IN SCOPE (Core)** |
| **4** | **Financial & Transaction Records** | UPI/NEFT/IMPS SMS alerts, bank CSV ledgers, payment receipts | `.csv`, `.txt` | **IN SCOPE (Core)** |
| **5** | **Sensor, IoT & Physical-Digital** | Office RFID/badge swipes, GPS pings, FASTag/toll logs, CCTV motion logs | `.csv` | **IN SCOPE (Core)** |
| **6** | **Media & Metadata** | Photo/screenshot EXIF timestamps, camera/device model, editing software tags | `.json`, `.jpg` (EXIF) | **IN SCOPE (Core)** |
| **7** | **Device & Storage Artifacts** | Raw disk/phone bit-stream images, RAM dumps, deleted file carving, SQLite DBs | `.E01`, `.dd`, `.raw` | *Future / FSL Lab* |
| **8** | **Deep Media Forensics** | Frame-level deepfake detection, raw CCTV video CV analysis, voice cloning | `.mp4`, `.wav` | *Future / Specialized* |

> **Core MVP Commitment:** Deep, reliable end-to-end processing of the **5 lightweight, text/metadata formats** spanning Categories 1–6 — zero fragile half-built extras.

---

## 3. System Architecture & End-to-End Pipeline

```mermaid
flowchart LR
    A["1. Raw Evidence\n(.pdf, .txt, .csv,\n.jsonl, .json/.jpg)"] --> B["2. Read-Only Vault\nSHA-256 + Audit\nHash Chain"]
    B --> C["3. Stage-1 Scanner\n& Format Router\n(File-Type Adapters)"]
    C --> D["4. Hybrid .ipynb /\nPython Pipeline\n(Online ↔ Offline)"]
    D --> E["5. Timezone & Event\nNormalizer\n(raw + TZ + UTC/IST)"]
    E --> F["6. Deterministic\nContradiction &\nUncertainty Engine"]
    F --> G["7. Officer Review UI\nInspect · Confirm ·\nCorrect · Reject"]
    G --> H["8. AI Case-Study &\nStory Builder +\nDraft Sec. 63 Report"]
```

### Stage-by-Stage Pipeline & Tech Stack

| Stage | Purpose | Output | Primary Tech | Type |
|---|---|---|---|---|
| **1. Ingest & Vault** | Copies originals into read-only `vault/`, computes **SHA-256**, records entry in append-only hash-chained ledger (`prevHash → currHash`). | Locked original copy + hash manifest | Python `hashlib`, `os.chmod`, **SQLite** | Deterministic |
| **2. Scanner & Router** | Inspects extension/MIME/magic bytes and dispatches each file to its parser without altering raw content. | Raw items with `fileName`, `recordId`, `page`/`line`, `charSpan` | `csv`, `json`, **PyMuPDF (`fitz`)**, **Pillow/`exifread`** | Deterministic |
| **3. Preprocessing** | Cleans Unicode, flags OCR noise, detects date-format ambiguity (`DD/MM` vs `MM/DD`), tags Hinglish/slang hints. | Normalized raw records + quality flags | Python regex, `unicodedata`, `rapidfuzz` | Deterministic |
| **4. Hybrid Extractor** | Extracts `(actor, action, location, mentionedTime, quote, confidence)`. Auto-switches offline on Wi-Fi/API failure. | Structured candidate events + `engineUsed` | **Offline:** regex + `dateparser` + rules<br>**Online/Local:** **Ollama** (`qwen2.5:3b`/`llama3.2:3b`) or optional Gemini API | Hybrid AI + Rules |
| **5. Timezone Aligner** | Maps every event to one canonical schema; retains `rawTimestamp` + `sourceTZ` alongside `utcTimestamp` & `IST (+05:30)`. | Unified timeline + **Unplaced / Uncertain** lane | Python `zoneinfo`, `datetime`, `python-dateutil` | Deterministic |
| **6. Contradiction Engine** | Detects alibi vs. badge/GPS clashes, claimed "no-device" activity, PDF `ModDate`/EXIF diffs, and pre-incident missing-TZ logs. | Flagged conflict cards + `confidence` + `uncertaintyReason` | Pure Python rule engine + `rapidfuzz` | Deterministic |
| **7. Human-in-the-Loop UI** | 4 focused views: **Vault**, **Timeline & Flags**, **Benchmark & Integrity**, **Case Story & Report**. | Officer decisions (**Confirm / Correct / Reject**) saved immutably | **React + Vite + Tailwind**, `lucide-react`, **FastAPI** | Human + Audit |
| **8. AI Case-Study Builder** | Sends **only verified evidence graph** (confirmed facts + separated false alarms + unplaced gaps) to LLM/offline template to build the full case narrative. | Draft **Case Study**, chronological story, leads & **Section 63-aligned** `.html`/`.pdf`/`.json` | **Ollama** / LLM + offline `Jinja2` deterministic template fallback | Grounded AI |

### Why Hybrid AI Beats Pure ML or Pure LLM
- **No scratch ML training needed:** Training a custom forensic model requires thousands of real labeled cases (unavailable and disallowed under privacy rules).
- **Zero hallucinated math or custody:** Cryptographic hashes, timezone arithmetic, line numbers, and conflict rules run in deterministic Python.
- **AI strictly where language is messy:** Used for extracting structured events from free-text PDFs/chats and drafting readable investigative narratives **after** human verification.

---

## 4. The Hybrid Model Jupyter Notebook (`blackbox_hybrid_pipeline.ipynb`)

A dedicated, transparent notebook — `notebooks/blackbox_hybrid_pipeline.ipynb` — implements and demonstrates the complete **Hybrid Evidence Processing Pipeline** cell-by-cell for teachers, judges, and forensic reproducibility.

### Notebook Stage Flow

| Cell Block | Stage Name | Key Operation |
|---|---|---|
| **Stage 0** | Environment & Mode Control | Loads config, sets `MODE = "AUTO" \| "ONLINE_LLM" \| "OFFLINE_RULES"`, initializes read-only vault path, verifies no API keys are hardcoded. |
| **Stage 1** | File-Type Scanner & Router | Scans input case folder, verifies SHA-256 checksums, classifies every file (`.pdf`, `.txt`, `.csv`, `.jsonl`, `.json`/`.jpg`), logs unknown/unsupported files safely without crashing. |
| **Stage 2** | Format-Specific Parsing | Runs dedicated adapters (PyMuPDF for PDF text + `ModDate`/`CreationDate`, chat regex for WhatsApp timestamps, CSV/JSONL row reader, EXIF extractor) preserving exact `fileName`, `recordId`, `page`/`line`, and `rawQuote`. |
| **Stage 3** | Preprocessing & Alignment | Normalizes Unicode/whitespace, detects OCR noise or ambiguous dates (`04/05/2026`), flags relative Hinglish expressions (`kal subah`), and prepares clean text chunks. |
| **Stage 4** | Hybrid Extraction Engine | Dispatches unstructured chunks to **LLM / local Ollama** (strict JSON schema prompt) when available; automatically falls back to **regex + `dateparser` + rule templates** offline. Records `engineUsed` and extraction `confidence`. |
| **Stage 5** | Canonical Schema & TZ Alignment | Standardizes all structured & unstructured events into one JSON schema, converts explicit timestamps to UTC & `IST (+05:30)`, isolates missing-TZ or undated entries into **Unplaced / Uncertain**. |
| **Stage 6** | Contradiction Detection & Export | Runs deterministic conflict checks (location/time overlap, PDF metadata skew, missing-TZ chronology anomaly), exports `events.json`, `flags.json`, `benchmark_report.json`, and feeds **Stage 8 (AI Case-Study Builder)**. |

### Canonical Event Schema (Single Shape for All 5 Formats)

```json
{
  "eventId": "EVT-0042",
  "sourceType": "system_log",
  "fileName": "app_login_log.jsonl",
  "recordId": "line-42",
  "pageOrLine": "L42",
  "sha256": "a3f9...c18e",
  "actor": "Emp_07",
  "action": "UPI_TRANSFER_50000",
  "location": "Device: Phone_A (IP 10.20.x.x - synthetic)",
  "rawTimestamp": "2026-12-12T15:44:00Z",
  "sourceTimezone": "UTC (+00:00)",
  "utcTimestamp": "2026-12-12T15:44:00Z",
  "istTimestamp": "2026-12-12 21:14:00 IST",
  "rawQuote": "{\"time\":\"2026-12-12T15:44:00Z\",\"user\":\"Emp_07\",\"event\":\"UPI_TRANSFER_50000\"}",
  "engineUsed": "deterministic_log_parser",
  "confidence": "HIGH",
  "uncertaintyReason": null,
  "triageBucket": "FLAGGED_CONFLICT"
}
```

### Offline Fallback Guarantee
| Capability | Online / Local Ollama Mode | Offline Rule Fallback (Wi-Fi Off) |
|---|---|---|
| SHA-256 Vault & Hash Chain | ✅ Full (100% local) | ✅ Full (100% local) |
| Structured Logs, SMS, Sensors, EXIF | ✅ Full (100% deterministic) | ✅ Full (100% deterministic) |
| Clean PDF/Chat Event Extraction | ✅ Higher recall (LLM reasoning) | ✅ Works via regex + `dateparser` + templates |
| Contradiction & Timezone Engine | ✅ Full (100% deterministic) | ✅ Full (100% deterministic) |
| Post-Review Case-Study Narrative | ✅ Rich natural-language draft | ✅ Structured template-based draft (cited) |

---

## 5. Complete Synthetic Use Case Walkthrough

**Case ID:** `SYN-2026-001` *(100% Synthetic)* — **Unauthorized ₹50,000 UPI Transfer from Company Phone (12 Dec 2026)**

### Raw Evidence Files Uploaded to Blackbox
1. **`witness_statement.pdf` (Page 1, Line 4)** — Suspect claims: *"I kept my phone at home in Pune after 9:00 PM IST and did not touch any banking app."* *(PDF metadata `ModDate` edited after signing time.)*
2. **`office_badge.csv` (Row 18)** — `2026-12-12 21:08:00+05:30 | Emp_07 | Main_Gate_EXIT | Kothrud_Office`
3. **`app_login_log.jsonl` (Line 42)** — `{"time":"2026-12-12T15:44:00Z", "user":"Emp_07", "event":"UPI_TRANSFER_50000", "device":"Phone_A"}` *(UTC)*
4. **`backup_email_log.csv` (Row 9)** — `2026-12-12 15:48:00 | System | RECEIPT_SENT | Emp_07` *(Timezone header missing)*
5. **`whatsapp_chat.txt` (Line 12)** — `Emp_07: "kal subah scene sorted hai"` *(Informal Hinglish, no explicit timestamp)*

### Unified IST-Normalized Timeline & Honest Flags

| Time (IST) | Source & Exact Citation | Extracted Event | Bucket / AI Flag |
|---|---|---|---|
| **21:00 IST** | `witness_statement.pdf` · p.1 L4 | Claims phone left at home; no app use | Baseline Claim |
| **21:08 IST** | `office_badge.csv` · row 18 | Swiped **out** of office gate (Kothrud) | **REAL CATCH (High)** — Contradicts "at home" claim |
| **21:14 IST** *(was `15:44Z`)* | `app_login_log.jsonl` · L42 | ₹50,000 UPI transfer on `Phone_A` | **REAL CATCH (High)** — Contradicts no-app claim |
| **15:48 (No TZ!)** | `backup_email_log.csv` · row 9 | Automated receipt email sent | **FALSE ALARM (Low / Uncertain)** — Looks 5.5 hrs early; TZ missing |
| **No timestamp** | `whatsapp_chat.txt` · L12 | *"kal subah scene sorted hai"* | **UNPLACED (Uncertain)** — Vague relative Hinglish phrase |

### Human-in-the-Loop Officer Resolution
- **Confirm Real Catch:** Officer clicks **Inspect Source** on the `21:14 IST` flag → compares `witness_statement.pdf` p.1 L4 side-by-side with `app_login_log.jsonl` L42 → clicks **Confirm**.
- **Reject False Alarm:** Officer clicks **Inspect Source** on the `15:48` anomaly → sees it is an automated server backup log recorded in UTC (`15:48 UTC = 21:18 IST`, **4 minutes after** transfer) → clicks **Reject (False Alarm)** with note: *"Missing TZ tag; verified UTC source."*
- **Correct / Leave Unplaced:** Officer leaves the Hinglish chat in **Unplaced / Uncertain** rather than allowing the AI to invent a timestamp. Any manual **Correct** action saves a new revision while preserving the original AI output and original raw file.
- **Re-run Safety:** Re-running AI extraction **never** overwrites confirmed, corrected, or rejected officer decisions.

---

## 6. Post-Verification AI Case-Study Builder & Chain of Custody

### Solving the Case & Building the Story From Scratch (Stage 8)
**After** all evidence is parsed, aligned, contradiction-checked, and **reviewed by the officer**, Blackbox sends the **structured, verified evidence graph** — *never unverified raw guesswork* — to the AI/LLM (or offline structured template generator) to produce a complete **Case Study & Investigative Narrative**.

| Generated Section | Content |
|---|---|
| **1. Case Overview** | Case ID, evidence inventory with SHA-256 hashes, total events processed, engine mode (`Online LLM` / `Offline Fallback`). |
| **2. Reconstructed Chronology** | End-to-end story built strictly from verified, IST/UTC-aligned events in chronological order. |
| **3. Confirmed Contradictions** | Plain-English explanation of verified conflicts with inline citations (`[fileName • p./L • timestamp]`). |
| **4. Dismissed False Alarms** | Transparent record of AI false alarms **rejected by the officer**, plus the officer's recorded reason. |
| **5. Uncertainties & Gaps** | Missing timestamps, unplaced Hinglish lines, OCR issues, and conflicting metadata left unresolved. |
| **6. Investigative Leads** | Suggested follow-up checks for the officer (e.g., verify server TZ config, request original bank/ISP logs via legal notice). |

**Strict Safety Guardrails on Stage 8:**
- **Mandatory Inline Citation Rule:** Every factual claim must cite an existing `eventId` + `fileName` + `page/line` + `timestamp`. Uncited claims are dropped.
- **No Legal Verdicts:** Outputs are strictly watermarked **"AI-Drafted Investigative Summary — Requires Officer Approval"** — never declares a suspect "guilty."
- **Offline Continuity:** If no LLM is reachable, a deterministic `Jinja2` report builder produces the exact same 6 cited sections offline.

### Tamper-Evident Chain of Custody (Section 63 BSA-Aligned Draft)
Every action forms a cryptographic hash chain inside SQLite:

`EntryHash[n] = SHA-256( EntryHash[n-1] + Action + Actor + TimestampUTC + TargetFileOrEventId + ReasonNote )`

- **Original Evidence Protection:** Uploaded files are copied once into `vault/` and set **read-only** (`chmod`). Processing only reads copies; originals are never modified.
- **One-Click Integrity Audit:** Clicking **Verify Custody Chain** recomputes SHA-256 of every vault file and walks the audit chain — immediately reporting `VALID` or pinpointing the exact `TAMPERED` entry.
- **Legal Disclaimer:** Supports *draft* Section 63 BSA (2023)-aligned hash manifests and logs for station triage; **does not** substitute for accredited FSL bit-stream imaging, hardware write-blockers, or formal statutory certification.

---

## 7. Honest Benchmark Plan & Credits

### Zero-Fake-Numbers Policy
No fabricated accuracy percentages are reported here. **Measured results remain marked `TBD — Pending benchmark.py Run`** until the ground-truth benchmark harness executes on the implemented MVP. Expected engineering ranges below are strictly **hypotheses**, kept separate from measured metrics.

### Three Synthetic Ground-Truth Test Packs
1. **`normal/` (Clean Pack):** Explicit ISO-8601/TZ timestamps, typed English PDFs, clean CSV/JSONL logs, clear seeded contradictions.
2. **`noisy/` (Missing/Noisy Pack):** Dropped TZ headers, simulated OCR typos, ambiguous `04/05/2026` dates, malformed CSV rows, intentional false-alarm triggers.
3. **`hard_hinglish/` (Struggle Pack):** Informal Hinglish/slang, sarcastic phrasing (*"ha bilkul maine kuch nahi kiya"*), relative times (`kal subah`), shared-device same-minute events.

### Benchmark Metrics Table (Template — Hypothesis vs. Measured)

| Evidence / Metric | Expected Range *(Hypothesis Only)* | Measured Result *(From `benchmark.py`)* |
|---|---|---|
| SHA-256 Custody & Line Citation Exactness | ~100% (deterministic code) | *TBD — Pending Run* |
| Clean Structured Logs (`normal/`) | ~95–100% F1 | *TBD — Pending Run* |
| Clean Typed English PDFs (`normal/`) | ~80–90% F1 | *TBD — Pending Run* |
| Noisy / Missing-TZ Logs (`noisy/`) | ~60–80% F1 *(intentional FP + Uncertain flags)* | *TBD — Pending Run* |
| Hinglish / Slang / Ambiguous (`hard_hinglish/`) | ~30–60% F1 *(honest known weakness)* | *TBD — Pending Run* |
| Contradiction Confusion Counts | TP / FP / FN / Precision / Recall / Unplaced | *TBD — Pending Run* |

### Attribution: External Work vs. Team-Built Work

| Category | Component | Source / Credit |
|---|---|---|
| **External Libraries** | API & UI | FastAPI, Uvicorn, React, Vite, Tailwind CSS, `lucide-react` |
| **External Parsers & Storage** | PDF / Time / Fuzzy / DB | PyMuPDF (`fitz`), Pillow/`exifread`, `dateparser`, `python-dateutil`, `zoneinfo`, `rapidfuzz`, SQLite, Jinja2 |
| **External AI Models (Optional)** | Local / Cloud LLM | Ollama local models (e.g., `qwen2.5:3b` / `llama3.2:3b`) or optional user-supplied Gemini API |
| **Synthetic Data** | Demo & Benchmark Packs | 100% synthetic team-generated mock evidence (zero real cases/PII) |
| **Built by Our Team** | Core Engineering | Read-only SHA-256 vault & hash-chained audit log • Format router & position-preserving adapters • `blackbox_hybrid_pipeline.ipynb` • Dual-mode online/offline extractor • Canonical IST/UTC event schema • Deterministic contradiction & false-alarm rules • HITL UI (Inspect/Confirm/Correct/Reject) • Grounded Stage-8 Case-Study Builder • Benchmark harness & Section 63 draft exporter |

---

## 8. Surakshit Bharat Judge Compliance, Limits & Pitch Script

### 10/10 Judge Requirement Checklist

| # | Judge Requirement | How Blackbox Meets It |
|---|---|---|
| **1** | One clear task end-to-end | Single live flow: Raw evidence → Vault → AI/Rule Pipeline → Timeline/Flags → Officer Check → Case Study Report. |
| **2** | Multiple sources & formats | Handles `.txt` chats, `.csv` SMS/sensors/ledgers, `.jsonl` logs, `.pdf` docs + metadata, `.json`/`.jpg` EXIF. |
| **3** | Clear timezone-aware timeline | Displays both `rawTimestamp + sourceTZ` and normalized `IST/UTC`; flags missing timestamps in **Unplaced**. |
| **4** | Real catch **AND** false alarm | Real Catch: PDF alibi vs. badge + UTC UPI transfer. False Alarm: `15:48` missing-TZ log (actually `21:18 IST`). |
| **5** | Preserve original (chain of custody) | Read-only `vault/` copy, SHA-256, append-only hash chain, exact `fileName`/`recordId`/`page`/`line` citations. |
| **6** | Human-in-the-Loop + uncertainty | **Inspect Source, Confirm, Correct, Reject** + explicit `Low/Medium/Uncertain` badges and reasons. |
| **7** | Honest benchmark | 3 ground-truth synthetic packs (clean, noisy, hard Hinglish); measured vs. expected strictly separated. |
| **8** | Synthetic data & offline fallback | Zero real PII/keys; one-click **Offline Mode** + auto-fallback if Wi-Fi/API drops. |
| **9** | Credit outside work | Dedicated attribution table separating libraries/models from team-built code. |
| **10** | Focused pitch structure | Matches the 5-step 4-minute script below. |

### Known Limitations & Real-World Deployment Needs
- **Known Limitations:** Struggles with sarcasm, coded Hinglish slang, heavily degraded/handwritten OCR, shared-device attribution, and multi-party identity resolution without verified KYC/IMEI data.
- **What Real-World Deployment Requires:** Accredited ISO/IEC 27037 seizure workflows, hardware write-blockers, formal Section 63 BSA (2023) legal sign-off, role-based access control (RBAC/SSO), air-gapped on-premise hosting, court-validated model benchmarking, and third-party security audits.

### 4-Minute Winning Pitch Flow
1. **Investigator's Problem (20s):** FSL backlogs + mixed timezones + Section 63 BSA hash requirements — why raw AI chatbots aren't safe for police.
2. **Sample Input & Custody Lock (30s):** Upload 5 synthetic files → show read-only copies and live SHA-256 hashes.
3. **Hybrid Processing & Offline Proof (45s):** Toggle **Offline Mode** (or drop Wi-Fi) → show IST/UTC timeline + exact citations.
4. **Human Check + Case Story (95s):** Confirm the **Real Catch** (`21:14 IST` UPI clash) → Reject the **False Alarm** (`15:48` missing-TZ log) → show **Unplaced** Hinglish chat → generate grounded **AI Case Study** with inline citations.
5. **Honest Benchmark & Deployment (50s):** Present normal/noisy/hard test metrics, known weaknesses, Section 63 BSA disclaimer, and real-world deployment needs.

---

## 9. Separate Future Add-Ons (Outside Core Hackathon MVP) & Repo Layout

> **Scope Notice:** The two items below are **separate, post-hackathon field add-ons** intentionally kept *outside* the core MVP demo so our team executes one digital-evidence workflow thoroughly without spreading thin.

### Add-On 1: RF-Shielded Evidence Transport Enclosure *(Passive Faraday Isolation)*
- **Operational Need:** When police seize an unlocked or powered smartphone, suspects can trigger remote wipes, cloud sync changes, or incoming messages that alter evidence before lab analysis.
- **Technical & Legal Implementation:** While often informally described as an "evidence-carrying jammer," **active RF jamming devices are legally restricted under Indian telecom regulations** and risk disrupting emergency/public networks. The standard, lawful forensic solution is a **multi-layer passive RF-shielded Faraday pouch/box** (aligned with ISO/IEC 27037 seizure guidelines) that blocks cellular, Wi-Fi, Bluetooth, and GPS signals passively during transit — ideally paired with tamper-evident seals and an intake SHA-256 handoff sheet.

### Add-On 2: Authorized Mobile Call-Log & SMS Extraction Companion Utility
- **Operational Need:** Station investigators frequently need clean, hash-sealed exports of call logs (CDR) and SMS records from a **victim's or suspect's device** to feed directly into Blackbox.
- **Legal & Ethical Implementation:** Built strictly as a **read-only, consent-based or warrant-authorized logical extraction utility** (using standard OS/ADB/platform backup interfaces on legally authorized, unlocked devices) — generating `.csv`/`.jsonl` exports plus immediate **SHA-256 hash manifests** at the moment of seizure. It **never** bypasses device locks, OS encryption, or access controls (locked/encrypted devices remain FSL hardware scope).

### Planned Repository Structure

```text
blackbox/
├── README.md                              # Complete project documentation
├── Blackbox_README.pdf                    # 9-page print-ready PDF blueprint
├── notebooks/
│   └── blackbox_hybrid_pipeline.ipynb     # Stage 0–6 hybrid scanner, aligner & detector
├── backend/
│   ├── main.py                            # FastAPI routes
│   ├── vault.py                           # Read-only copy, SHA-256 & hash-chained audit
│   ├── parsers/                           # pdf, chat/txt, csv/jsonl logs, exif/json
│   ├── extractor.py                       # Online LLM/Ollama ↔ Offline rule fallback
│   ├── normalizer.py                      # Canonical schema & IST/UTC TZ engine
│   ├── detector.py                        # Deterministic contradiction & false-alarm rules
│   ├── story_builder.py                   # Stage-8 grounded AI Case-Study generator
│   ├── benchmark.py                       # 3-pack ground-truth evaluator (TP/FP/FN)
│   └── report.py                          # Section 63 BSA-aligned draft exporter
├── data/
│   ├── case_demo/                         # 100% synthetic demo pack (5 files)
│   └── benchmarks/                        # normal/, noisy/, hard_hinglish/ + ground_truth.json
├── vault/                                 # Runtime read-only locked evidence copies
└── frontend/                              # React + Vite + Tailwind (4 focused views)
```

---

*Built for the **Surakshit Bharat Innovation Challenge** — **Blackbox** uses AI to read messy evidence and draft cited narratives, deterministic math to preserve integrity and catch conflicts, and keeps the human investigator in final command.*
