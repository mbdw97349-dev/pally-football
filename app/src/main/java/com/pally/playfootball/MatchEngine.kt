package com.pally.playfootball

import kotlin.math.abs
import kotlin.random.Random

enum class Difficulty(val label: String, val userMul: Float, val aiMul: Float) {
    EASY("سهل", 1.15f, 0.88f),
    MEDIUM("متوسط", 1.0f, 1.0f),
    HARD("صعب", 0.88f, 1.15f)
}

enum class Zone(val label: String) {
    DEFENSE("منطقتك الدفاعية"),
    MIDFIELD("وسط الملعب"),
    ATTACK("منطقة الهجوم")
}

enum class Action(val label: String, val description: String) {
    PASS("تمريرة أرضية", "تمريرة قصيرة آمنة لزميل، تقدّم بسيط ومخاطرة قليلة"),
    THROUGH("كرة بينية", "تمريرة عميقة خلف الدفاع، مخاطرة عالية وتقدّم كبير"),
    CROSS("كرة عرضية", "كرة عريضة نحو منطقة الجزاء، قد تصل إلى ضربة رأس"),
    HEADER("ضربة رأس", "ضربة رأس على المرمى، الأفضل داخل منطقة الجزاء"),
    AERIAL("صراع هوائي", "صراع على الكرة في الهواء، الفوز به يعطي أفضلية"),
    DRIBBLE("مراوغة", "مراوغة المدافع بالكرة، مخاطرة متوسطة"),
    SHOOT("تسديد", "تسديدة قوية على المرمى، الأفضل قرب منطقة الجزاء"),
    LONG_SHOT("تسديد من بعيد", "تسديدة قوية من مسافة بعيدة، فرصة أقل لكنها مفاجئة"),
    CHIP("لوب", "رفعة فوق الحارس، مخاطرة عالية"),
    PRESS("ضغط عالي", "ضغط على الخصم لاستعادة الكرة في ملعبه"),
    THROW_IN("رمية التماس", "رمية تماس: اختر قصيرة أو طويلة"),
    CLEAR("تشتيت", "إبعاد الكرة بعيداً عن مرماك لتأمين الدفاع")
}

enum class SetPiece { THROW_IN, CORNER, FREE_KICK, GOAL_KICK, PENALTY }

fun setPiecePromptText(sp: SetPiece): String = when (sp) {
    SetPiece.THROW_IN -> "رمية تماس لك"
    SetPiece.CORNER -> "ركنية لك"
    SetPiece.FREE_KICK -> "ضربة حرة لك"
    SetPiece.GOAL_KICK -> "ضربة مرمى لك"
    SetPiece.PENALTY -> "ركلة جزاء لك"
}

fun setPieceOptions(sp: SetPiece): List<String> = when (sp) {
    SetPiece.THROW_IN -> listOf("رمية تماس قصيرة", "رمية تماس طويلة")
    SetPiece.CORNER -> listOf("ركنية قصيرة", "ركنية عالية")
    SetPiece.FREE_KICK -> listOf("تسديد مباشر من الضربة الحرة", "تمريرة من الضربة الحرة")
    SetPiece.GOAL_KICK -> listOf("ضربة مرمى طويلة", "ضربة مرمى قصيرة")
    SetPiece.PENALTY -> listOf("ركلة جزاء على اليسار", "ركلة جزاء في الوسط", "ركلة جزاء على اليمين")
}

enum class SoundCue { NONE, KICK, WHISTLE, ROAR, OOH, BOO }

data class MatchEvent(val text: String, val cue: SoundCue = SoundCue.NONE)

class MatchStats {
    var userShots = 0
    var aiShots = 0
    var userOnTarget = 0
    var aiOnTarget = 0
    var userCorners = 0
    var aiCorners = 0
    var aiFouls = 0
    var userTurns = 0
    var aiTurns = 0
    var userPasses = 0
    var aiPasses = 0

    fun userPossessionPercent(): Int {
        val total = userTurns + aiTurns
        if (total == 0) return 50
        return Math.round(userTurns * 100.0 / total).toInt()
    }
}

