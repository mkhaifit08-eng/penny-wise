# AI Integration Contract

**Status:** ACTIVE — implemented and verified (WP08-03 owner-accepted; limitations below are
part of the acceptance)
**Last verified:** 2026-12-09 @ `eaebd44` against source
(`service/AIHelper.java`, `advisor/ai/**`, `WP08_03_AIHELPER_F3_INTEGRATION_VERIFICATION_REPORT.md`)
**Authority:** WP09-01 decision register (owner decisions dated 2026-12-07), spec §20,
`WP09-01_REQUEST_SCOPE_POLICY.md`, `WP09-01_REQUEST_SCOPE_VALIDATOR_DESIGN.md`,
`WP09-01_REJECTED_REQUEST_LOGGING_DESIGN.md`.

---

## 1. Shared component boundary (unchanged)

`AIHelper.ask(String prompt)` is F1-owned and must remain unchanged and backward-compatible:
centralised access, `HttpURLConnection` transport, string JSON parsing (no JSON library),
credentials only from `config/config.txt` (`ILMU_API_KEY`), `AIServiceException` on failure,
no financial mutation, log-before-return. F3 never modifies `AIHelper`; integration is built
around it.

## 2. Transport abstraction

`AiTransportPort.ask(String)` is the single F3-side seam; the production adapter is
`AIHelperTransportAdapter` (direct delegation). Tests inject deterministic local-HTTP or
counting transports — never the real provider. Exactly one seam exists: only `IN_SCOPE`
requests reach it.

## 3. Request pipeline (PROP-ARCH five components)

```
AdvisoryFacade.requestGuidance
  → AdvisorySessionManager.requireActiveSession   (fail closed: null/blank/unknown/closed/superseded)
  → RequestScopeClassifier.classify               (deterministic; throws on null/blank/control chars)
      REJECTED_OUT_OF_SCOPE → RejectedRequestLogger (fail closed) → rejected result; NO transport
      CLARIFICATION_AMBIGUOUS / CLARIFICATION_MIXED_INTENT → clarification result; NO transport
      IN_SCOPE → prompt build → AiTransportPort.ask → response handling
```

- **SG-06:** deterministic Java rules classify first; ambiguous → clarification, never AI
  guessing.
- **SG-09 Option A:** coherent multi-question SSBT intents proceed together; independent
  intents → clarification; SSBT + unrelated → clarification; prohibited content rejects the
  whole request.
- **PROP-PROHIB:** safe + prohibited ⇒ `REJECTED_OUT_OF_SCOPE` with
  `REJECTED_NON_SCOPE_REQUEST` audit; on audit failure
  `RejectedRequestLoggingException` is thrown and `AIHelper` is never invoked.
- **SG-12-THRESH:** `MAX_INPUT_CHARS = 4,000`; >4,000 non-blank ⇒
  `INPUT_BOUND_EXCEEDED` (audited, no silent truncation); curated corpus ≥95% accuracy,
  zero mandatory false rejections, zero missed prohibited cases.
- **PROP-BOUND:** null/blank/malformed control characters → `AdvisoryValidationException`
  (unlogged); do not silently truncate input.

## 4. Session and consent bounds

- **PROP-SESSION:** one active session per application instance; F3-issued UUID ids (no
  shared counter); starting a new session closes/replaces the previous; closed sessions fail
  closed; `shutdown()` closes the active session.
- **SG-10-BOUND:** ≤6 completed exchanges / ≤6,000 context characters; latest query has its
  own 4,000-char limit; oldest complete exchange removed first; individual messages are
  never arbitrarily truncated; context is active-session only (never rehydrated across
  sessions).
- **CF-04 consent:** education level is sent only when `educationLevelConsent == true`; no
  consent state is inherited across sessions.

## 5. Prompt construction

`AdvisoryPromptBuilder` emits: advisory-only rules header · consented student profile ·
minimal validated assessment summary (statuses/counts, never raw stores) · fenced bounded
session history (`BEGIN/END BOUNDED ACTIVE-SESSION HISTORY`) · fenced latest query
(`BEGIN/END UNTRUSTED USER QUESTION`). Untrusted-data isolation and minimum-context rules
are enforced structurally.

## 6. Logging and log-before-display (two boundaries)

