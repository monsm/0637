package ai.duck.microduck

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * The growth ledger (Android), modelled line for line on iOS
 * `ProgressKit.swift` (docs/PROGRESS_ANDROID.md is the acceptance spec).
 *
 * Six events, one real-action rule each. The store never invents history:
 * the first read of /state only sets the walk/roll baselines, nothing is
 * back-filled, and an empty ledger is reported as empty. Achievements are
 * one-way (once unlocked they never re-lock), and the last 30 active days
 * are kept while totals live forever.
 *
 * The file format matches iOS's ProgressFile: schemaVersion 1, days,
 * totals, bestWalk, bestStreak, unlocked. A file that does not parse, or
 * carries another schema, starts from zero - honestly retyped rather than
 * guessed.
 */
enum class ProgressEvent(val wire: String) {
    Pet("pet"),
    Feed("feed"),
    Trick("trick"),
    Walk("walk"),
    Photo("photo"),
    Peer("peer"),
}

/** One cell of the last-seven-days strip. weekday: 0 = Sunday … 6 = Saturday. */
data class GrowthDayTile(
    val id: String,
    val weekday: Int,
    val active: Boolean,
    val isToday: Boolean,
)

/** Everything the panel renders; pure values, safe to publish. */
data class ProgressSnapshot(
    val todayAmounts: Map<String, Int> = emptyMap(),
    val totals: Map<String, Int> = emptyMap(),
    val bestWalk: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val tasksDoneToday: Int = 0,
    val week: List<GrowthDayTile> = emptyList(),
    val unlocked: Map<String, String> = emptyMap(),
    /** True once any real event has ever been recorded (totals are never pruned). */
    val hasAnyRecord: Boolean = false,
    val latestUnlock: String? = null,
    /** The core's lifetime facts, only for the wall's current/target lines. */
    val lifeSkillsTotal: Int = 0,
    val lifePets: Int = 0,
    val lifeSoundPets: Int = 0,
    val lifeMetres: Int = 0,
    val lifeFed: Int = 0,
)

/** The facts an achievement is judged against, at the moment of recording. */
data class GrowthFacts(
    val totals: Map<String, Int>,
    val bestWalk: Int,
    val bestStreak: Int,
    val isLateNight: Boolean,
    val lifeSkillsTotal: Int = 0,
    val lifePets: Int = 0,
    val lifeSoundPets: Int = 0,
    val lifeMetres: Int = 0,
    val lifeFed: Int = 0,
    /** The core's own longest unbroken walk, in metres. */
    val lifeLongestWalk: Int = 0,
) {
    fun total(event: ProgressEvent): Int = totals[event.wire] ?: 0
}

/**
 * The ten achievements, same ids and conditions as iOS. Names and details
 * come from Copy at render time so the wall follows the language switch.
 */
object GrowthAchievements {
    data class Entry(val id: String, val met: (GrowthFacts) -> Boolean)

    val catalog: List<Entry> = listOf(
        Entry("first_trick") { it.total(ProgressEvent.Trick) >= 1 },
        Entry("first_feed") { it.total(ProgressEvent.Feed) >= 1 },
        Entry("first_postcard") { it.total(ProgressEvent.Photo) >= 1 },
        Entry("first_gift") { it.total(ProgressEvent.Peer) >= 1 },
        Entry("streak_3") { it.bestStreak >= 3 },
        Entry("streak_7") { it.bestStreak >= 7 },
        Entry("walk_100") { maxOf(it.total(ProgressEvent.Walk), it.lifeMetres) >= 100 },
        Entry("pet_100") { maxOf(it.total(ProgressEvent.Pet), it.lifePets) >= 100 },
        Entry("late_night") { it.isLateNight },
        Entry("walk_30_single") { it.lifeLongestWalk >= 30 },
        Entry("sound_pet_first") { it.lifeSoundPets >= 1 },
        Entry("sound_pet_100") { it.lifeSoundPets >= 100 },
    )

