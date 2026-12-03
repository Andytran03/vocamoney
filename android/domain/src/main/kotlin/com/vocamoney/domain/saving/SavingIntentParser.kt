package com.vocamoney.domain.saving

import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.parser.AmountExtractor
import com.vocamoney.domain.parser.VietnameseText
import java.time.LocalDate

/** A goal the parser may refer to. Only IDs from this list are ever proposed (AC20). */
data class GoalRef(val id: String, val name: String, val lifecycle: GoalLifecycle)

enum class SavingClarification {
    /** "Tiết kiệm 200 nghìn": create a goal, or add to which goal? */
    GOAL_MISSING,
    NAME_MISSING,
    AMOUNT_MISSING,
    AMOUNT_AMBIGUOUS,
    AMOUNT_INVALID,
    /** Several amounts, or a saving and an expense in one sentence: one thing per sentence. */
    MIXED,
}

/** Saving or challenge requests that open a screen instead of writing anything. */
enum class SavingNavigation { QUERY_SAVING, QUERY_GOAL_FORECAST, SUGGEST_CHALLENGE, JOIN_CHALLENGE, PAUSE_CHALLENGE }

/** A proposal only. Every write still needs an explicit confirm on screen (spec v2.1 §5). */
sealed interface SavingIntent {
    data class CreateGoal(val name: String, val target: AmountVnd, val deadline: LocalDate?) : SavingIntent

    /**
     * CREATE_ALLOCATION or CREATE_RELEASE. [matches] holds the goals the words could mean:
     * one is resolved, several need a pick list, none means the goal is unknown.
     */
    data class Move(val kind: SavingEntryKind, val amount: AmountVnd, val goalWords: String, val matches: List<GoalRef>) : SavingIntent

    data class Clarify(val reason: SavingClarification, val words: String = "") : SavingIntent

    data class Navigate(val target: SavingNavigation) : SavingIntent
}

/**
 * Rule-based reader for saving sentences (slice S2). Returns null when the sentence is not about
 * saving, so the expense parser handles it unchanged (U01–U17 never reach a saving intent).
 * Works with and without tone marks.
 */
object SavingIntentParser {

    fun parse(transcript: String, goals: List<GoalRef>, today: LocalDate): SavingIntent? {
        val text = VietnameseText.nfc(transcript).trim().trimEnd('.', '!', '?', ' ')
        if (text.isBlank()) return null
        val f = foldAligned(text)

        navigation(f)?.let { return SavingIntent.Navigate(it) }

        ALLOCATE.find(f)?.let { m -> move(SavingEntryKind.ALLOCATE, text, m.groups[1]!!.range, goals)?.let { return it } }
        RELEASE.find(f)?.let { m -> move(SavingEntryKind.RELEASE, text, m.groups[1]!!.range, goals)?.let { return it } }

        val create = CREATE.find(f) ?: WANT_SAVE.find(f)
        if (create != null) return createGoal(text, f, create.range.last + 1, today)
        if (BARE_SAVE.containsMatchIn(f)) {
            // "Tiết kiệm 200 nghìn" names no goal. With a duration and a name it is a new goal.
            val result = createGoal(text, f, BARE_SAVE.find(f)!!.range.last + 1, today)
            return if (result is SavingIntent.Clarify && result.reason == SavingClarification.NAME_MISSING) {
                SavingIntent.Clarify(SavingClarification.GOAL_MISSING)
            } else {
                result
            }
        }
        return null
    }

    /** Goal names match exactly or by prefix, ignoring case and tone marks. */
    fun matchGoals(words: String, goals: List<GoalRef>): List<GoalRef> {
        val key = normalizeName(words)
        if (key.isEmpty()) return emptyList()
        val open = goals.filter { it.lifecycle != GoalLifecycle.ARCHIVED }
        val exact = open.filter { normalizeName(it.name) == key }
        if (exact.isNotEmpty()) return exact
        return open.filter { val n = normalizeName(it.name); n.startsWith(key) || key.startsWith(n) && n.isNotEmpty() }
    }

    // -----------------------------------------------------------------------------------------

    private fun navigation(f: String): SavingNavigation? = when {
        CHALLENGE.containsMatchIn(f) -> when {
            JOIN.containsMatchIn(f) -> SavingNavigation.JOIN_CHALLENGE
            PAUSE.containsMatchIn(f) -> SavingNavigation.PAUSE_CHALLENGE
            else -> SavingNavigation.SUGGEST_CHALLENGE
        }
        HOW_LONG.containsMatchIn(f) -> SavingNavigation.QUERY_GOAL_FORECAST
        SAVED_WORDS.containsMatchIn(f) && HOW_MUCH.containsMatchIn(f) -> SavingNavigation.QUERY_SAVING
        else -> null
    }

