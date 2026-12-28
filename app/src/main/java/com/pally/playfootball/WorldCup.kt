package com.pally.playfootball

import kotlin.random.Random

class WorldCup(val userTeam: Team, private val rnd: Random = Random(System.currentTimeMillis())) {

    val groups: List<List<Team>> = GameData.worldCup.teams.shuffled(rnd).chunked(4)
    val groupTables: MutableMap<Int, MutableMap<String, TableRow>> = HashMap()
    var userGroup: Int = groups.indexOfFirst { g -> g.any { it.name == userTeam.name } }.coerceAtLeast(0)
    var groupRound = 0
    var stage: String = "GROUP"
    var knockoutTeams: MutableList<Team> = mutableListOf()
    var eliminated = false
    var champion = false
    private val userOrder: List<Team>

    init {
        for (gi in groups.indices) {
            val map = LinkedHashMap<String, TableRow>()
            for (t in groups[gi]) map[t.name] = TableRow(t)
            groupTables[gi] = map
        }
        val myGroup = groups[userGroup]
        userOrder = myGroup.filter { it.name != userTeam.name }.shuffled(rnd)
    }

    fun currentGroupOpponent(): Team? = if (groupRound < userOrder.size) userOrder[groupRound] else null

    fun groupTableRows(gi: Int): List<TableRow> {
        val map = groupTables[gi] ?: return emptyList()
        return map.values.sortedWith(
            compareByDescending<TableRow> { it.points }
                .thenByDescending { it.gd }
                .thenByDescending { it.gf }
                .thenBy { it.team.name }
        )
    }

    private fun groupFixtures(g: List<Team>, round: Int): List<Pair<Team, Team>> = when (round) {
        0 -> listOf(Pair(g[0], g[1]), Pair(g[2], g[3]))
        1 -> listOf(Pair(g[0], g[2]), Pair(g[1], g[3]))
        else -> listOf(Pair(g[0], g[3]), Pair(g[1], g[2]))
    }

    private fun record(gi: Int, home: Team, away: Team, hs: Int, as_: Int) {
        val map = groupTables[gi] ?: return
        val h = map[home.name] ?: return
        val a = map[away.name] ?: return
        h.played++
        a.played++
        h.gf += hs
        h.ga += as_
        a.gf += as_
        a.ga += hs
        if (hs > as_) {
            h.won++
            a.lost++
        } else if (hs < as_) {
            a.won++
            h.lost++
        } else {
            h.drawn++
            a.drawn++
        }
    }

    private fun simulate(a: Team, b: Team): Pair<Int, Int> {
        val la = (1.25 * a.strength / b.strength).coerceIn(0.25, 3.2)
        val lb = (1.25 * b.strength / a.strength).coerceIn(0.25, 3.2)
        return Pair(poissonSample(la, rnd), poissonSample(lb, rnd))
    }

    fun applyGroupResult(userScore: Int, oppScore: Int) {
        val opp = currentGroupOpponent() ?: return
        for (gi in groups.indices) {
            val g = groups[gi]
            val fixtures = groupFixtures(g, groupRound)
            for (f in fixtures) {
                val isUserMatch = gi == userGroup && (f.first.name == userTeam.name || f.second.name == userTeam.name)
                if (isUserMatch) {
                    val hs = if (f.first.name == userTeam.name) userScore else oppScore
                    val as_ = if (f.first.name == userTeam.name) oppScore else userScore
                    record(gi, f.first, f.second, hs, as_)
                } else {
                    val (hs, as_) = simulate(f.first, f.second)
                    record(gi, f.first, f.second, hs, as_)
                }
            }
        }
        groupRound++
        if (groupRound >= 3) {
            buildKnockout()
        }
    }

    private fun buildKnockout() {
        val firsts = ArrayList<TableRow>()
        val seconds = ArrayList<TableRow>()
        val thirds = ArrayList<TableRow>()
        for (gi in groups.indices) {
            val rows = groupTableRows(gi)
            if (rows.size >= 3) {
                firsts.add(rows[0])
                seconds.add(rows[1])
                thirds.add(rows[2])
            }
        }
        thirds.sortWith(
            compareByDescending<TableRow> { it.points }
                .thenByDescending { it.gd }
                .thenByDescending { it.gf }
        )
        val bestThirds = thirds.take(8)
        val qualified = ArrayList<Team>()
        qualified.addAll(firsts.map { it.team })
        qualified.addAll(seconds.map { it.team })
        qualified.addAll(bestThirds.map { it.team })
        val sortedQualified = qualified.sortedByDescending { it.strength }
        val bracket = ArrayList<Team>(32)
        for (i in 0 until 16) {
            bracket.add(sortedQualified[i])
            bracket.add(sortedQualified[31 - i])
        }
        knockoutTeams = bracket
        stage = "R32"
        if (knockoutTeams.none { it.name == userTeam.name }) {
            eliminated = true
            stage = "DONE"
        }
    }

    fun isKnockout(): Boolean = stage != "GROUP" && stage != "DONE"

    fun roundName(): String = when (stage) {
        "GROUP" -> "دور المجموعات"
        "R32" -> "دور الـ 32"
        "R16" -> "دور الـ 16"
        "QF" -> "ربع النهائي"
        "SF" -> "نصف النهائي"
        "FINAL" -> "النهائي"
        else -> ""
    }

    fun knockoutOpponent(): Team? {
        if (!isKnockout()) return null
        val idx = knockoutTeams.indexOfFirst { it.name == userTeam.name }
        if (idx < 0) return null
        val pairIdx = if (idx % 2 == 0) idx + 1 else idx - 1
        if (pairIdx < 0 || pairIdx >= knockoutTeams.size) return null
        return knockoutTeams[pairIdx]
    }

    fun applyKnockoutResult(userWon: Boolean) {
        if (!isKnockout()) return
        val idx = knockoutTeams.indexOfFirst { it.name == userTeam.name }
        if (idx < 0) {
            eliminated = true
            stage = "DONE"
            return
        }
        val winners = ArrayList<Team>()
        var i = 0
        while (i + 1 < knockoutTeams.size) {
            val a = knockoutTeams[i]
            val b = knockoutTeams[i + 1]
            if (a.name == userTeam.name || b.name == userTeam.name) {
                if (userWon) winners.add(userTeam) else {
                    eliminated = true
                    stage = "DONE"
                    return
                }
            } else {
                val (ga, gb) = simulate(a, b)
                winners.add(
                    when {
                        ga > gb -> a
                        gb > ga -> b
                        else -> if (rnd.nextFloat() < a.strength.toFloat() / (a.strength + b.strength)) a else b
                    }
                )
            }
            i += 2
        }
        knockoutTeams = winners
        stage = when (knockoutTeams.size) {
            16 -> "R16"
            8 -> "QF"
            4 -> "SF"
            2 -> "FINAL"
            1 -> {
                if (knockoutTeams[0].name == userTeam.name) champion = true
                "DONE"
            }
            else -> "DONE"
        }
    }
}
