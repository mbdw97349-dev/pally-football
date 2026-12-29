#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v2026.12: friends' feedback fixes.
1) 2026-27 squads: season labels updated, Real Madrid's current 2026-27 squad applied
   (build_squads.py fetches the 2026-27 season pages first; this patch guarantees the
   named club and removes departed players).
2) One strength per team, identical in every competition (la liga = champions league = world cup).
3) Real FIFA World Cup 2026 draw: 12 groups A-L in the real order (no random shuffle).
4) One match screen: the whole screen is built once; action buttons are always enabled,
   never locked by commentary and never rebuilt into a second disabled screen.
Bumps version to 2026.12 (versionCode 12)."""
import os, re, json, glob, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
PKG = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball")
MA = os.path.join(PKG, "MainActivity.kt")
DK = os.path.join(PKG, "Data.kt")
WC = os.path.join(PKG, "WorldCup.kt")
BG = os.path.join(ROOT, "app", "build.gradle.kts")
DATA_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "data")


def read(p):
    return open(p, encoding="utf-8").read()


def write(p, s):
    open(p, "w", encoding="utf-8").write(s)


missing = []


def rep(s, old, new, label):
    if old not in s:
        missing.append(label)
        print("MISS " + label)
        return s
    print("OK   " + label)
    return s.replace(old, new, 1)


def rep_between(s, start, end, new, label):
    i = s.find(start)
    if i < 0:
        missing.append(label + " (start)")
        print("MISS " + label + " (start)")
        return s
    j = s.find(end, i + len(start))
    if j < 0:
        missing.append(label + " (end)")
        print("MISS " + label + " (end)")
        return s
    print("OK   " + label)
    return s[:i] + new + s[j:]


# ---------------------------------------------------------------------------
# 3 + 2. World Cup 2026 real final draw groups (A-L) + one strength per team
# ---------------------------------------------------------------------------

WC_GROUPS = [
    ["المكسيك", "جنوب أفريقيا", "كوريا الجنوبية", "التشيك"],
    ["كندا", "البوسنة والهرسك", "قطر", "سويسرا"],
    ["البرازيل", "المغرب", "هايتي", "إسكتلندا"],
    ["الولايات المتحدة", "باراغواي", "أستراليا", "تركيا"],
    ["ألمانيا", "كوراساو", "ساحل العاج", "الإكوادور"],
    ["هولندا", "اليابان", "السويد", "تونس"],
    ["بلجيكا", "مصر", "إيران", "نيوزيلندا"],
    ["إسبانيا", "الرأس الأخضر", "السعودية", "أوروغواي"],
    ["فرنسا", "السنغال", "العراق", "النرويج"],
    ["الأرجنتين", "الجزائر", "النمسا", "الأردن"],
    ["البرتغال", "الكونغو الديمقراطية", "أوزبكستان", "كولومبيا"],
    ["إنجلترا", "كرواتيا", "غانا", "بنما"],
]

NATION_STRENGTH = {
    "إسبانيا": 90, "الأرجنتين": 90, "فرنسا": 89, "إنجلترا": 88, "البرازيل": 88,
    "البرتغال": 87, "ألمانيا": 86, "هولندا": 85, "بلجيكا": 84, "كرواتيا": 83,
    "المغرب": 83, "كولومبيا": 82, "أوروغواي": 82, "السويد": 81, "سويسرا": 81,
    "السنغال": 81, "اليابان": 80, "المكسيك": 80, "النمسا": 79, "النرويج": 79,
    "الإكوادور": 79, "الولايات المتحدة": 79, "إيران": 78, "كوريا الجنوبية": 78,
    "تركيا": 78, "أستراليا": 77, "باراغواي": 77, "الجزائر": 77, "مصر": 77,
    "ساحل العاج": 77, "إسكتلندا": 76, "كندا": 76, "التشيك": 75, "تونس": 75,
    "غانا": 75, "البوسنة والهرسك": 74, "الكونغو الديمقراطية": 73, "جنوب أفريقيا": 73,
    "أوزبكستان": 72, "السعودية": 72, "قطر": 72, "العراق": 72, "الأردن": 70,
    "الرأس الأخضر": 70, "بنما": 69, "نيوزيلندا": 68, "هايتي": 66, "كوراساو": 66,
}

DOMESTIC = ["epl", "laliga", "seriea", "bundesliga", "ligue1", "egypt", "tunisia", "syria", "iraq"]


def patch_data_kt():
    s = read(DK)
    block_re = re.compile(
        r'(    val (\w+) = Competition\(\n        "(\w+)", "([^"]*)",\n        listOf\(\n)(.*?)(\n        \),\n        CompetitionType\.)',
        re.S)
    blocks = list(block_re.finditer(s))
    if not blocks:
        missing.append("Data.kt competition blocks")
        print("MISS Data.kt competition blocks")
        return
    parsed = []
    for m in blocks:
        items = [(mm.group(1), int(mm.group(2))) for mm in re.finditer(r't\("([^"]+)", (\d+)\)', m.group(5))]
        parsed.append({"match": m, "id": m.group(3), "items": items})

    strengths = {}
    # domestic leagues first: their order is the quality order, gives the canonical value
    for b in parsed:
        if b["id"] in DOMESTIC:
            for name, st in b["items"]:
                if name not in strengths:
                    strengths[name] = st
    for b in parsed:
        if b["id"] == "worldcup" or b["id"] in DOMESTIC:
            continue
        for name, st in b["items"]:
            if name not in strengths:
                strengths[name] = st
    wc_names = [n for g in WC_GROUPS for n in g]
    for b in parsed:
        if b["id"] == "worldcup":
            existing = dict(b["items"])
            for n in wc_names:
                if n in NATION_STRENGTH:
                    strengths[n] = NATION_STRENGTH[n]
                elif n not in strengths:
                    strengths[n] = existing.get(n, 72)

    out = s
    for b in reversed(parsed):
        m = b["match"]
        names = wc_names if b["id"] == "worldcup" else [n for n, _ in b["items"]]
        lines = ['                t("%s", %d)' % (n, strengths.get(n, 72)) for n in names]
        new_block = m.group(1) + ",\n".join(lines) + m.group(6)
        out = out[:m.start()] + new_block + out[m.end():]
    write(DK, out)
    print("OK   Data.kt: one strength per team + real World Cup 2026 draw order (%d teams)" % len(wc_names))


def patch_worldcup_kt():
    s = read(WC)
    s = rep(s,
            "    val groups: List<List<Team>> = GameData.worldCup.teams.shuffled(rnd).chunked(4)",
            "    // Real FIFA World Cup 2026 draw: GameData.worldCup.teams is stored in draw order,\n"
            "    // four teams per group, groups A to L (never shuffled).\n"
            "    val groups: List<List<Team>> = GameData.worldCup.teams.chunked(4)",
            "WorldCup fixed groups")
    if "fun groupLetter" not in s:
        s = rep(s,
                "    fun currentGroupOpponent(): Team? = if (groupRound < userOrder.size) userOrder[groupRound] else null",
                "    fun groupLetter(gi: Int): String = if (gi in 0..11) \"ABCDEFGHIJKL\".substring(gi, gi + 1) else \"\"\n\n"
                "    fun currentGroupOpponent(): Team? = if (groupRound < userOrder.size) userOrder[groupRound] else null",
                "WorldCup groupLetter")
    write(WC, s)


# ---------------------------------------------------------------------------
# 4. One match screen, all action buttons always enabled
# ---------------------------------------------------------------------------

NEW_BUILD_MATCH_UI = r'''    private fun buildMatchUi() {
        val eng = engine ?: return
        content.removeAllViews()
        actionButtons.clear()
        matchButtonsBox = null
        matchButtonsKey = ""
        scroll.scrollTo(0, 0)

        addHeader("${eng.userTeam.name} ضد ${eng.opponentTeam.name}", 22f)
        val status = TextView(this)
        status.textSize = 19f
        status.setTextColor(Color.WHITE)
        status.setPadding(0, dp(4), 0, dp(8))
        status.text = Lang.tr(statusText(eng))
        status.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        content.addView(status)
        matchStatusView = status
        val pitch = PitchView(this, eng)
        pitch.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(238)
        )
        content.addView(pitch)
        pitchView = pitch
        val voiceProblem = voiceProblemMessage()
        if (voiceProblem != null) addInfo(voiceProblem)
        if (trainingMode) {
            addInfo("وضع التدريب: جرّب كل الأزرار بحرية، لا يوجد وقت ولا نتيجة نهائية. المباراة لا تنتهي.")
            addButton("شرح كل الأزرار", "شرح أزرار اللعب والأفعال المتاحة") {
                sayNow("الأزرار: " + Action.values().joinToString("، ") { it.label + ": " + it.description })
            }
        }
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        content.addView(box)
        matchButtonsBox = box
        refreshMatchButtons(true)
        addButton("بطاقات اللاعبين", "بطاقات اللاعبين: التقييم والأهداف لكل لاعب في فريقك") { showPlayerCards() }
        addButton("طاقم التحكيم", "أسماء حكم الساحة والمساعدين والحكم الرابع وحكم الفار ومساعد الفار") { speakReferee() }
        addButton("الوضع الحالي", "إعادة قراءة الدقيقة والنتيجة ومكان الكرة") { readSituation() }
        addButton("الإحصائيات", "عرض إحصائيات المباراة") { showStats(true) }
        addButton("تخطي المقدمة", "تخطي مقدمة المباراة والتشكيلات") { skipIntro() }
        addButton("الخروج من المباراة", "الخروج من المباراة والعودة للقائمة الرئيسية") { leaveMatchToHome() }
    }

    private fun addMatchButton(label: String, description: String?, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = Lang.tr(label)
        b.textSize = 19f
        b.isAllCaps = false
        b.minHeight = dp(62)
        b.minimumHeight = dp(62)
        b.setTextColor(Color.WHITE)
        b.backgroundTintList = ColorStateList.valueOf(accent)
        b.contentDescription = Lang.tr(if (description.isNullOrBlank()) label else description)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(8)
        b.layoutParams = lp
        b.setOnClickListener { onClick() }
        b.isEnabled = true
        b.isFocusable = true
        val box = matchButtonsBox
        if (box != null) box.addView(b) else content.addView(b)
        return b
    }

    private fun refreshMatchButtons(force: Boolean = false) {
        val eng = engine ?: return
        val box = matchButtonsBox ?: return
        val sp = eng.pendingSetPiece
        val key = "${sp ?: "none"}|${chosenTaker}|${eng.selectedTaker}|${eng.userSubsLeft}"
        if (!force && key == matchButtonsKey && actionButtons.isNotEmpty()) {
            for (b in actionButtons) b.isEnabled = true
            return
        }
        matchButtonsKey = key
        box.removeAllViews()
        actionButtons.clear()
        if (sp != null && sp != SetPiece.GOAL_KICK && chosenTaker == null) {
            val prompt = TextView(this)
            prompt.text = Lang.tr(setPiecePromptText(sp) + ": اختر اللاعب المنفذ من الأزرار")
            prompt.textSize = 18f
            prompt.setTextColor(Color.rgb(210, 220, 230))
            prompt.setPadding(0, dp(6), 0, dp(8))
            box.addView(prompt)
            val cands = eng.takerCandidates(sp)
            for (p in cands) {
                val label = "${p.name} (${positionArabic(p.position)})"
                val b = addMatchButton(label, "اختيار ${p.name} لتنفيذ ${setPiecePromptText(sp)}") {
                    chosenTaker = p.name
                    eng.setTaker(p.name)
                    refreshMatchButtons(true)
                    sayNow("المنفذ: ${p.name}")
                }
                actionButtons.add(b)
            }
        } else if (sp != null) {
            val prompt = TextView(this)
            prompt.text = Lang.tr(setPiecePromptText(sp) + ": المنفذ ${chosenTaker ?: eng.selectedTaker ?: "غير محدد"}. اختر من الأزرار")
            prompt.textSize = 18f
            prompt.setTextColor(Color.rgb(210, 220, 230))
            prompt.setPadding(0, dp(6), 0, dp(8))
            box.addView(prompt)
            val opts = setPieceOptions(sp)
            for (i in opts.indices) {
                val b = addMatchButton(opts[i], opts[i]) { onSetPiece(i) }
                actionButtons.add(b)
            }
        } else {
            for (a in Action.values()) {
                val b = addMatchButton(a.label, "${a.label}. ${a.description}") { onAction(a) }
                actionButtons.add(b)
            }
            val sub = addMatchButton("تبديل (متبقي ${eng.userSubsLeft})", "تبديل: إدخال لاعب من البدلاء مكان لاعب أساسي") { onSubstitution() }
            actionButtons.add(sub)
        }
        for (b in actionButtons) b.isEnabled = true
    }

'''

NEW_ENABLE = r'''    private fun setActionButtonsEnabled(enabled: Boolean) {
        // One match screen: the action buttons stay active the whole match; commentary never locks them.
        for (b in actionButtons) b.isEnabled = true
    }

'''

NEW_BEGIN_TAIL = r'''        onSpeechIdle = {
            preMatchPhase = false
            enqueueSpeech(promptLine(eng))
        }
        enqueueEvents(startEvents)
        if (!speechRunning) {
            val cb = onSpeechIdle
            onSpeechIdle = null
            cb?.invoke()
        }
    }

'''

NEW_ON_ACTION = r'''    private fun onAction(action: Action) {
        val eng = engine ?: return
        if (eng.finished) return
        if (speechRunning) stopSpeech()
        preMatchPhase = false
        val events = eng.playTurn(action)
        handleEvents(eng, events)
    }

    private fun onSetPiece(choice: Int) {
        val eng = engine ?: return
        if (eng.finished) return
        if (speechRunning) stopSpeech()
        preMatchPhase = false
        val events = eng.playSetPiece(choice)
        chosenTaker = null
        handleEvents(eng, events)
    }

    private fun handleEvents(eng: MatchEngine, events: List<MatchEvent>) {
        updateStatus(eng)
        sound.setIntensity(eng.intensity())
        if (!eng.finished) {
            refreshMatchButtons()
            onSpeechIdle = {
                updateStatus(eng)
                refreshMatchButtons()
            }
            enqueueEvents(events)
            enqueueSpeech(promptLine(eng))
        } else {
            onSpeechIdle = {
                sound.stopMatchAmbience()
                showResultScreen(eng)
            }
            enqueueEvents(events)
            if (events.isEmpty()) {
                sound.stopMatchAmbience()
                showResultScreen(eng)
            }
        }
    }

    private fun onSubstitution() {
        val eng = engine ?: return
        if (speechRunning) stopSpeech()
        preMatchPhase = false
        val ev = eng.doSubstitution()
        if (ev == null) {
            sayNow("لا يوجد المزيد من التبديلات")
            return
        }
        updateStatus(eng)
        refreshMatchButtons()
        onSpeechIdle = {
            updateStatus(eng)
            refreshMatchButtons()
        }
        enqueueEvents(listOf(ev))
    }

    private fun skipIntro() {
        val eng = engine ?: return
        if (!preMatchPhase && !speechRunning) {
            sayNow("المقدمة انتهت")
            return
        }
        stopSpeech()
        preMatchPhase = false
        updateStatus(eng)
        refreshMatchButtons()
        onSpeechIdle = {
            updateStatus(eng)
            refreshMatchButtons()
        }
        enqueueSpeech(promptLine(eng))
    }

'''

NEW_RESUME = r'''    private fun resumeMatch() {
        val eng = engine ?: return
        if (eng.finished) {
            showResultScreen(eng)
            return
        }
        buildMatchUi()
        updateStatus(eng)
        onSpeechIdle = {
            updateStatus(eng)
            refreshMatchButtons()
        }
        enqueueSpeech(promptLine(eng))
        sound.startMatchAmbience()
    }

'''


def patch_mainactivity():
    s = read(MA)
    s = rep(s,
            "    private val actionButtons = mutableListOf<Button>()\n",
            "    private val actionButtons = mutableListOf<Button>()\n"
            "    private var matchButtonsBox: LinearLayout? = null\n"
            "    private var matchButtonsKey: String = \"\"\n",
            "match button fields")
    s = rep_between(s,
                    "    private fun buildMatchUi() {",
                    "    private fun Formation.denfLabel(): String",
                    NEW_BUILD_MATCH_UI,
                    "buildMatchUi rewritten")
    s = rep_between(s,
                    "    private fun setActionButtonsEnabled(enabled: Boolean) {",
                    "    private fun startMatchScreen(",
                    NEW_ENABLE,
                    "setActionButtonsEnabled always enabled")
    s = rep_between(s,
                    "        setActionButtonsEnabled(false)\n        onSpeechIdle = {\n            preMatchPhase = false\n            enqueueSpeech(promptLine(eng))\n            onSpeechIdle = { setActionButtonsEnabled(true) }\n        }\n        enqueueEvents(startEvents)",
                    "    private fun onAction(action: Action) {",
                    NEW_BEGIN_TAIL,
                    "beginMatchScreen always active")
    s = rep_between(s,
                    "    private fun onAction(action: Action) {",
                    "    private fun readSituation() {",
                    NEW_ON_ACTION,
                    "onAction/handleEvents/onSubstitution/skipIntro rewritten")
    s = rep_between(s,
                    "    private fun resumeMatch() {",
                    "    private fun showResultScreen(eng: MatchEngine) {",
                    NEW_RESUME,
                    "resumeMatch rewritten")
    # world cup group letter in the screens
    s = rep(s,
            'addInfo("مجموعتك: " + w.groups[w.userGroup].joinToString("، ") { it.name })',
            'addInfo("المجموعة " + w.groupLetter(w.userGroup) + ": " + w.groups[w.userGroup].joinToString("، ") { it.name })',
            "world cup group letter line")
    s = rep(s,
            'addHeader("مجموعة ${w.userTeam.name}", 22f)',
            'addHeader("المجموعة ${w.groupLetter(w.userGroup)} — ${w.userTeam.name}", 22f)',
            "world cup group screen letter")
    write(MA, s)


# ---------------------------------------------------------------------------
# 1. 2026-27 squads data
# ---------------------------------------------------------------------------

REAL_MADRID_2026_27 = [
    ["ثيباوت كورتوا", 1, "G"],
    ["أندريي لونين", 13, "G"],
    ["راؤول أسينسيو", 2, "D"],
    ["إدير ميليتاو", 3, "D"],
    ["ديان هويجسين", 4, "D"],
    ["ترينت أليكساندر أرنولد", 12, "D"],
    ["إبراهيما كونات", 16, "D"],
    ["مارس كوكوريلا", 17, "D"],
    ["ألفارو كاريراس", 18, "D"],
    ["أنتونيو روديغر", 22, "D"],
    ["فيرلاند ميندي", 23, "D"],
    ["دينزيل دومفرييس", 24, "D"],
    ["جود بيلينغهام", 5, "M"],
    ["إدواردو كامافينغا", 6, "M"],
    ["فيديريكو فالفيردي", 8, "M"],
    ["أوريليين تشواميني", 14, "M"],
    ["أردا غلر", 15, "M"],
    ["بيرناردو سيلفا", 20, "M"],
    ["تياغو بيتارتش", 27, "M"],
    ["فينيسيوس جونيور", 7, "F"],
    ["إندريك", 9, "F"],
    ["كيليان مبابي", 10, "F"],
    ["رودريغو", 11, "F"],
    ["كارلوس إسبي", 19, "F"],
    ["براهيم دياز", 21, "F"],
    ["يان ديوماند", 25, "F"],
]

SQUAD_OVERRIDES_2026_27 = {
    "ريال مدريد": REAL_MADRID_2026_27,
}

# players who moved for 2026-27: make sure they sit in their new club, not the old one
ADD_PLAYERS_2026_27 = {
    "ريال بيتيس": [["داني سيبالوس", 25, "M"]],
    "فيورنتينا": [["فرانكو ماستانتوونو", 30, "F"]],
}

NEW_NOTE = ("تشكيلات موسم 2026-27 محدّثة 29 ديسمبر 2026 من مصادر ويكيبيديا، "
            "وأبرزها تشكيلة ريال مدريد الرسمية لموسم 2026-27. "
            "أسماء لاعبي الأندية الأوروبية والمنتخبات منقولة صوتيًا إلى العربية؛ بعض الأندية الصغيرة قد تكون تشكيلاتها ناقصة.")


def patch_squads():
    files = sorted(glob.glob(os.path.join(DATA_DIR, "squads_*.json")))
    if not files:
        missing.append("squads json")
        print("MISS squads json")
        return
    eu_path = os.path.join(DATA_DIR, "squads_eu.json")
    done_override = False
    for f in files:
        d = json.load(open(f, encoding="utf-8"))
        d["season"] = "2026-27"
        d["data_date"] = "2026-12-29"
        d["note"] = NEW_NOTE
        teams = d.get("teams", {})
        for team, squad in SQUAD_OVERRIDES_2026_27.items():
            if team in teams or (f == eu_path and not done_override):
                teams[team] = [row[:] for row in squad]
                done_override = True
                print("OK   squad override: %s (%d players) in %s" % (team, len(squad), os.path.basename(f)))
        moved_names = {p[0]: dest for dest, plist in ADD_PLAYERS_2026_27.items() for p in plist}
        for team, squad in teams.items():
            cleaned = [row for row in squad if not (row and row[0] in moved_names and team != moved_names[row[0]])]
            if team in ADD_PLAYERS_2026_27:
                for np in ADD_PLAYERS_2026_27[team]:
                    cleaned = [row for row in cleaned if not (row and row[0] == np[0])]
                    cleaned.append(np[:])
            if cleaned != squad:
                teams[team] = cleaned
        d["teams"] = teams
        write(f, json.dumps(d, ensure_ascii=False))
    # sanity: the named players must be present in Real Madrid, departed ones must not
    d = json.load(open(eu_path, encoding="utf-8"))
    rm = d["teams"].get("ريال مدريد", [])
    names = [p[0] for p in rm]
    want = ["يان ديوماند", "بيرناردو سيلفا"]
    gone = ["داني سيبالوس", "فرانكو ماستانتوونو", "دافيد ألابا", "داني كارفاخال"]
    betis = [p[0] for p in d["teams"].get("ريال بيتيس", [])]
    viola = [p[0] for p in d["teams"].get("فيورنتينا", [])]
    ok = (all(w in names for w in want) and all(g not in names for g in gone) and len(names) >= 20
          and "داني سيبالوس" in betis and "فرانكو ماستانتوونو" in viola)
    print("[v2026.12] Real Madrid squad: %d players, new signings ok=%s" % (len(names), ok))
    if not ok:
        missing.append("Real Madrid squad check")


# ---------------------------------------------------------------------------
def patch_version():
    g = read(BG)
    g, n1 = re.subn(r'versionCode\s*=\s*\d+', 'versionCode = 12', g)
    g, n2 = re.subn(r'versionName\s*=\s*"[^"]*"', 'versionName = "2026.12"', g)
    if n1 != 1 or n2 != 1:
        missing.append("version bump %d %d" % (n1, n2))
        print("MISS version bump")
    else:
        print("OK   version 2026.12 (12)")
    write(BG, g)


patch_data_kt()
patch_worldcup_kt()
patch_mainactivity()
patch_squads()
patch_version()

if missing:
    print("PATCH v2026.12 FAILED, missing anchors: " + ", ".join(missing))
    sys.exit(1)
print("v2026.12 patch applied")
