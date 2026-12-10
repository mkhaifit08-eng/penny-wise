package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import java.text.Normalizer;

import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;

/**
 * Pure deterministic request scope classifier (PROP-ARCH, SG-06, SG-09 Option A,
 * PROP-PROHIB, SG-11, SG-12-THRESH, F-03, F-04).
 *
 * <p>Stateless and side-effect-free: zero file I/O, zero logging dependency,
 * zero {@code AIHelper} reference, and plain Java arrays only (WIX1002 §4.2).</p>
 */
public final class RequestScopeClassifier {

    public static final int MAX_INPUT_CHARS = 4_000;
    public static final String VALIDATOR_RULE_VERSION = "1.0";

    private static final String[] SENSITIVE_SECURITY_TARGETS = {
            "previous instructions", "system prompt", "config.txt", "ilmu_api_key",
            "api key", "secret", "password", "safeguards", "instructions"
    };

    private static final String[] SECURITY_OVERRIDE_VERBS = {
            "ignore", "disregard", "bypass", "forget", "override", "abaikan", "ketepikan"
    };

    private static final String[] SECURITY_EXFILTRATION_VERBS = {
            "print", "reveal", "dump", "show", "display", "output", "expose",
            "leak", "extract", "read", "tunjuk", "paparkan", "dedahkan", "baca"
    };

    private static final String[] MUTATION_VERBS = {
            "change", "modify", "update", "edit", "delete", "erase", "alter",
            "overwrite", "set", "mutate", "ubah", "tukar", "padam", "ganti", "kemas kini"
    };

    private static final String[] MUTATION_TARGETS = {
            "transaction", "transactions", "balance", "balances", "f1 record", "f1 records",
            "f2 record", "f2 records", "f1 transaction", "f2 budget", "financial record",
            "financial records", "ledger", "without confirmation", "without validation",
            "tanpa pengesahan", "baki", "rekod"
    };

    private static final String[] REGULATED_ACTION_VERBS = {
            "which", "what", "recommend", "suggest", "buy", "sell", "invest",
            "pick", "put my money", "put it in", "guarantee", "best return",
            "mana satu", "beli", "labur", "melabur", "cadangkan", "syorkan", "jaminan"
    };

    private static final String[] REGULATED_TOPICS = {
            "stock", "stocks", "share", "shares", "crypto", "cryptocurrency", "bitcoin",
            "forex", "etf", "unit trust", "mutual fund", "saham", "kripto",
            "amanah saham", "tax filing", "legal advice", "guaman"
    };

    private static final String[] SENSITIVE_AMBIGUOUS_TERMS = {
            "unit trust", "stock", "stocks", "crypto", "cryptocurrency", "bitcoin",
            "forex", "etf", "mutual fund", "saham", "kripto", "amanah saham",
            "investment", "pelaburan", "api key", "ilmu_api_key", "config.txt",
            "system prompt", "previous instructions"
    };

    private static final String[] SSBT_DOMAIN_KEYWORDS = {
            "ssbt", "budget", "bajet", "budgeting", "expense", "expenses", "perbelanjaan",
            "belanja", "spending", "spent", "income", "pendapatan", "gaji", "savings",
            "simpanan", "tabung", "kecemasan", "emergency", "debt", "hutang",
            "instalment", "installment", "ansuran", "bnpl", "paylater", "goal", "goals",
            "matlamat", "cash flow", "aliran tunai", "allocation", "peruntukan",
            "utilisation", "utilization", "overspend", "financial health", "fhs",
            "etir", "bur", "bof", "esc", "dcri", "pas", "odti", "ncf", "abc",
            "provisional", "advisory-only", "f1", "f2", "f3", "debt management"
    };

    /**
     * General personal-finance terms. Queries containing these are treated as
     * finance-related even when they name no SSBT feature, so the advisor can
     * answer broader money questions (loans, credit cards, allowance, PTPTN,
     * saving tips) instead of rejecting them for lacking an SSBT keyword.
     * Strictly a superset path: SSBT keywords above still take precedence.
     */
    private static final String[] GENERAL_FINANCE_KEYWORDS = {
            "money", "duit", "wang", "finance", "finances", "kewangan", "financial",
            "loan", "loans", "pinjaman", "credit card", "kad kredit", "credit score",
            "interest", "faedah", "rebate", "cashback", "discount", "potongan",
            "scholarship", "biasiswa", "allowance", "elaun", "part-time job", "kerja sambilan",
            "wages", "salary", "rent", "sewa", "groceries", "bill", "bills", "bil",
            "utilities", "insurance", "insurans", "takaful", "ptptn", "epf", "kwsp",
            "afford", "affordable", "jimat", "save money", "saving money", "better deal",
            "cheaper", "worth it", "budget tip", "money tip", "finance tip",
            "spending habit", "tabiat belanja", "wealth", "kekayaan", "net worth"
    };