    fun name(id: String): String = when (id) {
        "first_trick" -> Copy.achFirstTrickName
        "first_feed" -> Copy.achFirstFeedName
        "first_postcard" -> Copy.achFirstPostcardName
        "first_gift" -> Copy.achFirstGiftName
        "streak_3" -> Copy.achStreak3Name
        "streak_7" -> Copy.achStreak7Name
        "walk_100" -> Copy.achWalk100Name
        "pet_100" -> Copy.achPet100Name
        "late_night" -> Copy.achLateNightName
        "walk_30_single" -> Copy.achWalk30Name
        "sound_pet_first" -> Copy.achSoundPetFirstName
        "sound_pet_100" -> Copy.achSoundPet100Name
        else -> id
    }

    fun detail(id: String): String = when (id) {
        "first_trick" -> Copy.achFirstTrickDetail
        "first_feed" -> Copy.achFirstFeedDetail
        "first_postcard" -> Copy.achFirstPostcardDetail
        "first_gift" -> Copy.achFirstGiftDetail
        "streak_3" -> Copy.achStreak3Detail
        "streak_7" -> Copy.achStreak7Detail
        "walk_100" -> Copy.achWalk100Detail
        "pet_100" -> Copy.achPet100Detail
        "late_night" -> Copy.achLateNightDetail
        "walk_30_single" -> Copy.achWalk30Detail
        "sound_pet_first" -> Copy.achSoundPetFirstDetail
        "sound_pet_100" -> Copy.achSoundPet100Detail
        else -> ""
    }
}

/**
 * The ledger. All mutation happens on the caller's thread under one lock;
 * snapshots are published through a StateFlow so Compose re-reads them.
 *
 * `file == null` (or an unwritable path) keeps the facts in memory: the
 * panel still works for this run and the next boot honestly starts over.
 */
