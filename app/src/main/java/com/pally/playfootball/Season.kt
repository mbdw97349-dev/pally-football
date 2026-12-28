package com.pally.playfootball

import kotlin.random.Random

class Season(val competition: Competition, val userTeam: Team, private val rnd: Random = Random(System.currentTimeMillis())) {
    val rounds: List<List<Pair<Team, Team>>> = generateRoundRobin(competition.teams)
    val table: MutableMap<String, TableRow> = LinkedHashMap<String, TableRow>().also { m ->
        for (t in competition.teams) m[t.name] = TableRow(t)
    }
    var currentRound = 0

    fun fixtures(): List<Pair<Team, Team>> = if (currentRound < rounds.size) rounds[currentRound] else emptyList()

    fun userFixture(): Pair<Team, Team>? {
        for (f in fixtures()) {
            if (f.first.name == userTeam.name || f.second.name == userTeam.name) return f
        }
        return null
    }

    fun userOpponent(): Team? {
        val f = userFixture() ?: return null
        return if (f.first.name == userTeam.name) f.second else f.first
    }

    fun userIsHome(): Boolean = userFixture()?.first?.name == userTeam.name

    fun isFinished(): Boolean = currentRound >= rounds.size

    fun applyUserResult(userScore: Int, aiScore: Int) {
        val f = userFixture() ?: return
        val home = f.first
        val away = f.second
        val hs = if (home.name == userTeam.name) userScore else aiScore
        val as_ = if (home.name == userTeam.name) aiScore else userScore
        record(home, away, hs, as_)
        for (g in fixtures()) {
            if (g.first.name == userTeam.name || g.second.name == userTeam.name) continue
            val la = (1.25 * g.first.strength / g.second.strength).coerceIn(0.25, 3.2)
            val lb = (1.25 * g.second.strength / g.first.strength).coerceIn(0.25, 3.2)
            record(g.first, g.second, poissonSample(la, rnd), poissonSample(lb, rnd))
        }
        currentRound++
    }

    private fun record(home: Team, away: Team, hs: Int, as_: Int) {
        val h = table[home.name] ?: return
        val a = table[away.name] ?: return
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

    fun sortedTable(): List<TableRow> = table.values.sortedWith(
        compareByDescending<TableRow> { it.points }
            .thenByDescending { it.gd }
            .thenByDescending { it.gf }
            .thenBy { it.team.name }
    )

    fun userPosition(): Int {
        val list = sortedTable()
        for (i in list.indices) {
            if (list[i].team.name == userTeam.name) return i + 1
        }
        return 1
    }

    fun isChampion(): Boolean = isFinished() && sortedTable().firstOrNull()?.team?.name == userTeam.name
}

class Cup(val competition: Competition, val userTeam: Team, private val rnd: Random = Random(System.currentTimeMillis())) {
    var teams: MutableList<Team> = competition.teams.shuffled(rnd).toMutableList()
    var roundNumber = 0

    fun roundName(): String = when (teams.size) {
        16 -> "دور الستة عشر"
        8 -> "دور ربع النهائي"
        4 -> "نصف النهائي"
        2 -> "النهائي"
        else -> "الدور ${roundNumber + 1}"
    }

    fun userOpponent(): Team? {
        for (p in teams.chunked(2)) {
            if (p.size < 2) continue
            if (p[0].name == userTeam.name) return p[1]
            if (p[1].name == userTeam.name) return p[0]
        }
        return null
    }

    fun applyUserResult(userWon: Boolean): Boolean {
        val winners = mutableListOf<Team>()
        for (p in teams.chunked(2)) {
            if (p.size < 2) {
                winners.add(p[0])
                continue
            }
            val a = p[0]
            val b = p[1]
            val isUserPair = a.name == userTeam.name || b.name == userTeam.name
            if (isUserPair) {
                if (!userWon) return false
                winners.add(userTeam)
            } else {
                val la = (1.25 * a.strength / b.strength).coerceIn(0.25, 3.2)
                val lb = (1.25 * b.strength / a.strength).coerceIn(0.25, 3.2)
                val ga = poissonSample(la, rnd)
                val gb = poissonSample(lb, rnd)
                winners.add(when {
                    ga > gb -> a
                    gb > ga -> b
                    else -> if (rnd.nextFloat() < a.strength.toFloat() / (a.strength + b.strength)) a else b
                })
            }
        }
        teams = winners
        roundNumber++
        return true
    }
}