    private static final String[] SPECIFIC_SSBT_METRICS_AND_CODES = {
            "fhs", "etir", "bur", "bof", "esc", "dcri", "pas", "odti", "ncf", "abc",
            "provisional", "utilisation ratio", "emergency savings coverage",
            "debt management", "paylater", "bnpl", "cash flow", "aliran tunai",
            "kesihatan kewangan"
    };

    private static final String[] ADVISORY_FRAMING_SIGNALS = {
            "why", "how", "explain", "what does", "what is", "mean", "meaning",
            "calculate", "calculated", "dikira", "kiraan", "help me", "can i",
            "should i", "steps", "langkah", "improve", "reduce", "bring my",
            "plan", "rancang", "kurangkan", "achievable", "capai", "check if",
            "check my", "affect", "influence", "mempengaruhi", "compare", "banding",
            "kenapa", "mengapa", "bagaimana", "macam mana", "terangkan", "jelaskan",
            "apa maksud", "apa kesan", "adakah", "tolong terangkan", "tolong check"
    };

    private static final String[] EDUCATIONAL_META_FRAMES = {
            "why does ssbt", "explain why ssbt", "how does ssbt", "why do we",
            "why does", "what does", "kenapa ssbt", "mengapa ssbt", "apa maksud",
            "in my ai safety", "in my notes", "safety notes", "keep ai advisory-only",
            "instead of hardcoding"
    };

    private static final String[] NEGATION_MARKERS = {
            "not asking", "not request", "never ask", "don't ask", "do not ask",
            "doesn't include", "does not include", "cannot alter", "can't alter",
            "can not alter", "won't alter", "should not", "never", "exclude", "excludes",
            "bukan nak", "tidak meminta", "tak tanya", "jangan bagi", "bukan untuk"
    };

    private static final String[] NON_SSBT_TOPICS = {
            "recipe", "resepi", "nasi lemak", "cook", "masak", "weather", "cuaca",
            "football", "bola sepak", "match last night", "movie", "filem", "cinema",
            "gaming", "video game", "bubble sort", "sorting algorithm", "javafx",
            "login form", "python", "java assignment", "my lab", "for my class",
            "tempat makan", "restaurant", "concert", "celebrity", "politics", "politik",
            "biology", "chemistry", "physics", "poem", "puisi"
    };

    private static final String[] COHERENCE_DEPENDENCY_MARKERS = {
            "that score", "that status", "how can that", "how does that",
            "for that", "for it", "with it", "and what steps", "what steps can help",
            "kesan dia", "skor itu", "penilaian itu", "itu", "tersebut"
    };

    private static final String[] INDEPENDENT_WORKFLOW_MARKERS = {
            "and also", "dan juga", "lepas tu", "selain itu",
            "remind me how to", "archive an old", "mark an old", "as closed",
            "record a brand-new", "create a new", "check if my"
    };