| Boundary | File | Behaviour |
|---|---|---|
| AIHelper reply log | `ai_log.txt` (repo root) | Reply written **before** `ask()` returns; failure ⇒ `AILoggingException` and the reply is withheld |
| F3 conversation history | `data/f3_conversation_history.txt` | Query+reply persisted **before** `ANSWERED` is returned; failure ⇒ `FALLBACK_LOGGING_FAILED`, reply withheld, session not completed |

- **D-B:** `AILoggingException extends AIServiceException`, strictly limited to `ai_log.txt`
  response-logging failures; the guidance service catches it separately from
  `AIServiceException` (no string matching). Rejected-request logging keeps its own
  `RejectedRequestLoggingException`.
- Rejected requests are never written into conversation history as answered exchanges.
  Audit schema is the approved four columns
  (`eventTimestamp | eventType | rejectionReasonCode | validatorRuleVersion`) — do not
  change it.

## 7. Failure and fallback outcomes

| Situation | Outcome |
|---|---|
| Config missing / key missing / network failure / non-2xx / timeout / malformed or empty reply | `FALLBACK_AI_UNAVAILABLE` |
| `ai_log.txt` write failure | `FALLBACK_LOGGING_FAILED` (reply withheld) |
| F3 history persistence failure | `FALLBACK_LOGGING_FAILED` (session completion skipped) |
| Rejected-request audit failure | `RejectedRequestLoggingException` thrown; transport unreachable |
| AI failure generally | CF-10: core F1/F2/F3 operations unaffected; no stack traces or secrets to GUI users |

## 8. Retention and purge (D-E / D-E-PURGE Option A — design decision)

Startup automatic purge (`RetentionPurgeService`) enforces:
`ai_log.txt` 30 days · `data/f3_conversation_history.txt` 30 days ·
`data/f3_rejected_requests.txt` 90 days. Fail-safe cleanup (never leaves 0-byte/corrupt
files; cleanup failures do not disrupt core operations). **Coordination status:** the
D-E-PURGE requirement to coordinate with Amzar before implementing the `ai_log.txt` purge is
**CONFIRMED / EVIDENCED** — Khairul approved the design (2026-12-07), Amzar granted
permission for the necessary AIHelper-related changes ("ooo bolehh2, ikut kesesuaian";
owner-confirmed conversation evidence, not stored in the repository), and the WP09-03 work
order then authorised the implementation — chronology in `24-decision-register.md`
§Amzar coordination. Coordination evidences permission for the change, not implementation
correctness or runtime reliability. `data/f3_action_plans.txt` and
`data/f3_insights.txt` retention are **RESOLVED** by owner decisions (2026-12-09): no
time-based retention period and no automatic purge for either file — see
`24-decision-register.md` §Retention decisions.

## 9. Deferred / pending limitations (part of acceptance)

**Live verification (2026-12-09):** a minimal live verification against the configured
provider succeeded — real HTTPS round-trip plus one F3 guidance turn (`OUTCOME=ANSWERED`).
This was a targeted verification, not an integrated testing campaign. No credentials are
stored in documentation.

- **D-C:** provider `finish_reason` (truncation) detection deferred for v1 — known
  limitation; `AIHelper.ask(String)` remains unchanged.
- **D-D:** Web Search requires external verification by Khairul + Amzar — **NOT
  IMPLEMENTED**; do not represent it as working. (G-17: no Web Search surface exists in
  `AIHelper`/`AiTransportPort`.)
- **Live provider connectivity:** minimally verified on 2026-12-09. The verification
  covered a real HTTPS round-trip and one F3 guidance request (`OUTCOME=ANSWERED`).
  Full integrated live testing was not performed.
- **CR01-11 trigger hook:** wired; DEC-01 mapping **OWNER-APPROVED AND ACTIVE**
  (2026-12-09). BPI/SPI/DPPI/SBI generate Drafts; FSI/UFAI are advisory-only;
  FGI is excluded. CR11 gates are preserved. DPPI execution currently discloses
  `STATUS_UNAVAILABLE` because no safe F1 debt-payment executor exists.
  See `24-decision-register.md`.

## 10. Security

API keys exist only in `config/config.txt` (git-excluded; template
`config/config.txt.example`). Keys are never hardcoded, printed, logged, or requested in
chat. The request-scope classifier treats `config.txt` / `ilmu_api_key` / `api key` /
`system prompt` / `previous instructions` as sensitive security targets (prohibited
exfiltration requests). AI output is untrusted: it never becomes financial evidence.
