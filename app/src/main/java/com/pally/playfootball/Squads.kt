package com.pally.playfootball

import android.content.Context
import org.json.JSONObject

data class Player(val name: String, val number: Int, val position: String)

fun positionArabic(code: String): String = when (code) {
    "G" -> "حارِس مَرمى"
    "D" -> "مُدافِع"
    "M" -> "لاعِب وَسَط"
    else -> "مُهاجِم"
}

fun startingLineup(squad: List<Player>): List<Player> {
    if (squad.isEmpty()) return emptyList()
    val chosen = ArrayList<Player>()
    chosen.addAll(squad.filter { it.position == "G" }.take(1))
    chosen.addAll(squad.filter { it.position == "D" }.take(4))
    chosen.addAll(squad.filter { it.position == "M" }.take(4))
    chosen.addAll(squad.filter { it.position == "F" }.take(2))
    val result = ArrayList<Player>()
    for (p in chosen) {
        if (result.none { it.name == p.name && it.number == p.number }) result.add(p)
    }
    if (result.size < 11) {
        for (p in squad) {
            if (result.size >= 11) break
            if (result.none { it.name == p.name && it.number == p.number }) result.add(p)
        }
    }
    return result.take(11)
}

object Squads {
    private var loaded = false
    private val map = HashMap<String, MutableList<Player>>()
    var note: String = ""

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        try {
            val files = context.assets.list("data") ?: emptyArray()
            val sorted = files.filter { it.endsWith(".json") }.sorted()
            for (f in sorted) {
                val text = context.assets.open("data/$f").bufferedReader().use { it.readText() }
                val root = JSONObject(text)
                val n = root.optString("note", "")
                if (n.isNotEmpty() && note.isEmpty()) note = n
                val teams = root.optJSONObject("teams") ?: continue
                val keys = teams.keys()
                while (keys.hasNext()) {
                    val teamName = keys.next()
                    val arr = teams.optJSONArray(teamName) ?: continue
                    val list = ArrayList<Player>()
                    for (i in 0 until arr.length()) {
                        val p = arr.optJSONArray(i) ?: continue
                        val name = p.optString(0, "")
                        if (name.isEmpty()) continue
                        list.add(Player(name, p.optInt(1, 0), p.optString(2, "M")))
                    }
                    if (list.isNotEmpty()) map[teamName] = list
                }
            }
        } catch (e: Exception) {
        }
    }

    fun forTeam(name: String): List<Player> = map[name] ?: emptyList()

    fun putTeam(name: String, players: List<Player>) {
        map[name] = players.toMutableList()
    }

    fun count(): Int = map.size
}