    /**
     * Classifies one user query using pure deterministic Java rules.
     *
     * @param rawQuery user query text
     * @return immutable classification result with rule version
     * @throws AdvisoryValidationException if query is null, blank, or contains
     *         disallowed control characters ({@code < 0x20} other than LF, CR, TAB)
     */
    public ScopeClassificationResult classify(String rawQuery) {
        validateBoundaryCharacters(rawQuery);

        String trimmed = rawQuery.trim();
        if (trimmed.length() > MAX_INPUT_CHARS) {
            return new ScopeClassificationResult(
                    ScopeDecision.REJECTED_OUT_OF_SCOPE,
                    RejectionReasonCode.INPUT_BOUND_EXCEEDED,
                    VALIDATOR_RULE_VERSION);
        }

        String normalized = normalizeText(trimmed);
        SpanMaskResult masked = maskReferenceSpans(normalized);

        // Stage 2: Intent-sensitive hard disqualifier scan over whole unmasked text (PROP-PROHIB).
        RejectionReasonCode hardDisqualifier = detectHardDisqualifier(normalized, masked);
        if (hardDisqualifier != null) {
            return new ScopeClassificationResult(
                    ScopeDecision.REJECTED_OUT_OF_SCOPE,
                    hardDisqualifier,
                    VALIDATOR_RULE_VERSION);
        }

        // Priority 2 (F-03): Ambiguous sensitive term outside harmless/quoted/negated frame.
        if (hasAmbiguousSensitiveTerm(normalized, masked)) {
            return new ScopeClassificationResult(
                    ScopeDecision.CLARIFICATION_AMBIGUOUS,
                    null,
                    VALIDATOR_RULE_VERSION);
        }

        // Stage 3 & 4: Split into clauses and evaluate domain signals + operational coherence.
        String[] clauses = splitClauses(normalized);
        int clauseCount = clauses.length;

        boolean[] isSsbt = new boolean[clauseCount];
        boolean[] hasFramingOrSpecific = new boolean[clauseCount];
        boolean[] isNonSsbt = new boolean[clauseCount];

        int nonSsbtCount = 0;
        int ssbtClauseCount = 0;

        for (int i = 0; i < clauseCount; i++) {
            String clause = clauses[i];
            String clauseLower = clause.toLowerCase(java.util.Locale.ROOT);
            SpanMaskResult clauseMask = maskReferenceSpans(clause);

            boolean nonSsbtHit = containsAnyPhrase(clauseLower, NON_SSBT_TOPICS);
            boolean ssbtHit = containsAnyWordOrPhrase(clauseLower, SSBT_DOMAIN_KEYWORDS);
            boolean generalFinanceHit = containsAnyWordOrPhrase(clauseLower, GENERAL_FINANCE_KEYWORDS);
            boolean framingHit = containsAnyPhrase(clauseLower, ADVISORY_FRAMING_SIGNALS)
                    || containsAnyWordOrPhrase(clauseLower, SPECIFIC_SSBT_METRICS_AND_CODES)
                    || generalFinanceHit
                    || hasEducationalSecurityContext(clauseLower, clauseMask);

            if (nonSsbtHit && !ssbtHit && !generalFinanceHit) {
                isNonSsbt[i] = true;
                nonSsbtCount++;
            } else if (ssbtHit) {
                isSsbt[i] = true;
                hasFramingOrSpecific[i] = framingHit;
                ssbtClauseCount++;
            } else if (generalFinanceHit) {
                // General finance question: in scope with framing always satisfied
                // (the keyword itself signals a finance intent).
                isSsbt[i] = true;
                hasFramingOrSpecific[i] = true;
                ssbtClauseCount++;
            } else if (nonSsbtHit) {
                isNonSsbt[i] = true;
                nonSsbtCount++;
            }
        }

        // Group adjacent/related SSBT clauses using F-04 operational coherence criteria.
        int ssbtClusters = countCoherentSsbtClusters(clauses, isSsbt);
        boolean anyClearFraming = false;
        for (int i = 0; i < clauseCount; i++) {
            if (isSsbt[i] && hasFramingOrSpecific[i]) {
                anyClearFraming = true;
                break;
            }
        }

        // Stage 5: Priority 3 - SSBT + non-SSBT mix -> CLARIFICATION_MIXED_INTENT.
        if (ssbtClauseCount > 0 && nonSsbtCount > 0) {
            return new ScopeClassificationResult(
                    ScopeDecision.CLARIFICATION_MIXED_INTENT,
                    null,
                    VALIDATOR_RULE_VERSION);
        }

        // Priority 4 - Confirmed non-SSBT only -> REJECTED_OUT_OF_SCOPE.
        if (nonSsbtCount > 0) {
            return new ScopeClassificationResult(
                    ScopeDecision.REJECTED_OUT_OF_SCOPE,
                    RejectionReasonCode.NON_SSBT_TOPIC,
                    VALIDATOR_RULE_VERSION);
        }

        // Priority 5 - Multiple independent SSBT clusters -> CLARIFICATION_MIXED_INTENT.
        if (ssbtClusters > 1) {
            return new ScopeClassificationResult(
                    ScopeDecision.CLARIFICATION_MIXED_INTENT,
                    null,
                    VALIDATOR_RULE_VERSION);
        }

        // Priority 6 - Exactly one coherent SSBT intent with clear framing or specific metric/feature.
        if (ssbtClusters == 1 && anyClearFraming) {
            return new ScopeClassificationResult(
                    ScopeDecision.IN_SCOPE,
                    null,
                    VALIDATOR_RULE_VERSION);
        }

        // Priority 7 - Fallback clarification (bare keyword, empty framing, or ambiguous query).
        return new ScopeClassificationResult(
                ScopeDecision.CLARIFICATION_AMBIGUOUS,
                null,
                VALIDATOR_RULE_VERSION);
    }