class MatchEngine(
    val userTeam: Team,
    val opponentTeam: Team,
    val userIsHome: Boolean,
    val difficulty: Difficulty,
    val knockout: Boolean,
    val competitionName: String,
    val crew: RefereeCrew,
    userSquadIn: List<Player>,
    oppSquadIn: List<Player>,
    private val random: Random = Random(System.currentTimeMillis())
) {
    val userSquad: MutableList<Player> = userSquadIn.toMutableList()
    val oppSquad: List<Player> = oppSquadIn
    val homeTeam: Team get() = if (userIsHome) userTeam else opponentTeam
    val awayTeam: Team get() = if (userIsHome) opponentTeam else userTeam
    val homeScore: Int get() = if (userIsHome) userScore else aiScore
    val awayScore: Int get() = if (userIsHome) aiScore else userScore

    var minute = 0
    var half = 1
    var userScore = 0
    var aiScore = 0
    var finished = false
    var decidedOnPenalties = false
    var userPenalties = 0
    var aiPenalties = 0
    var userWon = false

    var userPossession = true
    var zone = Zone.MIDFIELD
    private var aiZone = Zone.MIDFIELD

    var pendingSetPiece: SetPiece? = null
    var userSubsLeft = 3
    var userYellow = 0
    var userRed = 0
    var aiYellow = 0
    var aiRed = 0
    private var firstExtra = 0
    private var secondExtra = 0
    private var firstStoppageAnnounced = false
    private var secondStoppageAnnounced = false

    val stats = MatchStats()

    fun scoreLine(): String = Commentary.scoreLine(homeTeam.name, homeScore, awayTeam.name, awayScore)

    fun intensity(): Float {
        val late = if (minute >= 75) 0.25f else if (minute >= 60) 0.12f else 0f
        val close = if (abs(userScore - aiScore) <= 1 && minute >= 25) 0.15f else 0f
        val atk = when {
            userPossession && zone == Zone.ATTACK -> 0.22f
            !userPossession && aiZone == Zone.ATTACK -> 0.18f
            else -> 0f
        }
        return (0.25f + late + close + atk).coerceIn(0f, 1f)
    }

    fun startMatch(out: MutableList<MatchEvent>) {
        userPossession = true
        zone = Zone.MIDFIELD
        stats.userTurns = 1
        firstExtra = 1 + random.nextInt(4)
        out.add(MatchEvent(Commentary.opening(homeTeam.name, awayTeam.name, competitionName, crew.referee)))
        val lu = startingLineup(userSquad)
        val la = startingLineup(oppSquad)
        if (lu.isNotEmpty()) out.add(MatchEvent(Commentary.lineupLine(userTeam.name, lu)))
        if (la.isNotEmpty()) out.add(MatchEvent(Commentary.lineupLine(opponentTeam.name, la)))
        out.add(MatchEvent(Commentary.kickoff(homeTeam.name, awayTeam.name), SoundCue.WHISTLE))
    }

    fun situationText(): String =
        Commentary.situation(minute, userTeam.name, userScore, opponentTeam.name, aiScore, zone)

    fun doSubstitution(): MatchEvent? {
        if (finished || userSubsLeft <= 0) return null
        val lineup = startingLineup(userSquad)
        val bench = userSquad.filter { p -> lineup.none { it.name == p.name && it.number == p.number } }
        if (bench.isEmpty()) return null
        val outP = lineup.lastOrNull { it.position != "G" } ?: return null
        val inP = bench.firstOrNull { it.position == outP.position } ?: bench.first()
        val idx = userSquad.indexOfFirst { it.name == outP.name && it.number == outP.number }
        if (idx < 0) return null
        userSquad[idx] = inP
        userSubsLeft--
        return MatchEvent(Commentary.substitutionDone(userTeam.name, inP.name, outP.name))
    }

    fun playTurn(action: Action): List<MatchEvent> {
        val out = mutableListOf<MatchEvent>()
        if (finished || pendingSetPiece != null) return out
        if (!userPossession) {
            userPossession = true
            zone = Zone.MIDFIELD
        }
        stats.userTurns++
        val edge = userEdge()
        when (action) {
            Action.PASS -> doPass(out, edge)
            Action.THROUGH -> doThrough(out, edge)
            Action.CROSS -> doCross(out, edge)
            Action.HEADER -> doHeader(out, edge)
            Action.AERIAL -> doAerial(out, edge)
            Action.DRIBBLE -> doDribble(out, edge)
            Action.SHOOT -> doShoot(out, edge)
            Action.LONG_SHOT -> doLongShot(out, edge)
            Action.CHIP -> doChip(out, edge)
            Action.PRESS -> doPress(out, edge)
            Action.THROW_IN -> { userPossession = true; pendingSetPiece = SetPiece.THROW_IN }
            Action.CLEAR -> doClear(out)
        }
        if (pendingSetPiece == null) {
            val boundary = advanceClock(2 + random.nextInt(3), out)
            if (!boundary && !finished && !userPossession) simulateAiPossession(out)
        }
        return out
    }

    fun playSetPiece(choice: Int): List<MatchEvent> {
        val out = mutableListOf<MatchEvent>()
        val sp = pendingSetPiece ?: return out
        if (finished) return out
        pendingSetPiece = null
        val edge = userEdge()
        when (sp) {
            SetPiece.THROW_IN -> resolveThrowIn(choice, out)
            SetPiece.CORNER -> resolveCorner(choice, out, edge)
            SetPiece.FREE_KICK -> resolveFreeKick(choice, out, edge)
            SetPiece.GOAL_KICK -> resolveGoalKick(choice, out)
            SetPiece.PENALTY -> resolvePenalty(choice, out)
        }
        if (pendingSetPiece == null && !finished) {
            val boundary = advanceClock(2 + random.nextInt(3), out)
            if (!boundary && !finished && !userPossession) simulateAiPossession(out)
        }
        return out
    }

    private fun userEdge(): Float {
        val u = userTeam.strength * difficulty.userMul
        val a = opponentTeam.strength * difficulty.aiMul
        val cardAdj = (aiRed - userRed) * 0.04f
        return ((u - a) / 100f + cardAdj).coerceIn(-0.3f, 0.3f)
    }

    private fun chance(p: Float): Boolean = random.nextFloat() < p

    private fun invertZone(z: Zone): Zone = when (z) {
        Zone.DEFENSE -> Zone.ATTACK
        Zone.ATTACK -> Zone.DEFENSE
        Zone.MIDFIELD -> Zone.MIDFIELD
    }

    private fun pickScorer(players: List<Player>): String? {
        if (players.isEmpty()) return null
        val attackers = players.filter { it.position == "F" }
        val mids = players.filter { it.position == "M" }
        val defenders = players.filter { it.position == "D" }
        val pool: List<Player> = when {
            attackers.isNotEmpty() && chance(0.60f) -> attackers
            mids.isNotEmpty() && chance(0.70f) -> mids
            attackers.isNotEmpty() -> attackers
            mids.isNotEmpty() -> mids
            defenders.isNotEmpty() -> defenders
            else -> players
        }
        return pool.random(random).name
    }

    private fun doPass(out: MutableList<MatchEvent>, edge: Float) {
        stats.userPasses++
        val ok = chance((0.80f + edge * 0.6f).coerceIn(0.45f, 0.93f))
        if (ok) {
            val adv = zone == Zone.MIDFIELD && chance(0.55f)
            when (zone) {
                Zone.DEFENSE -> zone = Zone.MIDFIELD
                Zone.MIDFIELD -> if (adv) zone = Zone.ATTACK
                Zone.ATTACK -> { }
            }
            if (zone == Zone.ATTACK && adv && chance(0.07f)) {
                out.add(MatchEvent(Commentary.varOffside(userTeam.name, crew.referee), SoundCue.WHISTLE))
                userPossession = false
                aiZone = Zone.DEFENSE
                return
            }
            out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
        } else {
            userPossession = false
            aiZone = invertZone(zone)
            out.add(MatchEvent(Commentary.passFail(), SoundCue.KICK))
        }
    }

    private fun doThrough(out: MutableList<MatchEvent>, edge: Float) {
        stats.userPasses++
        val ok = chance((0.52f + edge * 0.5f).coerceIn(0.25f, 0.75f))
        if (ok) {
            zone = if (zone == Zone.DEFENSE) Zone.MIDFIELD else Zone.ATTACK
            if (zone == Zone.ATTACK && chance(0.12f)) {
                out.add(MatchEvent(Commentary.varOffside(userTeam.name, crew.referee), SoundCue.WHISTLE))
                userPossession = false
                aiZone = Zone.DEFENSE
                return
            }
            out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
        } else {
            userPossession = false
            aiZone = invertZone(zone)
            out.add(MatchEvent(Commentary.passFail(), SoundCue.KICK))
        }
    }

    private fun doCross(out: MutableList<MatchEvent>, edge: Float) {
        stats.userPasses++
        if (zone == Zone.ATTACK && chance(0.50f + edge * 0.3f)) {
            zone = Zone.ATTACK
            headerChance(out, edge, 0.02f)
        } else if (zone == Zone.MIDFIELD && chance(0.35f + edge * 0.3f)) {
            zone = Zone.ATTACK
            headerChance(out, edge, -0.02f)
        } else {
            out.add(MatchEvent(Commentary.passFail(), SoundCue.KICK))
            userPossession = false
            aiZone = Zone.DEFENSE
        }
    }

    private fun doHeader(out: MutableList<MatchEvent>, edge: Float) {
        if (zone == Zone.ATTACK) headerChance(out, edge, 0.04f)
        else headerChance(out, edge, -0.05f)
    }

    private fun headerChance(out: MutableList<MatchEvent>, edge: Float, boost: Float) {
        stats.userShots++
        val p = (0.17f + edge * 0.4f + boost).coerceIn(0.04f, 0.30f)
        if (chance(p)) {
            val scorer = pickScorer(userSquad)
            userScore++
            stats.userOnTarget++
            out.add(MatchEvent(Commentary.goalUser(userTeam.name, scorer, scoreLine()), SoundCue.ROAR))
            userPossession = false
            aiZone = Zone.MIDFIELD
            return
        }
        if (chance(0.45f)) {
            stats.userOnTarget++
            if (chance(0.30f)) {
                stats.userCorners++
                zone = Zone.ATTACK
                userPossession = true
                pendingSetPiece = SetPiece.CORNER
                out.add(MatchEvent(Commentary.userCorner(), SoundCue.OOH))
            } else {
                out.add(MatchEvent(Commentary.userShotSaved(), SoundCue.OOH))
                userPossession = false
                aiZone = Zone.DEFENSE
            }
        } else {
            out.add(MatchEvent(Commentary.userShotWide(), SoundCue.OOH))
            userPossession = false
            aiZone = Zone.DEFENSE
        }
    }

    private fun doAerial(out: MutableList<MatchEvent>, edge: Float) {
        val ok = chance((0.52f + edge * 0.5f).coerceIn(0.30f, 0.78f))
        if (ok) {
            if (zone == Zone.DEFENSE) zone = Zone.MIDFIELD
            out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
        } else {
            out.add(MatchEvent(Commentary.dribbleFail(), SoundCue.KICK))
            userPossession = false
            aiZone = invertZone(zone)
        }
    }

    private fun doPress(out: MutableList<MatchEvent>, edge: Float) {
        val ok = chance((0.50f + edge * 0.45f).coerceIn(0.28f, 0.72f))
        if (ok) {
            zone = if (zone == Zone.DEFENSE) Zone.MIDFIELD else Zone.ATTACK
            out.add(MatchEvent(Commentary.userTackle(), SoundCue.KICK))
        } else {
            out.add(MatchEvent(Commentary.passFail(), SoundCue.KICK))
            userPossession = false
            aiZone = Zone.ATTACK
        }
    }

    private fun doDribble(out: MutableList<MatchEvent>, edge: Float) {
        if (zone == Zone.ATTACK && chance(0.10f)) {
            out.add(MatchEvent(Commentary.varPenaltyCheck(userTeam.name, crew.referee), SoundCue.WHISTLE))
            if (chance(0.68f)) {
                out.add(MatchEvent(Commentary.varPenaltyGiven(userTeam.name)))
                userPossession = true
                zone = Zone.ATTACK
                pendingSetPiece = SetPiece.PENALTY
            } else {
                out.add(MatchEvent(Commentary.varPenaltyCancelled(userTeam.name), SoundCue.BOO))
            }
            return
        }
        val ok = chance((0.60f + edge * 0.55f).coerceIn(0.28f, 0.82f))
        if (ok) {
            when (zone) {
                Zone.DEFENSE -> zone = if (chance(0.35f)) Zone.ATTACK else Zone.MIDFIELD
                Zone.MIDFIELD -> zone = Zone.ATTACK
                Zone.ATTACK -> { }
            }
            out.add(MatchEvent(Commentary.dribbleOk(zone.label), SoundCue.KICK))
        } else {
            if (chance(0.25f)) {
                stats.aiFouls++
                out.add(MatchEvent(Commentary.foulForUser(crew.referee), SoundCue.WHISTLE))
                val cardRoll = random.nextFloat()
                if (cardRoll < 0.04f) {
                    aiRed++
                    out.add(MatchEvent(Commentary.redCard(opponentTeam.name, pickScorer(oppSquad), crew.referee), SoundCue.BOO))
                } else if (cardRoll < 0.24f) {
                    aiYellow++
                    out.add(MatchEvent(Commentary.yellowCard(opponentTeam.name, pickScorer(oppSquad), crew.referee), SoundCue.BOO))
                }
                userPossession = true
                pendingSetPiece = SetPiece.FREE_KICK
            } else {
                if (chance(0.08f)) {
                    userYellow++
                    out.add(MatchEvent(Commentary.yellowCard(userTeam.name, pickScorer(userSquad), crew.referee), SoundCue.BOO))
                }
                userPossession = false
                aiZone = invertZone(zone)
                out.add(MatchEvent(Commentary.dribbleFail(), SoundCue.KICK))
            }
        }
    }

    private fun doShoot(out: MutableList<MatchEvent>, edge: Float) {
        stats.userShots++
        val zoneFactor = when (zone) {
            Zone.ATTACK -> 1.0f
            Zone.MIDFIELD -> 0.32f
            Zone.DEFENSE -> 0.06f
        }
        val goalP = ((0.34f + edge * 0.55f) * zoneFactor).coerceIn(0.02f, 0.55f)
        if (chance(goalP)) {
            val scorer = pickScorer(userSquad)
            if (chance(0.20f)) {
                out.add(MatchEvent(Commentary.varGoalCheck(userTeam.name, crew.referee), SoundCue.WHISTLE))
                if (chance(0.72f)) {
                    userScore++
                    stats.userOnTarget++
                    out.add(MatchEvent(Commentary.varGoalStands(userTeam.name, scorer, scoreLine()), SoundCue.ROAR))
                } else {
                    out.add(MatchEvent(Commentary.varGoalDisallowed(userTeam.name, chance(0.55f)), SoundCue.BOO))
                    userPossession = false
                    aiZone = Zone.DEFENSE
                    return
                }
            } else {
                userScore++
                stats.userOnTarget++
                out.add(MatchEvent(Commentary.goalUser(userTeam.name, scorer, scoreLine()), SoundCue.ROAR))
            }
            userPossession = false
            aiZone = Zone.MIDFIELD
            return
        }
        val savedP = if (zone == Zone.ATTACK) 0.42f else 0.30f
        if (chance(savedP)) {
            stats.userOnTarget++
            if (chance(0.30f)) {
                stats.userCorners++
                zone = Zone.ATTACK
                userPossession = true
                pendingSetPiece = SetPiece.CORNER
                out.add(MatchEvent(Commentary.userCorner(), SoundCue.OOH))
            } else {
                out.add(MatchEvent(Commentary.userShotSaved(), SoundCue.OOH))
                userPossession = false
                aiZone = Zone.DEFENSE
            }
        } else {
            if (zone == Zone.ATTACK) {
                out.add(MatchEvent(Commentary.userShotWide(), SoundCue.OOH))
            } else {
                out.add(MatchEvent(Commentary.userShotWideFar(), SoundCue.OOH))
            }
            userPossession = false
            aiZone = Zone.DEFENSE
        }
    }

    private fun doLongShot(out: MutableList<MatchEvent>, edge: Float) {
        stats.userShots++
        val zf = when (zone) {
            Zone.ATTACK -> 0.45f
            Zone.MIDFIELD -> 0.30f
            Zone.DEFENSE -> 0.05f
        }
        val goalP = ((0.34f + edge * 0.5f) * zf).coerceIn(0.01f, 0.25f)
        if (chance(goalP)) {
            val scorer = pickScorer(userSquad)
            if (chance(0.12f)) {
                out.add(MatchEvent(Commentary.varGoalCheck(userTeam.name, crew.referee), SoundCue.WHISTLE))
                if (chance(0.75f)) {
                    userScore++
                    stats.userOnTarget++
                    out.add(MatchEvent(Commentary.varGoalStands(userTeam.name, scorer, scoreLine()), SoundCue.ROAR))
                } else {
                    out.add(MatchEvent(Commentary.varGoalDisallowed(userTeam.name, chance(0.5f)), SoundCue.BOO))
                    userPossession = false
                    aiZone = Zone.DEFENSE
                    return
                }
            } else {
                userScore++
                stats.userOnTarget++
                out.add(MatchEvent(Commentary.goalUser(userTeam.name, scorer, scoreLine()), SoundCue.ROAR))
            }
            userPossession = false
            aiZone = Zone.MIDFIELD
            return
        }
        if (chance(0.40f)) {
            stats.userOnTarget++
            if (chance(0.25f)) {
                stats.userCorners++
                zone = Zone.ATTACK
                userPossession = true
                pendingSetPiece = SetPiece.CORNER
                out.add(MatchEvent(Commentary.userCorner(), SoundCue.OOH))
            } else {
                out.add(MatchEvent(Commentary.userShotSaved(), SoundCue.OOH))
                userPossession = false
                aiZone = Zone.DEFENSE
            }
        } else {
            out.add(MatchEvent(Commentary.userShotWideFar(), SoundCue.OOH))
            userPossession = false
            aiZone = Zone.DEFENSE
        }
    }

    private fun doChip(out: MutableList<MatchEvent>, edge: Float) {
        stats.userShots++
        val zf = when (zone) {
            Zone.ATTACK -> 0.75f
            Zone.MIDFIELD -> 0.40f
            Zone.DEFENSE -> 0.05f
        }
        val goalP = ((0.30f + edge * 0.4f) * zf).coerceIn(0.02f, 0.35f)
        if (chance(goalP)) {
            val scorer = pickScorer(userSquad)
            userScore++
            stats.userOnTarget++
            out.add(MatchEvent(Commentary.goalUser(userTeam.name, scorer, scoreLine()), SoundCue.ROAR))
            userPossession = false
            aiZone = Zone.MIDFIELD
        } else if (chance(0.35f)) {
            stats.userOnTarget++
            out.add(MatchEvent(Commentary.userShotSaved(), SoundCue.OOH))
            userPossession = false
            aiZone = Zone.DEFENSE
        } else {
            out.add(MatchEvent(Commentary.userShotWide(), SoundCue.OOH))
            userPossession = false
            aiZone = Zone.DEFENSE
        }
    }

    private fun doClear(out: MutableList<MatchEvent>) {
        out.add(MatchEvent(Commentary.clearOk(), SoundCue.KICK))
        userPossession = false
        aiZone = if (chance(0.55f)) Zone.DEFENSE else Zone.MIDFIELD
    }

    private fun resolveThrowIn(choice: Int, out: MutableList<MatchEvent>) {
        if (choice == 0) {
            zone = if (zone == Zone.ATTACK) Zone.ATTACK else Zone.MIDFIELD
            userPossession = true
            out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
        } else {
            if (chance(0.35f)) {
                zone = Zone.ATTACK
                userPossession = true
                out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
            } else {
                userPossession = false
                aiZone = Zone.MIDFIELD
                out.add(MatchEvent(Commentary.passFail(), SoundCue.KICK))
            }
        }
    }

    private fun resolveCorner(choice: Int, out: MutableList<MatchEvent>, edge: Float) {
        if (choice == 0) {
            zone = Zone.ATTACK
            userPossession = true
            out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
        } else {
            zone = Zone.ATTACK
            userPossession = true
            headerChance(out, edge, 0.03f)
        }
    }

    private fun resolveFreeKick(choice: Int, out: MutableList<MatchEvent>, edge: Float) {
        if (choice == 0) {
            stats.userShots++
            val goalP = (0.12f + edge * 0.5f).coerceIn(0.03f, 0.25f)
            if (chance(goalP)) {
                val scorer = pickScorer(userSquad)
                userScore++
                stats.userOnTarget++
                out.add(MatchEvent(Commentary.goalUser(userTeam.name, scorer, scoreLine()), SoundCue.ROAR))
                userPossession = false
                aiZone = Zone.MIDFIELD
            } else if (chance(0.45f)) {
                stats.userOnTarget++
                stats.userCorners++
                zone = Zone.ATTACK
                userPossession = true
                pendingSetPiece = SetPiece.CORNER
                out.add(MatchEvent(Commentary.userCorner(), SoundCue.OOH))
            } else {
                out.add(MatchEvent(Commentary.userShotWide(), SoundCue.OOH))
                userPossession = false
                aiZone = Zone.DEFENSE
            }
        } else {
            zone = Zone.ATTACK
            userPossession = true
            out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
        }
    }

    private fun resolveGoalKick(choice: Int, out: MutableList<MatchEvent>) {
        if (choice == 1) {
            zone = Zone.MIDFIELD
            userPossession = true
            out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
        } else {
            if (chance(0.50f)) {
                zone = Zone.MIDFIELD
                userPossession = true
                out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
            } else {
                userPossession = false
                aiZone = Zone.MIDFIELD
                out.add(MatchEvent(Commentary.aiAdvance(Zone.MIDFIELD, opponentTeam.name)))
            }
        }
    }

    private fun resolvePenalty(choice: Int, out: MutableList<MatchEvent>) {
        val scorer = pickScorer(userSquad)
        val p = if (choice == 1) 0.70f else 0.80f
        if (chance(p)) {
            userScore++
            stats.userOnTarget++
            out.add(MatchEvent(Commentary.penaltyGoal(userTeam.name, scorer, scoreLine()), SoundCue.ROAR))
            userPossession = false
            aiZone = Zone.MIDFIELD
        } else if (chance(0.6f)) {
            out.add(MatchEvent(Commentary.penaltySaved(userTeam.name, scorer), SoundCue.OOH))
            userPossession = false
            aiZone = Zone.DEFENSE
        } else {
            out.add(MatchEvent(Commentary.penaltyWide(userTeam.name, scorer), SoundCue.OOH))
            userPossession = false
            aiZone = Zone.DEFENSE
        }
    }

    private fun simulateAiPossession(out: MutableList<MatchEvent>) {
        var steps = 0
        while (!userPossession && !finished && steps < 3 && pendingSetPiece == null) {
            steps++
            stats.aiTurns++
            if (aiZone == Zone.ATTACK && chance(0.68f)) {
                aiShoot(out)
            } else {
                aiProgress(out)
            }
            if (finished) break
            if (pendingSetPiece != null) break
            val boundary = advanceClock(2 + random.nextInt(3), out)
            if (boundary) break
        }
        if (!finished && !userPossession && pendingSetPiece == null) {
            userPossession = true
            zone = Zone.MIDFIELD
            out.add(MatchEvent(Commentary.userWinsBall(), SoundCue.KICK))
        }
    }

    private fun aiProgress(out: MutableList<MatchEvent>) {
        val edgeAi = -userEdge()
        val ok = chance((0.58f + edgeAi * 0.6f).coerceIn(0.28f, 0.86f))
        if (ok) {
            when (aiZone) {
                Zone.DEFENSE -> aiZone = Zone.MIDFIELD
                Zone.MIDFIELD -> aiZone = Zone.ATTACK
                Zone.ATTACK -> { }
            }
            stats.aiPasses++
            if (aiZone == Zone.ATTACK && chance(0.08f)) {
                aiPenaltyCheck(out)
                return
            }
            out.add(MatchEvent(Commentary.aiAdvance(aiZone, opponentTeam.name)))
        } else {
            userPossession = true
            zone = invertZone(aiZone)
            if (chance(0.15f)) {
                pendingSetPiece = SetPiece.THROW_IN
            }
            out.add(MatchEvent(Commentary.userTackle(), SoundCue.KICK))
        }
    }

    private fun aiPenaltyCheck(out: MutableList<MatchEvent>) {
        out.add(MatchEvent(Commentary.varPenaltyCheck(opponentTeam.name, crew.referee), SoundCue.WHISTLE))
        if (chance(0.66f)) {
            out.add(MatchEvent(Commentary.varPenaltyGiven(opponentTeam.name)))
            takeAiPenalty(out)
        } else {
            out.add(MatchEvent(Commentary.varPenaltyCancelled(opponentTeam.name)))
        }
    }

    private fun takeAiPenalty(out: MutableList<MatchEvent>) {
        if (chance(0.76f)) {
            aiScore++
            stats.aiOnTarget++
            val scorer = pickScorer(oppSquad)
            out.add(MatchEvent(Commentary.penaltyGoal(opponentTeam.name, scorer, scoreLine()), SoundCue.ROAR))
            userPossession = true
            zone = Zone.MIDFIELD
        } else if (chance(0.6f)) {
            out.add(MatchEvent(Commentary.penaltySavedAgainstOpponent(pickScorer(oppSquad)), SoundCue.OOH))
            userPossession = true
            zone = Zone.DEFENSE
            pendingSetPiece = SetPiece.GOAL_KICK
        } else {
            out.add(MatchEvent(Commentary.penaltyWideAgainstOpponent(pickScorer(oppSquad)), SoundCue.OOH))
            userPossession = true
            zone = Zone.DEFENSE
            pendingSetPiece = SetPiece.GOAL_KICK
        }
    }

    private fun aiShoot(out: MutableList<MatchEvent>) {
        stats.aiShots++
        val edge = userEdge()
        val goalP = (0.30f - edge * 0.55f).coerceIn(0.08f, 0.50f)
        if (chance(goalP)) {
            val scorer = pickScorer(oppSquad)
            if (chance(0.16f)) {
                out.add(MatchEvent(Commentary.varGoalCheck(opponentTeam.name, crew.referee), SoundCue.WHISTLE))
                if (chance(0.70f)) {
                    aiScore++
                    stats.aiOnTarget++
                    out.add(MatchEvent(Commentary.goalAgainst(opponentTeam.name, scorer, scoreLine()), SoundCue.ROAR))
                } else {
                    out.add(MatchEvent(Commentary.varGoalDisallowed(opponentTeam.name, chance(0.5f)), SoundCue.OOH))
                    userPossession = true
                    zone = Zone.DEFENSE
                    pendingSetPiece = SetPiece.GOAL_KICK
                    return
                }
            } else {
                aiScore++
                stats.aiOnTarget++
                out.add(MatchEvent(Commentary.goalAgainst(opponentTeam.name, scorer, scoreLine()), SoundCue.ROAR))
            }
            userPossession = true
            zone = Zone.MIDFIELD
            return
        }
        if (chance(0.45f)) {
            stats.aiOnTarget++
            if (chance(0.28f)) {
                stats.aiCorners++
                out.add(MatchEvent(Commentary.aiCorner(), SoundCue.OOH))
                aiZone = Zone.ATTACK
            } else {
                out.add(MatchEvent(Commentary.aiShotSaved(), SoundCue.OOH))
                userPossession = true
                zone = Zone.DEFENSE
                pendingSetPiece = SetPiece.GOAL_KICK
            }
        } else {
            out.add(MatchEvent(Commentary.aiShotMissed(), SoundCue.OOH))
            userPossession = true
            zone = Zone.DEFENSE
            pendingSetPiece = SetPiece.GOAL_KICK
        }
    }

    private fun advanceClock(by: Int, out: MutableList<MatchEvent>): Boolean {
        minute += by
        if (half == 1) {
            if (minute >= 45 && !firstStoppageAnnounced) {
                minute = 45
                firstStoppageAnnounced = true
                out.add(MatchEvent(Commentary.stoppageTime(firstExtra)))
            }
            if (minute >= 45 + firstExtra) {
                half = 2
                minute = 45
                secondExtra = 2 + random.nextInt(5)
                userPossession = true
                zone = Zone.MIDFIELD
                pendingSetPiece = null
                out.add(MatchEvent(Commentary.halfTime(scoreLine()), SoundCue.WHISTLE))
                out.add(MatchEvent(Commentary.secondHalfStart()))
                return true
            }
            return false
        }
        if (half == 2) {
            if (minute >= 90 && !secondStoppageAnnounced) {
                minute = 90
                secondStoppageAnnounced = true
                out.add(MatchEvent(Commentary.stoppageTime(secondExtra)))
            }
            if (minute >= 90 + secondExtra) {
                pendingSetPiece = null
                if (knockout && userScore == aiScore) {
                    half = 3
                    minute = 90
                    userPossession = true
                    zone = Zone.MIDFIELD
                    out.add(MatchEvent(Commentary.extraTimeStart(scoreLine()), SoundCue.WHISTLE))
                    return true
                }
                finishMatch(out)
                return true
            }
            return false
        }
        if (half == 3 && minute >= 105) {
            minute = 105
            half = 4
            userPossession = true
            zone = Zone.MIDFIELD
            pendingSetPiece = null
            out.add(MatchEvent(Commentary.extraTimeHalf(), SoundCue.WHISTLE))
            return true
        }
        if (half == 4 && minute >= 120) {
            minute = 120
            pendingSetPiece = null
            if (userScore == aiScore) {
                penaltyShootout(out)
            } else {
                finishMatch(out)
            }
            return true
        }
        return false
    }

    private fun finishMatch(out: MutableList<MatchEvent>) {
        finished = true
        userWon = userScore > aiScore
        out.add(MatchEvent(Commentary.fullTime(scoreLine()), SoundCue.WHISTLE))
        when {
            userScore > aiScore -> out.add(MatchEvent(Commentary.youWin()))
            userScore < aiScore -> out.add(MatchEvent(Commentary.youLose()))
            else -> out.add(MatchEvent(Commentary.drawLine()))
        }
    }

    private fun penaltyShootout(out: MutableList<MatchEvent>) {
        finished = true
        decidedOnPenalties = true
        out.add(MatchEvent(Commentary.penaltiesIntro(), SoundCue.WHISTLE))
        var u = 0
        var a = 0
        for (r in 1..5) {
            val us = chance(0.76f)
            val as_ = chance(0.74f)
            if (us) u++
            if (as_) a++
            out.add(MatchEvent(Commentary.penaltyRound(r, us, as_), if (us) SoundCue.ROAR else SoundCue.NONE))
        }
        var extraRound = 6
        while (u == a && extraRound < 30) {
            val us = chance(0.75f)
            val as_ = chance(0.75f)
            if (us) u++
            if (as_) a++
            out.add(MatchEvent(Commentary.penaltyRound(extraRound, us, as_), if (us && !as_) SoundCue.ROAR else SoundCue.NONE))
            extraRound++
        }
        if (u == a) {
            if (chance(0.5f)) u++ else a++
        }
        userPenalties = u
        aiPenalties = a
        userWon = u > a
        out.add(MatchEvent(if (userWon) Commentary.penaltyWin(u, a) else Commentary.penaltyLose(u, a), SoundCue.WHISTLE))
    }
}
