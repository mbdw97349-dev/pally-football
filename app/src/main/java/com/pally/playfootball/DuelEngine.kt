package com.pally.playfootball

import kotlin.math.abs
import kotlin.random.Random

class DuelEngine(
    val hostTeam: Team,
    val guestTeam: Team,
    val competitionName: String,
    val crew: RefereeCrew,
    val difficulty: Difficulty,
    val hostSquad: List<Player>,
    val guestSquad: List<Player>,
    private val random: Random = Random(System.currentTimeMillis())
) {
    var minute = 0
    var half = 1
    var hostScore = 0
    var guestScore = 0
    var finished = false
    var possession = 0
    var zone = Zone.MIDFIELD
    var hostWon = false
    var decidedOnPenalties = false
    var hostPenalties = 0
    var guestPenalties = 0
    val stats = MatchStats()

    fun team(side: Int): Team = if (side == 0) hostTeam else guestTeam

    fun squad(side: Int): List<Player> = if (side == 0) hostSquad else guestSquad

    fun score(side: Int): Int = if (side == 0) hostScore else guestScore

    fun scoreLine(): String = Commentary.scoreLine(hostTeam.name, hostScore, guestTeam.name, guestScore)

    fun intensity(): Float {
        val late = if (minute >= 75) 0.25f else if (minute >= 60) 0.12f else 0f
        val close = if (abs(hostScore - guestScore) <= 1 && minute >= 25) 0.15f else 0f
        val atk = if (zone == Zone.ATTACK) 0.22f else 0f
        return (0.25f + late + close + atk).coerceIn(0f, 1f)
    }

    fun preMatchEvents(): List<MatchEvent> {
        val out = ArrayList<MatchEvent>()
        out.add(MatchEvent(Commentary.opening(hostTeam.name, guestTeam.name, competitionName, crew.referee)))
        val lh = startingLineup(hostSquad)
        val lg = startingLineup(guestSquad)
        if (lh.isNotEmpty()) out.add(MatchEvent(Commentary.lineupLine(hostTeam.name, lh)))
        if (lg.isNotEmpty()) out.add(MatchEvent(Commentary.lineupLine(guestTeam.name, lg)))
        out.add(MatchEvent(Commentary.kickoff(hostTeam.name, guestTeam.name), SoundCue.WHISTLE))
        return out
    }

    fun situationTextFor(side: Int): String =
        Commentary.situation(minute, team(side).name, score(side), team(1 - side).name, score(1 - side), zone)

    fun act(side: Int, action: Action): List<MatchEvent> {
        val out = ArrayList<MatchEvent>()
        if (finished || side != possession) return out
        if (side == 0) stats.userTurns++ else stats.aiTurns++
        val edge = edgeFor(side)
        when (action) {
            Action.PASS -> doPass(side, out, edge)
            Action.DRIBBLE -> doDribble(side, out, edge)
            Action.SHOOT -> doShoot(side, out, edge)
            Action.CLEAR -> doClear(side, out)
            Action.THROUGH -> doPass(side, out, edge)
            Action.CROSS -> doPass(side, out, edge)
            Action.HEADER, Action.LONG_SHOT, Action.CHIP -> doShoot(side, out, edge)
            Action.AERIAL, Action.PRESS -> doDribble(side, out, edge)
            Action.THROW_IN -> doPass(side, out, edge)
            else -> doPass(side, out, edge)
        }
        advanceClock(2 + random.nextInt(3), out)
        return out
    }

    private fun edgeFor(side: Int): Float {
        val me = team(side).strength * difficulty.userMul
        val opp = team(1 - side).strength * difficulty.aiMul
        return ((me - opp) / 100f).coerceIn(-0.25f, 0.25f)
    }

    private fun chance(p: Float): Boolean = random.nextFloat() < p

    private fun invertZone(z: Zone): Zone = when (z) {
        Zone.DEFENSE -> Zone.ATTACK
        Zone.ATTACK -> Zone.DEFENSE
        Zone.MIDFIELD -> Zone.MIDFIELD
    }

    private fun pickScorer(side: Int): String? {
        val players = squad(side)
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

    private fun doPass(side: Int, out: MutableList<MatchEvent>, edge: Float) {
        if (side == 0) stats.userPasses++ else stats.aiPasses++
        val me = team(side)
        val ok = chance((0.80f + edge * 0.6f).coerceIn(0.45f, 0.93f))
        if (ok) {
            val advancedToAttack = zone == Zone.MIDFIELD && chance(0.55f)
            when (zone) {
                Zone.DEFENSE -> zone = Zone.MIDFIELD
                Zone.MIDFIELD -> if (advancedToAttack) zone = Zone.ATTACK
                Zone.ATTACK -> { }
            }
            if (zone == Zone.ATTACK && advancedToAttack && chance(0.07f)) {
                out.add(MatchEvent(Commentary.varOffside(me.name, crew.referee), SoundCue.WHISTLE))
                possession = 1 - side
                zone = Zone.DEFENSE
                return
            }
            out.add(MatchEvent(Commentary.passOk(zone.label), SoundCue.KICK))
        } else {
            possession = 1 - side
            zone = invertZone(zone)
            out.add(MatchEvent(Commentary.passFail(), SoundCue.KICK))
        }
    }

    private fun doDribble(side: Int, out: MutableList<MatchEvent>, edge: Float) {
        val me = team(side)
        if (zone == Zone.ATTACK && chance(0.10f)) {
            out.add(MatchEvent(Commentary.varPenaltyCheck(me.name, crew.referee), SoundCue.WHISTLE))
            if (chance(0.68f)) {
                out.add(MatchEvent(Commentary.varPenaltyGiven(me.name)))
                takePenalty(side, out)
            } else {
                out.add(MatchEvent(Commentary.varPenaltyCancelled(me.name), SoundCue.BOO))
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
                out.add(MatchEvent(Commentary.foulForUser(crew.referee), SoundCue.WHISTLE))
            } else {
                possession = 1 - side
                zone = invertZone(zone)
                out.add(MatchEvent(Commentary.dribbleFail(), SoundCue.KICK))
            }
        }
    }

    private fun takePenalty(side: Int, out: MutableList<MatchEvent>) {
        val me = team(side)
        val scorer = pickScorer(side)
        var scored = false
        if (chance(0.78f)) {
            addGoal(side)
            out.add(MatchEvent(Commentary.penaltyGoal(me.name, scorer, scoreLine()), SoundCue.ROAR))
            scored = true
        } else if (chance(0.6f)) {
            out.add(MatchEvent(Commentary.penaltySaved(me.name, scorer), SoundCue.OOH))
        } else {
            out.add(MatchEvent(Commentary.penaltyWide(me.name, scorer), SoundCue.OOH))
        }
        possession = 1 - side
        zone = if (scored) Zone.MIDFIELD else Zone.DEFENSE
    }

    private fun doShoot(side: Int, out: MutableList<MatchEvent>, edge: Float) {
        val me = team(side)
        if (side == 0) stats.userShots++ else stats.aiShots++
        val zoneFactor = when (zone) {
            Zone.ATTACK -> 1.0f
            Zone.MIDFIELD -> 0.32f
            Zone.DEFENSE -> 0.06f
        }
        val goalP = ((0.34f + edge * 0.55f) * zoneFactor).coerceIn(0.02f, 0.55f)
        if (chance(goalP)) {
            val scorer = pickScorer(side)
            if (chance(0.20f)) {
                out.add(MatchEvent(Commentary.varGoalCheck(me.name, crew.referee), SoundCue.WHISTLE))
                if (chance(0.72f)) {
                    addGoal(side)
                    out.add(MatchEvent(Commentary.varGoalStands(me.name, scorer, scoreLine()), SoundCue.ROAR))
                } else {
                    out.add(MatchEvent(Commentary.varGoalDisallowed(me.name, chance(0.55f)), SoundCue.BOO))
                    possession = 1 - side
                    zone = Zone.DEFENSE
                    return
                }
            } else {
                addGoal(side)
                val line = if (side == 0) {
                    Commentary.goalUser(me.name, scorer, scoreLine())
                } else {
                    Commentary.goalAgainst(me.name, scorer, scoreLine())
                }
                out.add(MatchEvent(line, SoundCue.ROAR))
            }
            possession = 1 - side
            zone = Zone.MIDFIELD
            return
        }
        val savedP = if (zone == Zone.ATTACK) 0.42f else 0.30f
        if (chance(savedP)) {
            if (side == 0) stats.userOnTarget++ else stats.aiOnTarget++
            if (chance(0.30f)) {
                if (side == 0) stats.userCorners++ else stats.aiCorners++
                zone = Zone.ATTACK
                out.add(MatchEvent(if (side == 0) Commentary.userCorner() else Commentary.aiCorner(), SoundCue.OOH))
            } else {
                out.add(MatchEvent(if (side == 0) Commentary.userShotSaved() else Commentary.aiShotSaved(), SoundCue.OOH))
                possession = 1 - side
                zone = Zone.DEFENSE
            }
        } else {
            out.add(MatchEvent(
                if (zone == Zone.ATTACK) {
                    if (side == 0) Commentary.userShotWide() else Commentary.aiShotMissed()
                } else {
                    if (side == 0) Commentary.userShotWideFar() else Commentary.aiShotMissed()
                },
                SoundCue.OOH
            ))
            possession = 1 - side
            zone = Zone.DEFENSE
        }
    }

    private fun addGoal(side: Int) {
        if (side == 0) {
            hostScore++
            stats.userOnTarget++
        } else {
            guestScore++
            stats.aiOnTarget++
        }
    }

    private fun doClear(side: Int, out: MutableList<MatchEvent>) {
        out.add(MatchEvent(Commentary.clearOk(), SoundCue.KICK))
        possession = 1 - side
        zone = if (chance(0.55f)) Zone.DEFENSE else Zone.MIDFIELD
    }

    private fun advanceClock(by: Int, out: MutableList<MatchEvent>) {
        minute += by
        if (half == 1 && minute >= 45) {
            minute = 45
            half = 2
            possession = 0
            zone = Zone.MIDFIELD
            out.add(MatchEvent(Commentary.halfTime(scoreLine()), SoundCue.WHISTLE))
            out.add(MatchEvent(Commentary.secondHalfStart()))
            return
        }
        if (half == 2 && minute >= 90) {
            minute = 90
            if (hostScore == guestScore) {
                half = 3
                possession = 0
                zone = Zone.MIDFIELD
                out.add(MatchEvent(Commentary.extraTimeStart(scoreLine()), SoundCue.WHISTLE))
                return
            }
            finish(out)
            return
        }
        if (half == 3 && minute >= 105) {
            minute = 105
            half = 4
            possession = 0
            zone = Zone.MIDFIELD
            out.add(MatchEvent(Commentary.extraTimeHalf(), SoundCue.WHISTLE))
            return
        }
        if (half == 4 && minute >= 120) {
            minute = 120
            if (hostScore == guestScore) {
                shootout(out)
            } else {
                finish(out)
            }
        }
    }

    private fun finish(out: MutableList<MatchEvent>) {
        finished = true
        hostWon = hostScore > guestScore
        out.add(MatchEvent(Commentary.fullTime(scoreLine()), SoundCue.WHISTLE))
        when {
            hostScore > guestScore -> out.add(MatchEvent(Commentary.youWin()))
            hostScore < guestScore -> out.add(MatchEvent(Commentary.youLose()))
            else -> out.add(MatchEvent(Commentary.drawLine()))
        }
    }

    private fun shootout(out: MutableList<MatchEvent>) {
        finished = true
        decidedOnPenalties = true
        out.add(MatchEvent(Commentary.penaltiesIntro(), SoundCue.WHISTLE))
        var h = 0
        var g = 0
        for (r in 1..5) {
            val hs = chance(0.76f)
            val gs = chance(0.74f)
            if (hs) h++
            if (gs) g++
            out.add(MatchEvent(Commentary.penaltyDuelRound(r, hs, gs), if (hs) SoundCue.ROAR else SoundCue.NONE))
        }
        var extraRound = 6
        while (h == g && extraRound < 30) {
            val hs = chance(0.75f)
            val gs = chance(0.75f)
            if (hs) h++
            if (gs) g++
            out.add(MatchEvent(Commentary.penaltyDuelRound(extraRound, hs, gs), if (hs && !gs) SoundCue.ROAR else SoundCue.NONE))
            extraRound++
        }
        if (h == g) {
            if (chance(0.5f)) h++ else g++
        }
        hostPenalties = h
        guestPenalties = g
        hostWon = h > g
        out.add(MatchEvent(Commentary.penaltyDuelResult(h, g), SoundCue.WHISTLE))
    }
}
