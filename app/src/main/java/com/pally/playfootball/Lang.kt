package com.pally.playfootball

object Lang {
    var code: String = "ar"

    private val map = HashMap<String, Array<String>>()
    private val pats = ArrayList<Array<String>>()
    private var loaded = false

    fun isRtl(): Boolean = code == "ar"

    fun label(): String = when (code) {
        "en" -> "English"
        "es" -> "Espa\u00f1ol"
        "fr" -> "Fran\u00e7ais"
        else -> "\u0627\u0644\u0639\u0631\u0628\u064a\u0629"
    }

    fun pick(ar: String, en: String, es: String, fr: String): String = when (code) {
        "en" -> en
        "es" -> es
        "fr" -> fr
        else -> ar
    }

    internal fun add(ar: String, en: String, es: String, fr: String) {
        if (ar.contains("{}")) pats.add(arrayOf(ar, en, es, fr))
        else map[ar] = arrayOf(en, es, fr)
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        LangData11.fill(this)
        LangData12.fill(this)
        LangData13.fill(this)
        LangData14.fill(this)
        LangData21.fill(this)
        LangData22.fill(this)
        LangData23.fill(this)
        LangData31.fill(this)
        LangData32.fill(this)
        pats.sortByDescending { it[0].replace("{}", "").length }
    }

    private fun idx(): Int = when (code) {
        "en" -> 0
        "es" -> 1
        "fr" -> 2
        else -> -1
    }

    fun tr(s: String): String = trDepth(s, 0)

    private fun trDepth(s: String, d: Int): String {
        if (code == "ar" || s.isEmpty()) return s
        val i = idx()
        if (i < 0) return s
        ensureLoaded()
        val e = map[s]
        if (e != null) return e[i]
        if (d < 2) {
            for (p in pats) {
                val r = matchTemplate(p, s, i, d)
                if (r != null) return r
            }
        }
        return s
    }

    private fun matchTemplate(p: Array<String>, s: String, i: Int, d: Int): String? {
        val tpl = p[0]
        val outTpl = p[1 + i]
        val parts = tpl.split("{}")
        val groups = ArrayList<String>()
        var pos = 0
        for (k in parts.indices) {
            val part = parts[k]
            if (k == 0) {
                if (!s.startsWith(part)) return null
                pos = part.length
            } else if (part.isEmpty()) {
                if (k != parts.size - 1) return null
                groups.add(s.substring(pos))
                pos = s.length
            } else {
                val j = s.indexOf(part, pos)
                if (j < 0) return null
                groups.add(s.substring(pos, j))
                pos = j + part.length
            }
        }
        if (pos != s.length) return null
        var out = outTpl
        for (g in groups) {
            val gi = out.indexOf("{}")
            if (gi < 0) break
            out = out.substring(0, gi) + trDepth(g, d + 1) + out.substring(gi + 2)
        }
        return out
    }
}