    /**
     * Null when the words after "vào"/"từ" neither say "quỹ"/"mục tiêu" nor name a goal:
     * "rút 500k từ ATM" stays an ordinary sentence for the expense parser.
     */
    private fun move(kind: SavingEntryKind, text: String, refRange: IntRange, goals: List<GoalRef>): SavingIntent? {
        var ref = text.substring(refRange.first, refRange.last + 1)
        val f = foldAligned(ref)
        val cut = REF_END.find(f)
        val mixed = cut != null
        if (cut != null) ref = ref.substring(0, cut.range.first)
        val saysGoal = GOAL_WORD.containsMatchIn(foldAligned(ref))
        ref = stripGoalWords(ref)
        if (!saysGoal && matchGoals(ref, goals).isEmpty()) return null
        val extraction = AmountExtractor.extract(text)
        if (mixed || extraction.amounts.size > 1) return SavingIntent.Clarify(SavingClarification.MIXED)
        val found = extraction.amounts.singleOrNull()
            ?: return SavingIntent.Clarify(if (extraction.ambiguous.isNotEmpty()) SavingClarification.AMOUNT_AMBIGUOUS else SavingClarification.AMOUNT_MISSING)
        val amount = AmountVnd.of(spokenTail(text, found)) ?: return SavingIntent.Clarify(SavingClarification.AMOUNT_INVALID)
        return SavingIntent.Move(kind, amount, ref, matchGoals(ref, goals))
    }

    private fun createGoal(text: String, f: String, nameStart: Int, today: LocalDate): SavingIntent {
        if (ZERO_AMOUNT.containsMatchIn(f)) return SavingIntent.Clarify(SavingClarification.AMOUNT_INVALID)
        val extraction = AmountExtractor.extract(text)
        if (extraction.amounts.size > 1 || REF_END.containsMatchIn(f.substring(nameStart))) return SavingIntent.Clarify(SavingClarification.MIXED)
        val found = extraction.amounts.singleOrNull()
        val duration = DURATION.find(f)

        // The name is what is left after the verb, without the amount and the duration.
        val removed = listOfNotNull(found?.let { it.start until it.end }, duration?.range)
            .filter { it.first >= nameStart }
            .sortedByDescending { it.first }
        var name = text.substring(nameStart)
        removed.forEach { r -> name = name.removeRange(r.first - nameStart, r.last + 1 - nameStart) }
        name = stripGoalWords(name)
        if (name.isEmpty()) return SavingIntent.Clarify(SavingClarification.NAME_MISSING)
        if (found == null) {
            return SavingIntent.Clarify(if (extraction.ambiguous.isNotEmpty()) SavingClarification.AMOUNT_AMBIGUOUS else SavingClarification.AMOUNT_MISSING, name)
        }
        val target = AmountVnd.of(spokenTail(text, found)) ?: return SavingIntent.Clarify(SavingClarification.AMOUNT_INVALID, name)
        val deadline = duration?.let { deadlineFrom(it.groupValues[1], it.groupValues[2], today) }
        return SavingIntent.CreateGoal(name.take(GoalRules.MAX_NAME_CHARS).trim(), target, deadline)
    }

    /**
     * "1 triệu 2" said aloud is 1.200.000 (spec v2.1 §5). The expense parser keeps reading a
     * lone digit after a unit as a count ("rau 30k 2 bó"); here the amount is always shown
     * for confirmation before anything is written.
     */
    private fun spokenTail(text: String, found: AmountExtractor.Match): Long {
        val f = foldAligned(text)
        if (!BIG_UNIT_END.containsMatchIn(f.substring(found.start, found.end))) return found.dong
        val tail = LONE_DIGIT.find(f.substring(found.end)) ?: return found.dong
        val unit = if (Regex("ty$E").containsMatchIn(f.substring(found.start, found.end))) 1_000_000_000L else 1_000_000L
        return found.dong + tail.groupValues[1].toLong() * (unit / 10)
    }

    /** "trong 6 tháng" is LocalDate.plusMonths(6): 31/08 + 6 tháng = 28/02 or 29/02, not 180 days. */
    private fun deadlineFrom(count: String, unit: String, today: LocalDate): LocalDate? {
        val n = count.toLongOrNull() ?: NUMBER_WORDS[count] ?: return null
        if (n <= 0 || n > 600) return null
        return when (unit) {
            "ngay" -> today.plusDays(n)
            "tuan" -> today.plusWeeks(n)
            "thang" -> today.plusMonths(n)
            "nam" -> today.plusYears(n)
            else -> null
        }
    }

