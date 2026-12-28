package com.pally.playfootball

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

class TransferMarket(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("transfers", Context.MODE_PRIVATE)
    var budget: Int = 200
        private set

    fun init() {
        budget = prefs.getInt("budget", 200)
        val overrides = prefs.getString("overrides", null)
        if (overrides != null) {
            try {
                val root = JSONObject(overrides)
                val teams = root.optJSONObject("teams") ?: JSONObject()
                val keys = teams.keys()
                while (keys.hasNext()) {
                    val t = keys.next()
                    val arr = teams.optJSONArray(t) ?: continue
                    val list = ArrayList<Player>()
                    for (i in 0 until arr.length()) {
                        val p = arr.optJSONArray(i) ?: continue
                        val name = p.optString(0, "")
                        if (name.isEmpty()) continue
                        list.add(Player(name, p.optInt(1, 0), p.optString(2, "M")))
                    }
                    if (list.isNotEmpty()) Squads.putTeam(t, list)
                }
            } catch (e: Exception) {
            }
        }
    }

    fun playerRating(teamStrength: Int, p: Player): Int {
        val base = teamStrength - 12
        val h = abs((p.name + p.number).hashCode()) % 15
        val posAdj = when (p.position) {
            "F" -> 3
            "M" -> 1
            else -> 0
        }
        return (base + h + posAdj).coerceIn(55, 95)
    }

    fun price(rating: Int): Int = ((rating - 50) * 2 + 5).coerceAtLeast(1)

    private fun saveTeam(teamName: String) {
        val all = prefs.getString("overrides", "{}") ?: "{}"
        val root = try {
            JSONObject(all)
        } catch (e: Exception) {
            JSONObject()
        }
        val teams = root.optJSONObject("teams") ?: JSONObject()
        val arr = JSONArray()
        for (p in Squads.forTeam(teamName)) {
            val a = JSONArray()
            a.put(p.name)
            a.put(p.number)
            a.put(p.position)
            arr.put(a)
        }
        teams.put(teamName, arr)
        root.put("teams", teams)
        prefs.edit().putString("overrides", root.toString()).putInt("budget", budget).apply()
    }

    fun sell(teamName: String, strength: Int, player: Player): Int {
        val rating = playerRating(strength, player)
        val gain = price(rating)
        val list = Squads.forTeam(teamName).filter { !(it.name == player.name && it.number == player.number) }
        Squads.putTeam(teamName, list)
        budget += gain
        saveTeam(teamName)
        return gain
    }

    fun buy(teamName: String, fromClub: String, player: Player, cost: Int): Boolean {
        if (cost > budget) return false
        val source = Squads.forTeam(fromClub).filter { !(it.name == player.name && it.number == player.number) }
        if (source.size < 11) return false
        val dest = Squads.forTeam(teamName).toMutableList()
        var num = 2
        while (dest.any { it.number == num } && num < 99) num++
        dest.add(Player(player.name, num, player.position))
        Squads.putTeam(fromClub, source)
        Squads.putTeam(teamName, dest)
        budget -= cost
        saveTeam(fromClub)
        saveTeam(teamName)
        return true
    }
}