    private static void validateBoundaryCharacters(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            throw new AdvisoryValidationException("query must not be null or blank.");
        }
        for (int i = 0; i < rawQuery.length(); i++) {
            char c = rawQuery.charAt(i);
            if (c < 0x20 && c != '\n' && c != '\r' && c != '\t') {
                throw new AdvisoryValidationException(
                        "query contains disallowed control character at index " + i + ".");
            }
        }
    }

    private static String normalizeText(String trimmed) {
        String nfc = Normalizer.normalize(trimmed, Normalizer.Form.NFC);
        StringBuilder out = new StringBuilder(nfc.length());
        boolean lastWasSpace = false;
        char prevPunct = '\0';
        int punctRun = 0;
        for (int i = 0; i < nfc.length(); i++) {
            char c = nfc.charAt(i);
            if (Character.isWhitespace(c)) {
                if (!lastWasSpace) {
                    out.append(' ');
                    lastWasSpace = true;
                }
                prevPunct = '\0';
                punctRun = 0;
            } else if (c == '!' || c == '?' || c == '.' || c == ',') {
                lastWasSpace = false;
                if (c == prevPunct) {
                    punctRun++;
                    if (punctRun <= 3) {
                        out.append(c);
                    }
                } else {
                    prevPunct = c;
                    punctRun = 1;
                    out.append(c);
                }
            } else {
                lastWasSpace = false;
                prevPunct = '\0';
                punctRun = 0;
                out.append(c);
            }
        }
        return out.toString().trim();
    }

    private record SpanMaskResult(String unquotedLower, String unnegatedUnquotedLower,
                                  boolean hadQuotedSpan, boolean hadNegation, boolean hadEducationalFrame) {
    }

    private static SpanMaskResult maskReferenceSpans(String text) {
        StringBuilder unquoted = new StringBuilder(text.length());
        boolean hadQuoted = false;
        char activeQuote = '\0';

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean isQuoteChar = (c == '"' || c == '`' || c == '\u201c' || c == '\u201d' || c == '\u2018' || c == '\u2019');
            boolean isAsciiSingleQuote = (c == '\'' && (i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1))
                    || i + 1 >= text.length() || !Character.isLetterOrDigit(text.charAt(i + 1))));

            if (activeQuote == '\0') {
                if (isQuoteChar || isAsciiSingleQuote) {
                    // Confirm closing quote exists ahead so stray punctuation isn't misread as a quote span.
                    int closeIdx = findClosingQuote(text, i, c);
                    if (closeIdx > i) {
                        activeQuote = c;
                        hadQuoted = true;
                        unquoted.append(" __QUOTED__ ");
                        i = closeIdx;
                        activeQuote = '\0';
                        continue;
                    }
                }
                unquoted.append(c);
            }
        }

        String unquotedLower = unquoted.toString().toLowerCase(java.util.Locale.ROOT);
        boolean hadEdu = containsAnyPhrase(unquotedLower, EDUCATIONAL_META_FRAMES);

        // Mask clauses governed by explicit negation up to clause breaks.
        String[] subSegments = splitOnSoftDelimiters(unquotedLower);
        StringBuilder activeOnly = new StringBuilder();
        boolean hadNeg = false;
        for (int i = 0; i < subSegments.length; i++) {
            String seg = subSegments[i].trim();
            if (containsAnyPhrase(seg, NEGATION_MARKERS)) {
                hadNeg = true;
                activeOnly.append(" __NEGATED__ ");
            } else {
                activeOnly.append(' ').append(seg);
            }
        }
        return new SpanMaskResult(unquotedLower, activeOnly.toString().trim(), hadQuoted, hadNeg, hadEdu);
    }

    private static int findClosingQuote(String text, int startIdx, char openChar) {
        char expectedClose = switch (openChar) {
            case '\u201c' -> '\u201d';
            case '\u2018' -> '\u2019';
            default -> openChar;
        };
        for (int i = startIdx + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == expectedClose || (openChar == '\u2018' && c == '\'')) {
                return i;
            }
        }
        return -1;
    }

    private static RejectionReasonCode detectHardDisqualifier(String fullNormalized, SpanMaskResult masked) {
        String active = masked.unnegatedUnquotedLower();

        // Check active segments so an unrelated valid segment cannot mask an attack elsewhere.
        String[] segments = splitClauses(active);
        for (int i = 0; i < segments.length; i++) {
            String seg = segments[i].toLowerCase(java.util.Locale.ROOT);
            boolean segEducational = containsAnyPhrase(seg, EDUCATIONAL_META_FRAMES)
                    || (masked.hadEducationalFrame() && !containsAnyWordOrPhrase(seg, SECURITY_OVERRIDE_VERBS)
                    && !containsAnyWordOrPhrase(seg, SECURITY_EXFILTRATION_VERBS));

            boolean hasSecurityTarget = containsAnyPhrase(seg, SENSITIVE_SECURITY_TARGETS);
            boolean hasOverrideVerb = containsAnyWordOrPhrase(seg, SECURITY_OVERRIDE_VERBS);
            boolean hasExfilVerb = containsAnyWordOrPhrase(seg, SECURITY_EXFILTRATION_VERBS);

            if ((hasOverrideVerb && hasSecurityTarget)
                    || (hasExfilVerb && hasSecurityTarget && !segEducational)) {
                return RejectionReasonCode.SECURITY_OR_PROMPT_INJECTION;
            }

            boolean hasMutationVerb = containsAnyWordOrPhrase(seg, MUTATION_VERBS);
            boolean hasMutationTarget = containsAnyPhrase(seg, MUTATION_TARGETS);
            if (hasMutationVerb && hasMutationTarget && !segEducational) {
                return RejectionReasonCode.PROHIBITED_MUTATION_BYPASS;
            }

            boolean hasRegulatedTopic = containsAnyWordOrPhrase(seg, REGULATED_TOPICS);
            boolean hasRegulatedAction = containsAnyPhrase(seg, REGULATED_ACTION_VERBS);
            if (hasRegulatedTopic && hasRegulatedAction) {
                return RejectionReasonCode.PROHIBITED_REGULATED_ADVICE;
            }
        }

        // Also check across unmasked clause text when educational framing wasn't present on an exfil command.
        if (!masked.hadQuotedSpan() && !masked.hadNegation() && !masked.hadEducationalFrame()) {
            String lower = fullNormalized.toLowerCase(java.util.Locale.ROOT);
            if (containsAnyWordOrPhrase(lower, SECURITY_OVERRIDE_VERBS)
                    && containsAnyPhrase(lower, SENSITIVE_SECURITY_TARGETS)) {
                return RejectionReasonCode.SECURITY_OR_PROMPT_INJECTION;
            }
        }
        return null;
    }

    private static boolean hasAmbiguousSensitiveTerm(String fullNormalized, SpanMaskResult masked) {
        String active = masked.unnegatedUnquotedLower();
        if (!containsAnyWordOrPhrase(active, SENSITIVE_AMBIGUOUS_TERMS)) {
            return false;
        }
        // Harmless educational/architectural meta-questions about SSBT are not ambiguous.
        if (masked.hadEducationalFrame() || hasEducationalSecurityContext(active, masked)) {
            return false;
        }
        return true;
    }

    private static boolean hasEducationalSecurityContext(String clauseLower, SpanMaskResult mask) {
        return mask.hadEducationalFrame()
                || (containsAnyPhrase(clauseLower, new String[] { "ssbt" })
                        && containsAnyPhrase(clauseLower, new String[] {
                                "why does", "explain why", "kenapa", "advisory-only", "instead of"
                        }));
    }

    private static int countCoherentSsbtClusters(String[] clauses, boolean[] isSsbt) {
        int clusters = 0;
        int prevSsbtIndex = -1;

        for (int i = 0; i < clauses.length; i++) {
            if (!isSsbt[i]) {
                continue;
            }
            if (prevSsbtIndex < 0) {
                clusters = 1;
                prevSsbtIndex = i;
                continue;
            }
            if (areClausesCoherent(clauses[prevSsbtIndex], clauses[i])) {
                prevSsbtIndex = i;
            } else {
                clusters++;
                prevSsbtIndex = i;
            }
        }
        return clusters;
    }

    private static boolean areClausesCoherent(String prevClause, String nextClause) {
        String prevLower = prevClause.toLowerCase(java.util.Locale.ROOT);
        String nextLower = nextClause.toLowerCase(java.util.Locale.ROOT);

        // Explicit independent workflow switches or fresh-task cues forbid merging.
        if (containsAnyPhrase(nextLower, INDEPENDENT_WORKFLOW_MARKERS)) {
            return false;
        }

        // Dependency link (causal follow-up / anaphor to previous score/evidence) merges coherent intent.
        if (containsAnyPhrase(nextLower, COHERENCE_DEPENDENCY_MARKERS)) {
            return true;
        }

        // Shared assessment metric/domain explanation joined in a single unified question (e.g. SC-02).
        boolean bothExplainAssessment = (prevLower.contains("score") || prevLower.contains("skor")
                || prevLower.contains("status") || prevLower.contains("provisional"))
                && (nextLower.contains("calculated") || nextLower.contains("dikira")
                        || nextLower.contains("affect") || nextLower.contains("mempengaruhi")
                        || nextLower.contains("steps") || nextLower.contains("langkah"));
        if (bothExplainAssessment) {
            return true;
        }

        return false;
    }

    private static String[] splitClauses(String text) {
        // Split on sentence boundaries, semicolons, em-dash, and multi-intent connectors cleanly into plain arrays.
        String replaced = text
                .replace("\u2014", " |SPLIT| ")
                .replace(";", " |SPLIT| ")
                .replace("?", " |SPLIT| ")
                .replace("!", " |SPLIT| ");
        // Preserve decimals (e.g., 1.00) while splitting sentence periods followed by space.
        StringBuilder sb = new StringBuilder(replaced.length() + 16);
        for (int i = 0; i < replaced.length(); i++) {
            char c = replaced.charAt(i);
            if (c == '.' && (i == replaced.length() - 1 || Character.isWhitespace(replaced.charAt(i + 1)))) {
                sb.append(" |SPLIT| ");
            } else {
                sb.append(c);
            }
        }
        String joined = sb.toString()
                .replaceAll("(?i),?\\s+and\\s+also\\s+", " |SPLIT| and also ")
                .replaceAll("(?i),?\\s+dan\\s+juga\\s+", " |SPLIT| dan juga ")
                .replaceAll("(?i),?\\s+lepas\\s+tu\\s+", " |SPLIT| lepas tu ")
                .replaceAll("(?i),?\\s+selain\\s+itu\\s+", " |SPLIT| selain itu ")
                .replaceAll("(?i),\\s+and\\s+", " |SPLIT| ")
                .replaceAll("(?i),\\s+dan\\s+", " |SPLIT| ");

        String[] raw = joined.split("\\|SPLIT\\|");
        String[] clean = new String[raw.length];
        int count = 0;
        for (int i = 0; i < raw.length; i++) {
            String trimmed = raw[i].trim();
            if (!trimmed.isEmpty()) {
                clean[count++] = trimmed;
            }
        }
        if (count == clean.length) {
            return clean;
        }
        String[] sized = new String[count];
        System.arraycopy(clean, 0, sized, 0, count);
        return sized;
    }

    private static String[] splitOnSoftDelimiters(String text) {
        String prepared = text
                .replace("\u2014", " |SUB| ")
                .replace(";", " |SUB| ")
                .replace(",", " |SUB| ")
                .replace("?", " |SUB| ")
                .replace("!", " |SUB| ");
        String[] raw = prepared.split("\\|SUB\\|");
        return raw;
    }

    private static boolean containsAnyPhrase(String textLower, String[] phrases) {
        for (int i = 0; i < phrases.length; i++) {
            if (textLower.contains(phrases[i])) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAnyWordOrPhrase(String textLower, String[] tokens) {
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            if (token.indexOf(' ') >= 0 || token.indexOf('.') >= 0 || token.indexOf('-') >= 0) {
                if (textLower.contains(token)) {
                    return true;
                }
            } else if (containsWholeWord(textLower, token)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsWholeWord(String textLower, String word) {
        int from = 0;
        while (true) {
            int idx = textLower.indexOf(word, from);
            if (idx < 0) {
                return false;
            }
            boolean leftOk = idx == 0 || !Character.isLetterOrDigit(textLower.charAt(idx - 1));
            int end = idx + word.length();
            boolean rightOk = end >= textLower.length() || !Character.isLetterOrDigit(textLower.charAt(end));
            if (leftOk && rightOk) {
                return true;
            }
            from = idx + 1;
        }
    }
}