    private fun stripGoalWords(raw: String): String {
        var s = raw.trim().trim(',', '.', ' ')
        var previous: String
        do {
            previous = s
            val f = foldAligned(s)
            GOAL_PREFIX.find(f)?.let { s = s.substring(it.range.last + 1).trim() }
            val f2 = foldAligned(s)
            GOAL_SUFFIX.find(f2)?.let { s = s.substring(0, it.range.first).trim() }
        } while (s != previous)
        return s.replace(Regex("\\s+"), " ").replaceFirstChar { it.uppercase() }
    }

    private fun normalizeName(name: String): String = foldAligned(stripGoalWords(name)).replace(Regex("\\s+"), " ").trim()

    /** Lowercase without tone marks, one output char per input char, so indices line up with [text]. */
    private fun foldAligned(text: String): String = buildString(text.length) {
        text.forEach { c -> append(VietnameseText.fold(c.toString()).firstOrNull() ?: c) }
    }

    private fun words(vararg w: String) = w.joinToString("|") { it.replace(" ", "\\s+") }

    private const val B = "(?<![\\p{L}\\p{N}])"
    private const val E = "(?![\\p{L}\\p{N}])"

    private val ALLOCATE = Regex("^(?:toi\\s+)?(?:muon\\s+)?(?:${words("bo", "de", "cat", "them", "gui", "nap", "danh", "tiet kiem", "de danh", "dong gop")})$E.*?${B}vao\\s+(.+)$")
    private val RELEASE = Regex("^(?:toi\\s+)?(?:muon\\s+)?(?:${words("rut", "lay")})$E.*?$B(?:ra khoi|khoi|tu)\\s+(.+)$")
    private val CREATE = Regex("^(?:toi\\s+)?(?:muon\\s+)?(?:${words("tao", "lap", "mo", "dat")})\\s+(?:${words("quy", "muc tieu", "heo dat", "heo")})$E")
    private val WANT_SAVE = Regex("^(?:toi\\s+)?(?:${words("muon", "can", "dinh", "se")})\\s+(?:${words("tiet kiem", "de danh", "danh dum", "tich luy", "gom")})$E")
    private val BARE_SAVE = Regex("^(?:${words("tiet kiem", "de danh", "tich luy")})$E")
    private val REF_END = Regex("(?:\\s*[,;]\\s*|\\s+(?:va|roi|xong)$E)")
    private val GOAL_WORD = Regex("^\\s*(?:${words("quy", "muc tieu", "heo dat", "heo", "hu")})$E")
    private val GOAL_PREFIX = Regex("^(?:${words("vao", "cho", "quy", "muc tieu", "heo dat", "heo", "hu", "khoan", "de", "tien")})$E\\s*")
    private val GOAL_SUFFIX = Regex("\\s*$B(?:${words("nhe", "nha", "a", "luon", "di", "voi")})$|[\\s,.!?]+$")
    private val BIG_UNIT_END = Regex("$B(?:trieu|tr|ty|cu)$")
    private val LONE_DIGIT = Regex("^\\s+(\\d)$E(?!\\s*(?:k|d|dong|nghin|ngan|trieu|tr|ty|thang|ngay|tuan|nam)$E)")
    private val ZERO_AMOUNT = Regex("${B}0+\\s*(?:k|d|dong|nghin|ngan|trieu|tr)$E")
    private val DURATION = Regex("${B}(?:trong|sau)\\s+(\\d{1,3}|mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi|muoi hai)\\s+(ngay|tuan|thang|nam)$E")
    private val NUMBER_WORDS = mapOf(
        "mot" to 1L, "hai" to 2L, "ba" to 3L, "bon" to 4L, "nam" to 5L, "sau" to 6L,
        "bay" to 7L, "tam" to 8L, "chin" to 9L, "muoi" to 10L, "muoi hai" to 12L,
    )

    private val CHALLENGE = Regex("${B}thu thach$E")
    private val JOIN = Regex("$B(?:tham gia|bat dau|vao)$E")
    private val PAUSE = Regex("$B(?:tam dung|tam ngung|dung)$E")
    private val HOW_LONG = Regex("${B}bao lau$E.*$B(?:du tien|dat|mua)$E")
    private val SAVED_WORDS = Regex("$B(?:danh rieng|tiet kiem|tich luy|de danh)$E")
    private val HOW_MUCH = Regex("${B}bao nhieu$E")
}