class ProgressStore(
    private val file: File?,
    private val clock: () -> LocalDate = { LocalDate.now() },
    private val hourOfDay: () -> Int = { java.time.LocalTime.now().hour },
) {
    private val _snapshot = MutableStateFlow(ProgressSnapshot())
    val snapshot: StateFlow<ProgressSnapshot> = _snapshot

    private var days: MutableMap<String, MutableMap<String, Int>> = mutableMapOf()
    private var totals: MutableMap<String, Int> = mutableMapOf()
    private var bestWalk = 0
    private var bestStreak = 0
    private var unlocked: MutableMap<String, String> = mutableMapOf()
    private var latestUnlock: String? = null
    // The core's lifetime facts, pushed by the shell; never written to disk.
    private var lifeSkillsTotal = 0
    private var lifePets = 0
    private var lifeSoundPets = 0
    private var lifeMetres = 0
    private var lifeFed = 0
    // The core's own longest unbroken walk, in metres.
    private var lifeLongestWalk = 0
    // The core's own pet counter, the last one seen.
    private var lastPetsTotal: Int? = null
    // Walking settles in sessions: metres add while the duck walks and are
    // credited on the first quiet poll.
    private var walkBaseline: Double? = null
    private var walkSession = 0.0
    /// The first /state read only establishes the lifetime baselines; it
    /// never unlocks a badge or fires the launch celebration.
    private var lifeBaselineReady = false

    init {
        load()
        _snapshot.value = makeSnapshot()
    }

    /**
     * Record one real event. metric is the amount (metres for walk, 1 for
     * everything else); non-positive amounts are ignored, like iOS.
     */
    @Synchronized
    fun record(event: ProgressEvent, metric: Int = 1) {
        if (metric <= 0) return
        val today = clock()
        val key = today.toString()
        val day = days.getOrPut(key) { mutableMapOf() }
        day[event.wire] = (day[event.wire] ?: 0) + metric
        totals[event.wire] = (totals[event.wire] ?: 0) + metric
        if (event == ProgressEvent.Walk && metric > bestWalk) bestWalk = metric
        val streakNow = streak(today)
        if (streakNow > bestStreak) bestStreak = streakNow
        val facts = GrowthFacts(
            totals = totals.toMap(),
            bestWalk = bestWalk,
            bestStreak = bestStreak,
            isLateNight = hourOfDay() in 0..5,
            lifeSkillsTotal = lifeSkillsTotal,
            lifePets = lifePets,
            lifeSoundPets = lifeSoundPets,
            lifeMetres = lifeMetres,
            lifeFed = lifeFed,
            lifeLongestWalk = lifeLongestWalk,
        )
        for (entry in GrowthAchievements.catalog) {
            if (unlocked[entry.id] == null && entry.met(facts)) {
                unlocked[entry.id] = key
                latestUnlock = entry.id
            }
        }
        prune(today)
        save()
        _snapshot.value = makeSnapshot()
    }

    /** Recompute the snapshot (crossing midnight, panel re-opened). No disk write. */
    @Synchronized
    fun refresh() {
        _snapshot.value = makeSnapshot()
    }

    /**
     * Mirror the core's lifetime counters. This never writes play history: it
     * only lets a locked medal show its real 37/100 and lets lifetime
     * thresholds (100 pets / 100 m) be judged against the core's own numbers.
     */
    @Synchronized
    /**
     * The core's own pet counter: each rise credits one stroke in today's
     * ledger. The first read only sets the baseline; history before this
     * feature existed is not back-filled. Answers whether a stroke landed.
     */
    fun creditPets(petsNow: Int): Boolean {
        val last = lastPetsTotal
        lastPetsTotal = petsNow
        if (last == null || petsNow <= last) return false
        repeat(minOf(petsNow - last, 10)) { record(ProgressEvent.Pet) }
        return true
    }

    /**
     * Walking is credited in sessions: a moving metre adds to the open
     * session, and the first quiet poll settles it. Answers the metres to
     * credit now (zero while the duck is still walking).
     */
    fun settleWalk(metres: Double): Int {
        val base = walkBaseline
        walkBaseline = metres
        if (base == null) return 0
        val delta = metres - base
        if (delta > 0.05) {
            walkSession += delta
            return 0
        }
        val settled = walkSession.roundToInt()
        walkSession = 0.0
        return settled
    }

    fun updateLife(
        skillsTotal: Int,
        pets: Int,
        soundPets: Int,
        metres: Double,
        fed: Int,
        longestWalk: Double = 0.0,
    ) {
        val skills = skillsTotal.coerceAtLeast(0)
        val petCount = pets.coerceAtLeast(0)
        val soundPetCount = soundPets.coerceAtLeast(0)
        val metreCount = metres.toInt().coerceAtLeast(0)
        val mealCount = fed.coerceAtLeast(0)
        val walkCount = longestWalk.toInt().coerceAtLeast(0)
        if (!lifeBaselineReady) {
            lifeBaselineReady = true
            lifeSkillsTotal = skills
            lifePets = petCount
            lifeSoundPets = soundPetCount
            lifeMetres = metreCount
            lifeFed = mealCount
            lifeLongestWalk = walkCount
            save()
            _snapshot.value = makeSnapshot()
            return
        }
        if (skills == lifeSkillsTotal && petCount == lifePets &&
            soundPetCount == lifeSoundPets &&
            metreCount == lifeMetres && mealCount == lifeFed &&
            walkCount == lifeLongestWalk
        ) return
        lifeSkillsTotal = skills
        lifePets = petCount
        lifeSoundPets = soundPetCount
        lifeMetres = metreCount
        lifeFed = mealCount
        lifeLongestWalk = walkCount
        val today = clock()
        val key = today.toString()
        val facts = GrowthFacts(
            totals = totals.toMap(),
            bestWalk = bestWalk,
            bestStreak = bestStreak,
            isLateNight = hourOfDay() in 0..5,
            lifeSkillsTotal = lifeSkillsTotal,
            lifePets = lifePets,
            lifeSoundPets = lifeSoundPets,
            lifeMetres = lifeMetres,
            lifeFed = lifeFed,
            lifeLongestWalk = lifeLongestWalk,
        )
        for (entry in GrowthAchievements.catalog) {
            if (unlocked[entry.id] == null && entry.met(facts)) {
                unlocked[entry.id] = key
                latestUnlock = entry.id
            }
        }
        save()
        _snapshot.value = makeSnapshot()
    }

    /** The real current/target line for a locked medal; null when the
     *  condition is not a cumulative count. */
    fun achievementProgress(id: String): Pair<Int, Int>? = when (id) {
        "first_trick" -> minOf(totals[ProgressEvent.Trick.wire] ?: 0, 1) to 1
        "first_feed" -> minOf(totals[ProgressEvent.Feed.wire] ?: 0, 1) to 1
        "first_postcard" -> minOf(totals[ProgressEvent.Photo.wire] ?: 0, 1) to 1
        "first_gift" -> minOf(totals[ProgressEvent.Peer.wire] ?: 0, 1) to 1
        "streak_3" -> minOf(bestStreak, 3) to 3
        "streak_7" -> minOf(bestStreak, 7) to 7
        "walk_100" -> minOf(
            maxOf(totals[ProgressEvent.Walk.wire] ?: 0, lifeMetres), 100,
        ) to 100
        "pet_100" -> minOf(
            maxOf(totals[ProgressEvent.Pet.wire] ?: 0, lifePets), 100,
        ) to 100
        "walk_30_single" -> minOf(lifeLongestWalk, 30) to 30
        "sound_pet_first" -> minOf(lifeSoundPets, 1) to 1
        "sound_pet_100" -> minOf(lifeSoundPets, 100) to 100
        else -> null
    }

    // ---- snapshot ----

    private fun makeSnapshot(): ProgressSnapshot {
        val today = clock()
        val key = today.toString()
        val day = days[key] ?: emptyMap()
        val amounts = ProgressEvent.entries.associate { it.wire to (day[it.wire] ?: 0) }
        return ProgressSnapshot(
            todayAmounts = amounts,
            totals = totals.toMap(),
            bestWalk = bestWalk,
            streak = streak(today),
            bestStreak = bestStreak,
            tasksDoneToday = GrowthTasks.catalog.count { (amounts[it.event.wire] ?: 0) >= it.goal },
            week = weekTiles(today),
            unlocked = unlocked.toMap(),
            hasAnyRecord = totals.isNotEmpty(),
            latestUnlock = latestUnlock,
            lifeSkillsTotal = lifeSkillsTotal,
            lifePets = lifePets,
            lifeSoundPets = lifeSoundPets,
            lifeMetres = lifeMetres,
            lifeFed = lifeFed,
        )
    }

    /** Today counts if active; otherwise yesterday counts (today is not over). */
    private fun streak(asOf: LocalDate): Int {
        var day = asOf
        if (days[day.toString()] == null) day = day.minusDays(1)
        var count = 0
        while (count < 400 && days[day.toString()] != null) {
            count += 1
            day = day.minusDays(1)
        }
        return count
    }

    /** Last seven days, oldest first, including today. */
    private fun weekTiles(today: LocalDate): List<GrowthDayTile> {
        val tiles = mutableListOf<GrowthDayTile>()
        for (offset in 6 downTo 0) {
            val date = today.minusDays(offset.toLong())
            val key = date.toString()
            // java.time: Monday=1..Sunday=7; the tiles use Sunday=0..Saturday=6.
            val weekday = date.dayOfWeek.value % 7
            tiles += GrowthDayTile(
                id = key,
                weekday = weekday,
                active = days[key] != null,
                isToday = offset == 0,
            )
        }
        return tiles
    }

    /** Keep the newest 30 active days; totals, bests and unlocks never prune. */
    private fun prune(today: LocalDate) {
        if (days.size <= 30) return
        val kept = days.keys.sorted().takeLast(30).associateWith { days.getValue(it) }
        days = kept.toMutableMap()
    }

    // ---- disk ----

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        try {
            val root = JSONObject(f.readText())
            if (root.optInt("schemaVersion", 0) != 1) return
            root.optJSONObject("days")?.let { dayMap ->
                for (key in dayMap.keys()) {
                    val record = dayMap.optJSONObject(key) ?: continue
                    val amounts = mutableMapOf<String, Int>()
                    for (wire in record.keys()) {
                        amounts[wire] = record.optInt(wire, 0)
                    }
                    days[key] = amounts
                }
            }
            root.optJSONObject("totals")?.let { totalMap ->
                for (wire in totalMap.keys()) {
                    totals[wire] = totalMap.optInt(wire, 0)
                }
            }
            bestWalk = root.optInt("bestWalk", 0)
            bestStreak = root.optInt("bestStreak", 0)
            root.optJSONObject("unlocked")?.let { unlockedMap ->
                for (id in unlockedMap.keys()) {
                    unlocked[id] = unlockedMap.optString(id, "")
                }
            }
        } catch (_: Throwable) {
            // Corrupt or foreign file: start from zero, never guess a history.
            days = mutableMapOf()
            totals = mutableMapOf()
            bestWalk = 0
            bestStreak = 0
            unlocked = mutableMapOf()
            latestUnlock = null
        }
    }

    private fun save() {
        val f = file ?: return
        try {
            f.parentFile?.mkdirs()
            val root = JSONObject()
            root.put("schemaVersion", 1)
            val dayMap = JSONObject()
            for ((key, amounts) in days) {
                val record = JSONObject()
                for ((wire, amount) in amounts) record.put(wire, amount)
                dayMap.put(key, record)
            }
            root.put("days", dayMap)
            root.put("totals", JSONObject(totals as Map<*, *>))
            root.put("bestWalk", bestWalk)
            root.put("bestStreak", bestStreak)
            root.put("unlocked", JSONObject(unlocked as Map<*, *>))
            val tmp = File(f.path + ".tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(f)) {
                f.delete()
                tmp.renameTo(f)
            }
        } catch (_: Throwable) {
            // A failed write loses this increment only; memory still has it.
        }
    }
}

/** The three daily tasks, same ids/goals as iOS's DailyTask.catalog. */
data class GrowthTask(val event: ProgressEvent, val goal: Int)

object GrowthTasks {
    val catalog = listOf(
        GrowthTask(ProgressEvent.Pet, 3),
        GrowthTask(ProgressEvent.Feed, 1),
        GrowthTask(ProgressEvent.Walk, 10),
    )
}

/**
 * Process-wide instance, initialized once from the activity. Recording
 * before init is a no-op rather than a crash: the shell never records
 * before the app is up.
 */
object DuckProgress {
    @Volatile
    private var instance: ProgressStore? = null

    fun init(file: File?) {
        if (instance == null) instance = ProgressStore(file)
    }

    fun record(event: ProgressEvent, metric: Int = 1) {
        instance?.record(event, metric)
    }

    fun refresh() {
        instance?.refresh()
    }

    fun updateLife(
        skillsTotal: Int,
        pets: Int,
        soundPets: Int,
        metres: Double,
        fed: Int,
        longestWalk: Double = 0.0,
    ) {
        instance?.updateLife(skillsTotal, pets, soundPets, metres, fed, longestWalk)
    }

    fun creditPets(petsNow: Int): Boolean = instance?.creditPets(petsNow) ?: false

    fun settleWalk(metres: Double): Int = instance?.settleWalk(metres) ?: 0

    fun achievementProgress(id: String): Pair<Int, Int>? =
        instance?.achievementProgress(id)

    val snapshot: StateFlow<ProgressSnapshot>
        get() = instance?.snapshot ?: fallback

    private val fallback = MutableStateFlow(ProgressSnapshot())
}
