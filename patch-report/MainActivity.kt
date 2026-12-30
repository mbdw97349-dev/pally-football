package com.pally.playfootball

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

private const val DEFAULT_SERVER_URL = "wss://pally-football-online.onrender.com"

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var speaker: Speaker
    private lateinit var sound: SoundFx
    private lateinit var market: TransferMarket
    private lateinit var scroll: ScrollView
    private lateinit var content: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private val speechQueue = ArrayDeque<SpeechItem>()
    private var speechRunning = false
    private var awaitingTts = false
    private var onSpeechIdle: (() -> Unit)? = null
    private val ttsTimeoutRunnable = Runnable {
        if (awaitingTts) {
            awaitingTts = false
            runNextSpeech()
        }
    }
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var difficulty = Difficulty.MEDIUM
    private var voiceEnabled = true
    private var sfxEnabled = true
    private var musicEnabled = true
    private var commentaryLang = "ar"
    private var googleName = ""
    private var serverUrl = ""
    private var myGuestName = ""

    private var season: Season? = null
    private var cup: Cup? = null
    private var wc: WorldCup? = null
    private var leagueCup: LeaguePhaseCup? = null
    private var legendsMode = false

    private var engine: MatchEngine? = null
    private var matchFinishedHandler: ((MatchEngine) -> Unit)? = null
    private var matchStatusView: TextView? = null
    private var pitchView: PitchView? = null
    private var chosenTaker: String? = null
    private var lastSpeechCue: SoundCue = SoundCue.NONE
    private var chosenFormation: Formation = Formations.default
    private var trainingMode = false
    private val actionButtons = mutableListOf<Button>()
    private var preMatchPhase = false

    private var shootout: Shootout? = null

    private var onlineClient: OnlineClient? = null
    private var onlinePhase = "none"
    private var roomCode = ""
    private var role = ""
    private var joinCode = ""
    private var pendingOnlineAction = ""
    private var onlineHostTeam = ""
    private var onlineGuestTeam = ""
    private var onlineHostName = ""
    private var onlineGuestName = ""
    private var onlineComp = ""
    private var onlineDiff = "MEDIUM"
    private var duel: DuelEngine? = null
    private var onlineSeq = 0
    private var onlineLastSeq = -1
    private var oMinute = 0
    private var oHs = 0
    private var oGs = 0
    private var oPoss = 0
    private var oZone = Zone.MIDFIELD
    private var oFinished = false
    private val onlineButtons = mutableListOf<Button>()
    private var onlineMyTurn = false
    private val friends = mutableListOf<String>()
    private val chatMessages = mutableListOf<String>()
    private var chatWith = ""
    private var pendingInviteFriend = ""
    private var recorder: MediaRecorder? = null
    private var recFile: File? = null
    private var recording = false

    private var connectTries = 0
    private var connectFailed = false
    private var connectStatusView: TextView? = null
    private val connectWatchRunnable = object : Runnable {
        override fun run() {
            if (onlinePhase != "connecting") return
            val c = onlineClient
            if (c != null && c.isConnected()) {
                connectTries = 0
                return
            }
            connectTries++
            if (connectTries == 2) sayNow("السيرفر قيد التشغيل، أول اتصال قد يأخذ حتى دقيقة. انتظر من فضلك")
            if (connectTries >= 2 && connectTries % 2 == 0) c?.retryNow()
            if (connectTries >= 14) {
                connectFailed = true
                updateConnectingText()
                sayNow("تعذر الاتصال بالسيرفر. تأكد من الإنترنت ثم اضغط إعادة المحاولة")
                return
            }
            updateConnectingText()
            handler.postDelayed(this, 6000L)
        }
    }

    private data class SpeechItem(val text: String, val cue: SoundCue)

    private class Shootout(val userTeam: Team, val oppTeam: Team) {
        var userGoals = 0
        var aiGoals = 0
        var userKicks = 0
        var aiKicks = 0
        var round = 1
        var userShooting = true
        var sudden = false
        var finished = false
        var userWon = false
    }

    private val bgColor = Color.rgb(14, 18, 24)
    private val accent = Color.rgb(24, 90, 157)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("kora", MODE_PRIVATE)
        difficulty = Difficulty.values()[prefs.getInt("difficulty", 1).coerceIn(0, 2)]
        sfxEnabled = prefs.getBoolean("sfx", true)
        musicEnabled = prefs.getBoolean("music", true)
        commentaryLang = prefs.getString("lang", "ar") ?: "ar"
        chosenFormation = Formations.byName(prefs.getString("formation", null))
        googleName = prefs.getString("google_name", "") ?: ""
        serverUrl = prefs.getString("server_url", DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
        if (serverUrl.isBlank()) serverUrl = DEFAULT_SERVER_URL
        myGuestName = prefs.getString("guest_name", "") ?: ""
        if (myGuestName.isEmpty()) {
            myGuestName = "لاعب" + Random.nextInt(1000, 9999)
            prefs.edit().putString("guest_name", myGuestName).apply()
        }

        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        scroll = ScrollView(this)
        scroll.setBackgroundColor(bgColor)
        scroll.isFillViewport = true
        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(20), dp(24), dp(20), dp(48))
        scroll.addView(content)
        setContentView(scroll)

        Commentary.language = commentaryLang
        speaker = Speaker(this)
        if (!prefs.contains("voice_v3")) {
            // force commentary ON once for v2026.3 (older builds could leave it off)
            voiceEnabled = true
            prefs.edit().putBoolean("voice", true).putBoolean("voice_v2", true).putBoolean("voice_v3", true).apply()
        } else {
            voiceEnabled = prefs.getBoolean("voice", true)
        }
        speaker.ttsEnabled = voiceEnabled
        speaker.setCommentaryLanguage(commentaryLang)
        speaker.onAnnounce = null
        speaker.onUtteranceFinished = { onSpeechUtteranceDone() }
        speaker.init()

        Squads.load(this)
        Legends.load(this)
        Achievements.init(this)
        market = TransferMarket(this)
        market.init()

        sound = SoundFx(this)
        sound.sfxEnabled = sfxEnabled
        sound.musicEnabled = musicEnabled
        sound.init()

        sound.startMusic()
        showHome(speak = false)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        speechQueue.clear()
        scope.cancel()
        try {
            onlineClient?.disconnect()
        } catch (e: Exception) {
        }
        speaker.release()
        sound.release()
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        finishOrPauseAudio()
    }

    override fun onStop() {
        super.onStop()
        finishOrPauseAudio()
    }

    private fun finishOrPauseAudio() {
        try { stopSpeech() } catch (e: Exception) {}
        try { sound.stopAll() } catch (e: Exception) {}
    }

    private fun confirmExitGame() {
        AlertDialog.Builder(this)
            .setTitle("هل تريد الخروج؟")
            .setMessage("سيتم إيقاف المباراة والموسيقى وكل الأصوات.")
            .setPositiveButton("نعم") { _, _ ->
                try { stopSpeech() } catch (e: Exception) {}
                try { sound.stopAll() } catch (e: Exception) {}
                try { speaker.stop() } catch (e: Exception) {}
                finish()
            }
            .setNegativeButton("لا", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        speaker.ttsEnabled = voiceEnabled
        if (speaker.initFailed || (!speaker.initDone && !speaker.isInitializing)) speaker.retryInit()
        val inMatch = engine != null || shootout != null || onlinePhase == "match"
        if (inMatch) sound.startMatchAmbience() else sound.startMusic()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        confirmExitGame()
    }
    private fun myName(): String = if (googleName.isNotEmpty()) googleName else myGuestName

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun addHeader(text: String, size: Float = 25f) {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = size
        tv.setTextColor(Color.WHITE)
        tv.setPadding(0, dp(12), 0, dp(8))
        tv.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        content.addView(tv)
    }

    private fun addInfo(text: String) {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 18f
        tv.setTextColor(Color.rgb(210, 220, 230))
        tv.setPadding(0, dp(6), 0, dp(8))
        content.addView(tv)
    }

    private fun addRowText(text: String) {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 17f
        tv.setTextColor(Color.WHITE)
        tv.setPadding(dp(4), dp(10), dp(4), dp(10))
        tv.isFocusable = true
        content.addView(tv)
    }

    private fun addButton(label: String, description: String? = null, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = label
        b.textSize = 19f
        b.isAllCaps = false
        b.minHeight = dp(62)
        b.minimumHeight = dp(62)
        b.setTextColor(Color.WHITE)
        b.backgroundTintList = ColorStateList.valueOf(accent)
        b.contentDescription = if (description.isNullOrBlank()) label else description
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(8)
        b.layoutParams = lp
        b.setOnClickListener { onClick() }
        content.addView(b)
        return b
    }

    private fun setScreen(build: () -> Unit) {
        stopSpeech()
        content.removeAllViews()
        build()
        scroll.scrollTo(0, 0)
    }

    private fun stopSpeech() {
        handler.removeCallbacksAndMessages(null)
        speechQueue.clear()
        speechRunning = false
        awaitingTts = false
        onSpeechIdle = null
        speaker.stop()
        sound.setDucked(false)
    }

    private fun enqueueSpeech(text: String, cue: SoundCue = SoundCue.NONE) {
        if (text.isBlank()) return
        speechQueue.addLast(SpeechItem(text, cue))
        if (!speechRunning) {
            speechRunning = true
            sound.setDucked(true)
            runNextSpeech()
        }
    }

    private fun estimateSpeechMs(item: SpeechItem): Long {
        var delay = 600L + item.text.length * 65L
        if (item.cue == SoundCue.ROAR) delay += 500L
        return delay.coerceIn(700L, 30000L)
    }

    private fun runNextSpeech() {
        val item = speechQueue.removeFirstOrNull()
        if (item == null) {
            speechRunning = false
            awaitingTts = false
            sound.setDucked(false)
            val cb = onSpeechIdle
            onSpeechIdle = null
            cb?.invoke()
            return
        }
        sound.playCue(item.cue)
        lastSpeechCue = item.cue
        if (item.cue == SoundCue.ROAR) pitchView?.startReplay(PitchView.REPLAY_GOAL)
        else if (item.cue == SoundCue.OOH) pitchView?.startReplay(PitchView.REPLAY_CHANCE)
        val est = estimateSpeechMs(item)
        val started = speaker.say(item.text)
        if (started) {
            // wait for the engine to finish the line; the timeout is only a safety net
            awaitingTts = true
            handler.removeCallbacks(ttsTimeoutRunnable)
            handler.postDelayed(ttsTimeoutRunnable, est * 2 + 4000L)
        } else {
            awaitingTts = false
            handler.postDelayed({ runNextSpeech() }, est)
        }
    }

    private fun onSpeechUtteranceDone() {
        if (!awaitingTts) return
        awaitingTts = false
        handler.removeCallbacks(ttsTimeoutRunnable)
        val extra = if (lastSpeechCue == SoundCue.ROAR) 1400L else 0L
        handler.postDelayed({ runNextSpeech() }, 120L + extra)
    }

    private fun enqueueEvents(events: List<MatchEvent>) {
        for (e in events) {
            if (e.text.isNotBlank()) enqueueSpeech(e.text, e.cue)
        }
    }

    private fun sayNow(text: String) {
        speaker.say(text, flush = true)
    }

    private fun voiceStatusText(): String {
        if (!voiceEnabled || !speaker.ttsEnabled) {
            return "التعليق الصوتي متوقف. اضغط زر التعليق الصوتي لتشغيله."
        }
        if (!speaker.initDone) return "جاري تجهيز صوت التعليق..."
        val head = if (commentaryLang == "ar") {
            if (speaker.arabicAvailable) "صوت التعليق العربي جاهز." else "صوت التعليق العربي غير متوفر على هذا الجهاز."
        } else {
            if (speaker.otherAvailable) "صوت التعليق بلغة ${langLabel()} جاهز." else "صوت التعليق بلغة ${langLabel()} غير متوفر على هذا الجهاز."
        }
        val diag = "التشخيص: المحرك ${speaker.diagEngine}، التهيئة ${speaker.diagInitStatus}، العربية ${speaker.arabicAvailable}، نتيجة اللغة ${speaker.diagLanguageResult}، نتيجة الصوت ${speaker.diagVoiceResult}، اسم الصوت ${speaker.diagVoiceName.ifEmpty { "غير محدد" }}، النطق ${speaker.diagSpeakResult}، مفعل ${voiceEnabled}، الصوت مفعل ${speaker.ttsEnabled}، الخطأ ${speaker.diagError.ifEmpty { "لا يوجد" }}"
        return "$head $diag"
    }

    private fun voiceProblemMessage(): String? {
        if (!voiceEnabled) return null
        if (!speaker.initDone) return null
        if (commentaryLang == "ar" && !speaker.arabicAvailable) {
            return "تنبيه: صوت التعليق العربي غير مثبت على الجهاز. افتح إعدادات الهاتف، ثم اللغة والإدخال، ثم تحويل النص إلى كلام، ثم تثبيت بيانات الصوت، واختر العربية، ثم اضغط إعادة تشغيل محرك الصوت في الإعدادات."
        }
        return null
    }

    private fun testVoice() {
        if (!voiceEnabled) {
            Toast.makeText(this, "التعليق الصوتي متوقف من الإعدادات", Toast.LENGTH_SHORT).show()
            sayNow("التعليق الصوتي متوقف. اضغط زر التعليق الصوتي لتشغيله")
            return
        }
        val ok = speaker.say("تجربة صوت التعليق. هذا هو صوت المعلق في المباراة", true)
        if (ok) {
            val msg = "تم إرسال صوت الاختبار إلى محرك الصوت: ${speaker.diagEngine}"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            handler.postDelayed({
                if (!speaker.arabicAvailable) {
                    val problem = voiceStatusText()
                    Toast.makeText(this, problem, Toast.LENGTH_LONG).show()
                    content.announceForAccessibility(problem)
                }
            }, 3000L)
        } else {
            val msg = "تعذر تشغيل صوت التعليق. ${voiceStatusText()}"
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            content.announceForAccessibility(msg)
        }
    }

    private fun langLabel(): String = when (commentaryLang) {
        "en" -> "English"
        "fr" -> "Français"
        "es" -> "Español"
        else -> "العربية"
    }

    // ---------------- Home & settings ----------------

    private fun showHome(speak: Boolean = true) {
        onlinePhase = "none"
        setScreen {
            addHeader("Play Football 2026", 28f)
            addInfo("لعبة كرة قدم صوتية كاملة. كل شيء يُقرأ عليك، واللعب الفردي يعمل بدون إنترنت.")
            addButton("مباراة سريعة", "مباراة سريعة ضد الحاسوب") { startQuick() }
            addButton("وضع الدوري", "وضع الدوري: موسم كامل مع جدول ترتيب") { startLeague() }
            addButton("وضع الكأس", "وضع الكأس: دوري أبطال أوروبا والدوري الأوروبي ودوري المؤتمر") { startCup() }
            addButton("كأس العالم 2026", "كأس العالم 2026: 48 منتخباً، مجموعات من 4 ثم دور الـ 32") { startWorldCup() }
            addButton("مباراة ودية", "مباراة ودية بين أي فريقين") { startFriendly() }
            addButton("تحدي ركلات الجزاء", "تحدي ركلات الترجيح ضد الحاسوب: 5 ركلات ثم الموت المفاجئ") { startShootout() }
            addButton("سوق الانتقالات", "بيع وشراء اللاعبين بين الأندية") { showTransfersStart() }
            addButton("دوري الأساطير", "دوري الأساطير: نفس الدوريات لكن بتشكيلات من أساطير كل نادٍ فقط") { startLegends() }
            addButton("الإنجازات والألقاب", "الإنجازات: الكؤوس، أطول سلسلة انتصارات، الشباك النظيفة، الهداف وأفضل لاعب") { showAchievements() }
            addButton("اللعب أونلاين", "اللعب أونلاين: بحث سريع، غرف برمز، أصدقاء ودردشة") { showOnlineMenu() }
            addButton("تشكيلة الفرق", "الاستماع إلى تشكيلة أي فريق") { showSquadBrowser() }
            val s = season
            if (s != null && !s.isFinished()) addButton("متابعة الموسم: ${s.competition.name}", "متابعة الموسم الحالي") { showSeasonScreen() }
            val c = cup
            if (c != null) addButton("متابعة الكأس: ${c.competition.name}", "متابعة بطولة الكأس") { showCupScreen() }
            val lc = leagueCup
            if (lc != null && lc.stage != "DONE") addButton("متابعة ${lc.competition.name}", "متابعة بطولة الأندية الأوروبية") { showLeagueCupScreen() }
            val w = wc
            if (w != null && w.stage != "DONE") addButton("متابعة كأس العالم 2026", "متابعة كأس العالم الحالية") { showWorldCupScreen() }
            addButton("الإعدادات", "الإعدادات: الصعوبة، لغة المعلق، الأصوات والموسيقى") { showSettings() }
            val g = googleName
            if (g.isEmpty()) addButton("تسجيل الدخول بحساب جوجل", "تسجيل الدخول بجوجل") { tryGoogleSignIn() }
            else addButton("الحساب: $g — تسجيل الخروج", "الحساب الحالي $g. اضغط لتسجيل الخروج") { signOutGoogle() }
            addButton("وضع التدريب", "وضع التدريب: جرّب كل الأزرار والأفعال بحرية بدون وقت ولا نتيجة") { startTraining() }
            addButton("قائمة الهدافين", "قائمة الهدافين: هدافو كل بطولة مع عدد الأهداف") { showTopScorersPicker() }
            addButton("مساعدة", "شرح طريقة اللعب") { showHelp() }
        }
        if (speak) sayNow("الصفحة الرئيسية. اختر من القائمة")
        sound.startMusic()
    }

    private fun showSettings() {
        setScreen {
            addHeader("الإعدادات", 26f)
            val voiceStatus = voiceStatusText()
            addInfo(voiceStatus)
            addButton("مستوى الصعوبة: ${difficulty.label}", "مستوى الصعوبة الحالي ${difficulty.label}. اضغط للتغيير") { cycleDifficulty() }
            addButton("لغة المعلق: ${langLabel()}", "لغة المعلق الحالية ${langLabel()}. اضغط للتغيير") { cycleLanguage() }
            addButton("التعليق الصوتي: ${if (voiceEnabled) "مفعل" else "متوقف"}", "تبديل التعليق الصوتي") {
                voiceEnabled = !voiceEnabled
                speaker.ttsEnabled = voiceEnabled
                prefs.edit().putBoolean("voice", voiceEnabled).apply()
                showSettings()
                sayNow("التعليق الصوتي ${if (voiceEnabled) "مفعل" else "متوقف"}")
            }
            addButton("فحص صوت التعليق", "تجربة صوت المعلق والتأكد من توفر الصوت العربي على الجهاز") { testVoice() }
            if (voiceEnabled && !speaker.arabicAvailable) {
                addButton("إعادة محاولة تشغيل صوت التعليق", "البحث من جديد عن صوت عربي على الجهاز") {
                    speaker.retryInit()
                    sayNow("جاري إعادة المحاولة")
                }
            }
            addButton("المؤثرات الصوتية: ${if (sfxEnabled) "مفعلة" else "مطفأة"}", "تبديل المؤثرات الصوتية") {
                sfxEnabled = !sfxEnabled
                sound.sfxEnabled = sfxEnabled
                prefs.edit().putBoolean("sfx", sfxEnabled).apply()
                showSettings()
                sayNow("المؤثرات الصوتية ${if (sfxEnabled) "مفعلة" else "مطفأة"}")
            }
            addButton("موسيقى التطبيق: ${if (musicEnabled) "مفعلة" else "مطفأة"}", "تشغيل أو إطفاء موسيقى القوائم") {
                musicEnabled = !musicEnabled
                sound.setMusicEnabled(musicEnabled)
                prefs.edit().putBoolean("music", musicEnabled).apply()
                showSettings()
                sayNow("موسيقى التطبيق ${if (musicEnabled) "مفعلة" else "مطفأة"}")
            }
            addButton("عنوان خادم أونلاين: $serverUrl", "تغيير عنوان خادم اللعب أونلاين") { showServerUrlScreen() }
            addButton("رجوع", "العودة للقائمة الرئيسية") { showHome() }
        }
    }

    private fun cycleDifficulty() {
        difficulty = when (difficulty) {
            Difficulty.EASY -> Difficulty.MEDIUM
            Difficulty.MEDIUM -> Difficulty.HARD
            Difficulty.HARD -> Difficulty.EASY
        }
        prefs.edit().putInt("difficulty", difficulty.ordinal).apply()
        showSettings()
        sayNow("مستوى الصعوبة: ${difficulty.label}")
    }

    private fun cycleLanguage() {
        commentaryLang = when (commentaryLang) {
            "ar" -> "en"
            "en" -> "fr"
            "fr" -> "es"
            else -> "ar"
        }
        Commentary.language = commentaryLang
        speaker.setCommentaryLanguage(commentaryLang)
        prefs.edit().putString("lang", commentaryLang).apply()
        showSettings()
        sayNow("لغة المعلق: ${langLabel()}")
    }

    private fun showServerUrlScreen() {
        setScreen {
            addHeader("عنوان خادم أونلاين", 24f)
            addInfo("عنوان الخادم الافتراضي هو خادم اللعبة الرسمي. غيّره فقط إذا طلب ذلك")
            val edit = EditText(this@MainActivity)
            edit.setText(serverUrl)
            edit.hint = DEFAULT_SERVER_URL
            edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            edit.contentDescription = "عنوان خادم أونلاين"
            content.addView(edit)
            addButton("حفظ العنوان", "حفظ عنوان الخادم") {
                val v = edit.text.toString().trim()
                if (v.isNotEmpty()) {
                    serverUrl = v
                    prefs.edit().putString("server_url", v).apply()
                    sayNow("تم حفظ عنوان الخادم")
                }
                showSettings()
            }
            addButton("استعادة العنوان الافتراضي", "استعادة عنوان خادم اللعبة الافتراضي") {
                serverUrl = DEFAULT_SERVER_URL
                prefs.edit().putString("server_url", DEFAULT_SERVER_URL).apply()
                sayNow("تمت استعادة العنوان الافتراضي")
                showSettings()
            }
            addButton("رجوع", "العودة للإعدادات") { showSettings() }
        }
    }

    private fun showHelp() {
        setScreen {
            addHeader("طريقة اللعب", 25f)
            addInfo("اختر البطولة ثم فريقك ثم الخصم. أثناء المباراة تكون الكرة عندك فتسمع الدقيقة والنتيجة والمكان، وعندك أزرار لكل لعبة: تمريرة أرضية، كرة بينية، كرة عرضية، ضربة رأس، صراع هوائي، مراوغة، تسديد، تسديد من بعيد، لوب، ضغط عالي، رمية تماس، تشتيت.")
            addInfo("في الركنيات والضربات الحرة ورميات التماس وركلات الجزاء وضربات المرمى تظهر أزرار خاصة لكل موقف.")
            addInfo("زر تبديل يبدل لاعباً من البدلاء، وطاقم التحكيم يعرض أسماء الحكام، والإحصائيات تعرض الاستحواذ والتسديدات والبطاقات.")
            addInfo("في الإعدادات تغيّر الصعوبة ولغة المعلق (عربي، إنجليزي، فرنسي، إسباني) والصوت والموسيقى.")
            addInfo("أونلاين: بحث سريع عن خصم، أو إنشاء غرفة برمز والانضمام لها، ودردشة نصية وصوتية مع الخصم أثناء المباراة ومع الأصدقاء.")
            addButton("رجوع", "العودة للقائمة الرئيسية") { showHome() }
        }
        sayNow("طريقة اللعب")
    }

    // ---------------- Google Sign-In ----------------

    private fun tryGoogleSignIn() {
        val clientId = getString(R.string.google_web_client_id)
        if (clientId.isBlank() || clientId.startsWith("REPLACE")) {
            sayNow("تسجيل الدخول بجوجل غير مهيأ في هذه النسخة. يمكنك اللعب كضيف بدون إنترنت")
            return
        }
        scope.launch {
            try {
                val cm = CredentialManager.create(this@MainActivity)
                val option = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(option)
                    .build()
                val result = cm.getCredential(this@MainActivity, request)
                val cred = result.credential
                if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data)
                    googleName = token.displayName ?: token.id
                    prefs.edit().putString("google_name", googleName).apply()
                    showHome(speak = false)
                    sayNow("مرحباً $googleName، تم تسجيل الدخول")
                } else {
                    sayNow("تعذر تسجيل الدخول، يمكنك اللعب كضيف")
                }
            } catch (e: Exception) {
                sayNow("تعذر تسجيل الدخول بجوجل، يمكنك اللعب كضيف")
            }
        }
    }

    private fun signOutGoogle() {
        googleName = ""
        prefs.edit().remove("google_name").apply()
        showHome(speak = false)
        sayNow("تم تسجيل الخروج")
    }

    // ---------------- Pickers ----------------

    private fun showPickCompetition(title: String, comps: List<Competition>, onPick: (Competition) -> Unit) {
        setScreen {
            addHeader(title, 23f)
            for (comp in comps) {
                addButton(comp.name, "${comp.name}، ${comp.teams.size} فريق") { onPick(comp) }
            }
            addButton("رجوع للرئيسية", "العودة للقائمة الرئيسية") { showHome() }
        }
        sayNow(title)
    }

    private fun showPickTeam(title: String, teams: List<Team>, onPick: (Team) -> Unit) {
        setScreen {
            addHeader(title, 23f)
            for (team in teams) {
                addButton(team.name, "${team.name}، القوة ${team.strength}") { onPick(team) }
            }
            addButton("رجوع للرئيسية", "العودة للقائمة الرئيسية") { showHome() }
        }
        sayNow(title)
    }

    // ---------------- Offline modes ----------------

    private fun startQuick() {
        legendsMode = false
        showPickCompetition("مباراة سريعة — اختر البطولة", GameData.all) { comp ->
            showPickTeam("اختر فريقك في ${comp.name}", comp.teams) { team ->
                val opps = comp.teams.filter { it.name != team.name }
                showPickTeam("اختر الخصم لـ ${team.name}", opps) { opp ->
                    startMatchScreen(team, opp, true, false, comp.name, comp.crew) { showHome() }
                }
            }
        }
    }

    private fun startFriendly() {
        legendsMode = false
        val teams = GameData.allTeams()
        showPickTeam("مباراة ودية — اختر فريقك", teams) { team ->
            val opps = teams.filter { it.name != team.name }
            showPickTeam("اختر الخصم لـ ${team.name}", opps) { opp ->
                startMatchScreen(team, opp, true, false, "مباراة ودية", RefereeCrew("أنتوني تايلور", "غاري بيسيك", "آدم نان", "مايكل أوليفر")) { showHome() }
            }
        }
    }

    private fun startLeague() {
        legendsMode = false
        val leagues = GameData.all.filter { it.type == CompetitionType.LEAGUE }
        showPickCompetition("وضع الدوري — اختر البطولة", leagues) { comp ->
            showPickTeam("اختر فريقك في ${comp.name}", comp.teams) { team ->
                season = Season(comp, team)
                cup = null
                wc = null
                showSeasonScreen()
            }
        }
    }

    private fun startCup() {
        legendsMode = false
        val cups = GameData.all.filter { it.type == CompetitionType.CUP && it.id != "worldcup" }
        showPickCompetition("وضع الكأس — اختر البطولة", cups) { comp ->
            showPickTeam("اختر فريقك في ${comp.name}", comp.teams) { team ->
                season = null
                wc = null
                if (comp.teams.size >= 30) {
                    cup = null
                    leagueCup = LeaguePhaseCup(comp, team)
                    showLeagueCupScreen()
                } else {
                    leagueCup = null
                    cup = Cup(comp, team)
                    showCupScreen()
                }
            }
        }
    }

    private fun startWorldCup() {
        legendsMode = false
        val comp = GameData.worldCup
        showPickTeam("كأس العالم 2026 — اختر منتخبك", comp.teams) { team ->
            wc = WorldCup(team)
            season = null
            cup = null
            showWorldCupScreen()
        }
    }

    private fun startLegends() {
        legendsMode = true
        val leagues = GameData.all.filter { it.type == CompetitionType.LEAGUE }
        showPickCompetition("دوري الأساطير — اختر الدوري", leagues) { comp ->
            showPickTeam("دوري الأساطير — اختر فريقك في ${comp.name}", comp.teams) { team ->
                season = Season(comp, team)
                cup = null
                wc = null
                leagueCup = null
                showSeasonScreen()
            }
        }
    }

    private fun showAchievements() {
        val lines = Achievements.summary(this)
        setScreen {
            addHeader("الإنجازات والألقاب", 25f)
            for (l in lines) addRowText(l)
            addButton("اقرأ الإنجازات صوتياً", "قراءة قائمة الإنجازات") {
                sayNow("الإنجازات: " + lines.joinToString("، "))
            }
            addButton("رجوع", "العودة للرئيسية") { showHome() }
        }
        sayNow("الإنجازات والألقاب")
    }

    private fun showLeagueCupScreen(announce: String? = null) {
        val lc = leagueCup
        if (lc == null) { showHome(); return }
        if (lc.stage == "DONE") {
            val msg = if (lc.champion) "مبروك! ${lc.userTeam.name} بطل ${lc.competition.name}!" else "خرجت من ${lc.competition.name} مع ${lc.userTeam.name}"
            setScreen {
                addHeader("نهاية ${lc.competition.name}", 23f)
                addInfo(msg)
                addButton("بطولة جديدة", "بدء البطولة من جديد") { leagueCup = LeaguePhaseCup(lc.competition, lc.userTeam); showLeagueCupScreen() }
                addButton("الصفحة الرئيسية", "العودة للرئيسية") { leagueCup = null; showHome() }
            }
            sayNow(msg)
            return
        }
        val opp = lc.currentOpponent()
        val inLeague = lc.stage == "LEAGUE"
        setScreen {
            addHeader(lc.competition.name, 23f)
            addInfo(lc.roundName())
            addInfo("فريقك: ${lc.userTeam.name} — المركز ${lc.userPosition()} في جدول الدور الفردي")
            if (opp != null) addInfo("خصمك: ${opp.name} — القوة ${opp.strength}")
            if (!announce.isNullOrBlank()) addInfo(announce)
            addButton("العب المباراة", "بدء المباراة ضد ${opp?.name ?: "الخصم"}") {
                val o = opp
                if (o != null) {
                    startMatchScreen(lc.userTeam, o, true, !inLeague, lc.competition.name, lc.competition.crew) { eng ->
                        if (inLeague) {
                            lc.applyLeagueResult(eng.userScore, eng.aiScore)
                            if (lc.stage == "DONE") showLeagueCupScreen()
                            else showLeagueCupScreen("نتيجة مباراتك: ${eng.userScore} مقابل ${eng.aiScore} أمام ${o.name}")
                        } else if (lc.stage == "PLAYOFF") {
                            lc.applyPlayoffResult(eng.userWon)
                            if (lc.stage == "DONE") showLeagueCupScreen() else showLeagueCupScreen("تأهلت من الملحق! ضد ${lc.currentOpponent()?.name ?: ""}")
                        } else {
                            lc.applyKnockoutResult(eng.userWon)
                            if (lc.champion) Achievements.addTrophy(this, lc.competition.name)
                            showLeagueCupScreen("النتيجة: ${eng.userScore} مقابل ${eng.aiScore} أمام ${o.name}")
                        }
                    }
                }
            }
            addButton("جدول الترتيب", "عرض جدول ترتيب الدور الفردي") {
                setScreen {
                    addHeader("ترتيب ${lc.competition.name}", 22f)
                    val rows = lc.sortedTable()
                    for (i in rows.indices) {
                        val r = rows[i]
                        addRowText("${i + 1}. ${r.team.name} — ${r.points} نقطة، لعب ${r.played}، الفارق ${r.gd}")
                    }
                    addButton("رجوع", "رجوع") { showLeagueCupScreen() }
                }
                sayNow("ترتيب الدور الفردي")
            }
            addButton("الصفحة الرئيسية", "العودة للرئيسية مع حفظ البطولة") { showHome() }
        }
        sayNow("${lc.competition.name}، ${lc.roundName()}. ${announce ?: ""}")
    }



    // ---------------- Training, player cards, top scorers ----------------

    private fun startTraining() {
        val teams = GameData.allTeams()
        showPickTeam("وضع التدريب — اختر فريقك", teams) { team ->
            val opp = teams.first { it.name != team.name }
            trainingMode = true
            startMatchScreen(team, opp, true, false, "تدريب", RefereeCrew("أنتوني تايلور", "غاري بيسيك", "آدم نان", "مايكل أوليفر")) {
                trainingMode = false
                showHome()
            }
        }
    }

    private fun showPlayerCards() {
        val eng = engine ?: return
        val squad = eng.userSquad
        setScreen {
            addHeader("بطاقات اللاعبين — ${eng.userTeam.name}", 22f)
            addInfo("اختر لاعباً لعرض بطاقته: التقييم، المركز، والأهداف")
            for (p in squad) {
                addButton("${p.name} (${positionArabic(p.position)})", "بطاقة اللاعب ${p.name}") { showPlayerCard(p) }
            }
            addButton("رجوع إلى المباراة", "العودة إلى شاشة المباراة") {
                buildMatchUi()
                setActionButtonsEnabled(!speechRunning)
            }
        }
        sayNow("بطاقات اللاعبين. اختر لاعباً")
    }

    private fun showPlayerCard(p: Player) {
        val eng = engine
        val matchGoals = eng?.userGoalCounts?.get(p.name) ?: 0
        val totalGoals = try { Achievements.goalsBy(this, p.name) } catch (e: Exception) { 0 }
        val rating = playerRating(p)
        setScreen {
            addHeader("بطاقة اللاعب: ${p.name}", 24f)
            addInfo("الاسم: ${p.name}")
            addInfo("المركز: ${positionArabic(p.position)} — الرقم: ${p.number}")
            addInfo("التقييم: $rating من 100")
            addInfo("أهدافه في هذه المباراة: $matchGoals")
            addInfo("أهدافه معك إجمالاً: $totalGoals")
            addButton("اقرأ البطاقة صوتياً", "قراءة بطاقة ${p.name}") {
                sayNow("بطاقة ${p.name}. المركز ${positionArabic(p.position)}. الرقم ${p.number}. التقييم $rating من مائة. أهدافه في هذه المباراة $matchGoals، وأهدافه معك إجمالاً $totalGoals")
            }
            addButton("رجوع", "العودة إلى بطاقات اللاعبين") { showPlayerCards() }
        }
        sayNow("بطاقة ${p.name}")
    }

    private fun showTopScorersPicker() {
        setScreen {
            addHeader("قائمة الهدافين", 24f)
            addInfo("اختر البطولة لعرض هدافيها مع عدد الأهداف")
            for (c in GameData.all) {
                addButton(c.name, "هدافو ${c.name}") { showTopScorers(c.name) }
            }
            addButton("كل المباريات", "هدافو كل المباريات") { showTopScorers(null) }
            addButton("رجوع", "العودة للقائمة الرئيسية") { showHome() }
        }
        sayNow("قائمة الهدافين. اختر البطولة")
    }

    private fun showTopScorers(compName: String?) {
        val list = try { Achievements.scorerList(this, compName) } catch (e: Exception) { emptyList<Pair<String, Int>>() }
        setScreen {
            addHeader("قائمة الهدافين" + if (compName != null) " — $compName" else "", 22f)
            if (list.isEmpty()) {
                addInfo("لا يوجد هدافون مسجلون بعد في هذه البطولة. العب مباريات وسيظهر الهدافون هنا.")
            } else {
                var i = 1
                for ((name, goals) in list) {
                    addButton("$i. $name — $goals هدف", "المركز $i: $name، سجل $goals هدفاً") { sayNow("$name، $goals هدف") }
                    i++
                }
            }
            addButton("رجوع", "العودة لقائمة الهدافين") { showTopScorersPicker() }
        }
        sayNow(if (list.isEmpty()) "لا يوجد هدافون بعد" else "قائمة الهدافين")
    }

    private fun statusText(eng: MatchEngine): String {
        val halfText = when (eng.half) {
            1 -> "الشوط الأول"
            2 -> "الشوط الثاني"
            else -> "وقت إضافي"
        }
        return "الدقيقة ${eng.minute} | ${eng.userTeam.name} ${eng.userScore} - ${eng.aiScore} ${eng.opponentTeam.name} | $halfText"
    }

    private fun updateStatus(eng: MatchEngine) {
        matchStatusView?.text = statusText(eng)
    }

    private fun promptLine(eng: MatchEngine): String {
        val sp = eng.pendingSetPiece
        if (Commentary.language != "ar") {
            return eng.situationText() + ". " + Commentary.whatNext()
        }
        if (sp != null) {
            val tk = chosenTaker ?: eng.selectedTaker
            if (sp != SetPiece.GOAL_KICK && tk == null) {
                return setPiecePromptText(sp) + ". اختر اللاعب المنفذ"
            }
            val takerPart = if (tk != null) " المنفذ: $tk." else ""
            return setPiecePromptText(sp) + "." + takerPart + " اختر: " + setPieceOptions(sp).joinToString(" أو ")
        }
        return eng.situationText() + ". " + Commentary.whatNext()
    }

    private fun buildMatchUi() {
        val eng = engine ?: return
        content.removeAllViews()
        actionButtons.clear()
        scroll.scrollTo(0, 0)

        addHeader("${eng.userTeam.name} ضد ${eng.opponentTeam.name}", 22f)
        val status = TextView(this)
        status.textSize = 19f
        status.setTextColor(Color.WHITE)
        status.setPadding(0, dp(4), 0, dp(8))
        status.text = statusText(eng)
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

        val sp = eng.pendingSetPiece
        if (sp != null && sp != SetPiece.GOAL_KICK && chosenTaker == null) {
            addInfo("${setPiecePromptText(sp)}: اختر اللاعب المنفذ من الأزرار")
            val cands = eng.takerCandidates(sp)
            for (p in cands) {
                val label = "${p.name} (${positionArabic(p.position)})"
                val b = addButton(label, "اختيار ${p.name} لتنفيذ ${setPiecePromptText(sp)}") {
                    chosenTaker = p.name
                    eng.setTaker(p.name)
                    buildMatchUi()
                    sayNow("المنفذ: ${p.name}")
                }
                actionButtons.add(b)
            }
        } else if (sp != null) {
            addInfo("${setPiecePromptText(sp)}: المنفذ ${chosenTaker ?: eng.selectedTaker ?: "غير محدد"}. اختر من الأزرار")
            val opts = setPieceOptions(sp)
            for (i in opts.indices) {
                val b = addButton(opts[i], opts[i]) { onSetPiece(i) }
                actionButtons.add(b)
            }
        } else {
            for (a in Action.values()) {
                val b = addButton(a.label, "${a.label}. ${a.description}") { onAction(a) }
                actionButtons.add(b)
            }
            val sub = addButton("تبديل (متبقي ${eng.userSubsLeft})", "تبديل: إدخال لاعب من البدلاء مكان لاعب أساسي") { onSubstitution() }
            if (eng.userSubsLeft <= 0) sub.isEnabled = false
            actionButtons.add(sub)
        }
        addButton("بطاقات اللاعبين", "بطاقات اللاعبين: التقييم والأهداف لكل لاعب في فريقك") { showPlayerCards() }
        addButton("طاقم التحكيم", "أسماء حكم الساحة والمساعدين والحكم الرابع وحكم الفار ومساعد الفار") { speakReferee() }
        addButton("الوضع الحالي", "إعادة قراءة الدقيقة والنتيجة ومكان الكرة") { readSituation() }
        addButton("الإحصائيات", "عرض إحصائيات المباراة") { showStats(true) }
        addButton("تخطي المقدمة", "تخطي مقدمة المباراة والتشكيلات") { skipIntro() }
        addButton("الخروج من المباراة", "الخروج من المباراة والعودة للقائمة الرئيسية") { leaveMatchToHome() }
    }

    private fun Formation.denfLabel(): String = "$def مدافعين، $mid في الوسط، $att مهاجمين"

    private fun setActionButtonsEnabled(enabled: Boolean) {
        for (b in actionButtons) b.isEnabled = enabled
    }

    private fun startMatchScreen(team: Team, opp: Team, isHome: Boolean, isKnockout: Boolean, compName: String, crew: RefereeCrew, onFinished: (MatchEngine) -> Unit) {
        stopSpeech()
        setScreen {
            addHeader("خطة ${team.name} أمام ${opp.name}", 23f)
            addInfo("اختر خطة اللعب قبل المباراة: التشكيلة الأساسية تتغير حسب الخطة، والخطة تؤثر على توازن الفريق في الملعب")
            for (f in Formations.all) {
                addButton(f.name, "الخطة ${f.name}: ${f.denfLabel()}") {
                    chosenFormation = f
                    prefs.edit().putString("formation", f.name).apply()
                    beginMatchScreen(team, opp, isHome, isKnockout, compName, crew, onFinished)
                }
            }
            addButton("رجوع", "إلغاء والعودة للقائمة الرئيسية") { showHome() }
        }
        sayNow("اختر خطة اللعب: ${Formations.all.joinToString("، ") { it.name }}")
    }

    private fun beginMatchScreen(team: Team, opp: Team, isHome: Boolean, isKnockout: Boolean, compName: String, crew: RefereeCrew, onFinished: (MatchEngine) -> Unit) {
        val eng = MatchEngine(
            userTeam = team,
            opponentTeam = opp,
            userIsHome = isHome,
            difficulty = difficulty,
            knockout = isKnockout,
            competitionName = compName,
            crew = crew,
            userSquadIn = if (legendsMode) Legends.forTeam(team.name) else Squads.forTeam(team.name),
            oppSquadIn = if (legendsMode) Legends.forTeam(opp.name) else Squads.forTeam(opp.name),
            formation = chosenFormation,
            training = trainingMode
        )
        engine = eng
        chosenTaker = null
        matchFinishedHandler = onFinished
        if (!speaker.initDone && !speaker.isInitializing) speaker.init()
        stopSpeech()
        buildMatchUi()
        sound.startMatchAmbience()
        sound.setIntensity(eng.intensity())
        val startEvents = mutableListOf<MatchEvent>()
        eng.startMatch(startEvents)
        preMatchPhase = true
        updateStatus(eng)
        setActionButtonsEnabled(false)
        onSpeechIdle = {
            preMatchPhase = false
            enqueueSpeech(promptLine(eng))
            onSpeechIdle = { setActionButtonsEnabled(true) }
        }
        enqueueEvents(startEvents)
        if (!speechRunning) {
            val cb = onSpeechIdle
            onSpeechIdle = null
            cb?.invoke()
        }
    }

    private fun onAction(action: Action) {
        val eng = engine ?: return
        if (eng.finished || speechRunning) return
        setActionButtonsEnabled(false)
        val events = eng.playTurn(action)
        handleEvents(eng, events)
    }

    private fun onSetPiece(choice: Int) {
        val eng = engine ?: return
        if (eng.finished || speechRunning) return
        setActionButtonsEnabled(false)
        val events = eng.playSetPiece(choice)
        chosenTaker = null
        handleEvents(eng, events)
    }

    private fun handleEvents(eng: MatchEngine, events: List<MatchEvent>) {
        updateStatus(eng)
        sound.setIntensity(eng.intensity())
        if (!eng.finished) {
            onSpeechIdle = {
                buildMatchUi()
                updateStatus(eng)
                setActionButtonsEnabled(true)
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
        if (speechRunning) return
        val ev = eng.doSubstitution()
        if (ev == null) {
            sayNow("لا يوجد المزيد من التبديلات")
            return
        }
        updateStatus(eng)
        buildMatchUi()
        setActionButtonsEnabled(false)
        onSpeechIdle = { setActionButtonsEnabled(true) }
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
        setActionButtonsEnabled(false)
        onSpeechIdle = { setActionButtonsEnabled(true) }
        enqueueSpeech(promptLine(eng))
    }

    private fun readSituation() {
        val eng = engine ?: return
        sayNow(promptLine(eng))
    }

    private fun speakReferee() {
        val eng = engine ?: return
        val c = eng.crew
        sayNow("طاقم التحكيم: حكم الساحة ${c.referee}. مساعد أول ${c.assistant1}. مساعد ثاني ${c.assistant2}. الحكم الرابع ${c.fourth}. حكم الفار ${c.varReferee}. مساعد الفار ${c.avarReferee}")
    }

    private fun statsSummary(eng: MatchEngine): String {
        val s = eng.stats
        val up = s.userPossessionPercent()
        val sb = StringBuilder()
        sb.append("الاستحواذ: $up بالمئة لك، ${100 - up} بالمئة للخصم.")
        sb.append(" التسديدات: ${s.userShots} لك، ${s.aiShots} للخصم.")
        sb.append(" على المرمى: ${s.userOnTarget} لك، ${s.aiOnTarget} للخصم.")
        sb.append(" الركنيات: ${s.userCorners} لك، ${s.aiCorners} للخصم.")
        sb.append(" البطاقات: أصفر لك ${eng.userYellow}، أصفر للخصم ${eng.aiYellow}، أحمر لك ${eng.userRed}، أحمر للخصم ${eng.aiRed}.")
        return sb.toString()
    }

    private fun resultSummary(eng: MatchEngine): String {
        val sb = StringBuilder()
        sb.append("النتيجة النهائية: ${eng.userTeam.name} ${eng.userScore} مقابل ${eng.aiScore} ${eng.opponentTeam.name}.")
        if (eng.decidedOnPenalties) {
            sb.append(" ركلات الترجيح: ${eng.userPenalties} مقابل ${eng.aiPenalties}.")
        }
        val verdict = when {
            eng.decidedOnPenalties -> if (eng.userWon) "مبروك! فزت بركلات الترجيح" else "للأسف خسرت بركلات الترجيح"
            eng.userScore > eng.aiScore -> "مبروك! فزت"
            eng.userScore < eng.aiScore -> "للأسف خسرت"
            else -> "تعادل"
        }
        sb.append(" $verdict.")
        return sb.toString()
    }

    private fun showStats(mid: Boolean) {
        val eng = engine ?: return
        if (eng.finished) {
            showResultScreen(eng)
            return
        }
        if (!mid) return
        setScreen {
            addHeader("إحصائيات المباراة", 24f)
            addInfo("${eng.userTeam.name} ${eng.userScore} - ${eng.aiScore} ${eng.opponentTeam.name} — الدقيقة ${eng.minute}")
            addInfo(statsSummary(eng))
            addButton("رجوع للمباراة", "العودة إلى المباراة") { resumeMatch() }
            addButton("الخروج من المباراة", "الخروج من المباراة") { leaveMatchToHome() }
        }
        sayNow(statsSummary(eng))
    }

    private fun resumeMatch() {
        val eng = engine ?: return
        if (eng.finished) {
            showResultScreen(eng)
            return
        }
        buildMatchUi()
        updateStatus(eng)
        setActionButtonsEnabled(false)
        onSpeechIdle = { setActionButtonsEnabled(true) }
        enqueueSpeech(promptLine(eng))
        sound.startMatchAmbience()
    }

    private fun showResultScreen(eng: MatchEngine) {
        try {
            val gk = startingLineup(eng.userSquad, eng.formation).firstOrNull { it.position == "G" }?.name ?: ""
            Achievements.recordMatch(this, eng.userWon, !eng.userWon && eng.userScore == eng.aiScore, eng.userScore, eng.aiScore, eng.userScorers.toList(), gk, eng.competitionName)
        } catch (e: Exception) {
        }
        setScreen {
            addHeader("نهاية المباراة", 25f)
            addInfo(resultSummary(eng))
            addHeader("إحصائيات المباراة", 21f)
            addInfo(statsSummary(eng))
            addButton("متابعة", "متابعة") {
                val cb = matchFinishedHandler
                matchFinishedHandler = null
                engine = null
                if (cb != null) cb(eng) else showHome()
            }
            addButton("الصفحة الرئيسية", "العودة للقائمة الرئيسية") {
                matchFinishedHandler = null
                engine = null
                showHome()
            }
        }
        sayNow(statsSummary(eng))
    }

    private fun leaveMatchToHome() {
        trainingMode = false
        stopSpeech()
        sound.stopMatchAmbience()
        engine = null
        matchFinishedHandler = null
        showHome()
    }

    // ---------------- Season / Cup ----------------

    private fun showSeasonScreen(announce: String? = null) {
        val s = season
        if (s == null) {
            showHome()
            return
        }
        if (s.isFinished()) {
            showSeasonEnd(s)
            return
        }
        val opp = s.userOpponent()
        val row = s.table[s.userTeam.name]
        val pos = s.userPosition()
        setScreen {
            addHeader(s.competition.name, 24f)
            addInfo("الجولة ${s.currentRound + 1} من ${s.rounds.size}")
            addInfo("فريقك: ${s.userTeam.name} — المركز $pos، ${row?.points ?: 0} نقطة")
            if (opp != null) {
                val venue = if (s.userIsHome()) "على أرضك" else "خارج أرضك"
                addInfo("المباراة القادمة: ضد ${opp.name} $venue — قوة الخصم ${opp.strength}")
            }
            if (announce != null) addInfo(announce)
            addButton("العب المباراة", "بدء المباراة ضد ${opp?.name ?: "الخصم"}") {
                val o = opp
                if (o != null) {
                    startMatchScreen(s.userTeam, o, s.userIsHome(), false, s.competition.name, s.competition.crew) { eng ->
                        s.applyUserResult(eng.userScore, eng.aiScore)
                        showSeasonScreen("نتيجة مباراتك: ${eng.userScore} مقابل ${eng.aiScore} أمام ${o.name}")
                    }
                }
            }
            addButton("جدول الترتيب", "عرض جدول ترتيب الدوري") { showSeasonTable(s) }
            addButton("تشكيلة فريقي", "عرض تشكيلة فريقك") { showSquadScreen(s.userTeam, { showSeasonScreen() }) }
            addButton("الصفحة الرئيسية", "العودة للرئيسية مع حفظ الموسم") { showHome() }
        }
        val sb = StringBuilder()
        sb.append("الجولة ${s.currentRound + 1} من ${s.rounds.size}. ")
        sb.append("فريقك ${s.userTeam.name} بالمركز $pos وفي جعبته ${row?.points ?: 0} نقطة. ")
        if (opp != null) sb.append("المباراة القادمة ضد ${opp.name}. ")
        if (announce != null) sb.append(announce)
        sayNow(sb.toString())
    }

    private fun showSeasonTable(s: Season) {
        setScreen {
            addHeader("جدول ترتيب ${s.competition.name}", 22f)
            val sorted = s.sortedTable()
            for (i in sorted.indices) {
                val r = sorted[i]
                val gd = if (r.gd >= 0) "+${r.gd}" else "${r.gd}"
                addRowText("${i + 1}. ${r.team.name} — ${r.points} نقطة، لعب ${r.played}، فاز ${r.won}، تعادل ${r.drawn}، خسر ${r.lost}، الفارق $gd")
            }
            addButton("رجوع", "رجوع") { showSeasonScreen() }
        }
        sayNow("جدول ترتيب ${s.competition.name}. فريقك ${s.userTeam.name} بالمركز ${s.userPosition()}.")
    }

    private fun showSeasonEnd(s: Season) {
        val pos = s.userPosition()
        val champ = s.isChampion()
        val row = s.table[s.userTeam.name]
        val msg = if (champ) {
            "مبروك! ${s.userTeam.name} بطل ${s.competition.name} برصيد ${row?.points ?: 0} نقطة!"
        } else {
            "انتهى الموسم. ${s.userTeam.name} أنهى ${s.competition.name} بالمركز $pos برصيد ${row?.points ?: 0} نقطة"
        }
        setScreen {
            addHeader("نهاية الموسم", 25f)
            addInfo(msg)
            if (champ) Achievements.addTrophy(this, s.competition.name)
            addButton("جدول الترتيب النهائي", "الترتيب النهائي") { showSeasonTable(s) }
            addButton("بداية موسم جديد", "بدء موسم جديد") { season = null; startLeague() }
            addButton("الصفحة الرئيسية", "العودة للرئيسية") { season = null; showHome() }
        }
        sayNow(msg)
    }

    private fun showCupScreen(announce: String? = null) {
        val c = cup
        if (c == null) {
            showHome()
            return
        }
        val opp = c.userOpponent()
        if (opp == null) {
            cup = null
            showHome()
            return
        }
        setScreen {
            addHeader(c.competition.name, 24f)
            addInfo(c.roundName())
            addInfo("فريقك: ${c.userTeam.name}")
            addInfo("خصمك: ${opp.name} — القوة ${opp.strength}")
            if (!announce.isNullOrBlank()) addInfo(announce)
            addButton("العب المباراة", "بدء المباراة ضد ${opp.name}") {
                startMatchScreen(c.userTeam, opp, true, true, c.competition.name, c.competition.crew) { eng ->
                    finishCupMatch(c, opp, eng)
                }
            }
            addButton("الفرق الباقية", "عرض الفرق الباقية في البطولة") { showCupTeams(c) }
            addButton("الصفحة الرئيسية", "العودة للرئيسية مع حفظ البطولة") { showHome() }
        }
        sayNow("${c.competition.name}، ${c.roundName()}. فريقك ${c.userTeam.name} ضد ${opp.name}. ${announce ?: ""}")
    }

    private fun finishCupMatch(c: Cup, opp: Team, eng: MatchEngine) {
        c.applyUserResult(eng.userWon)
        if (!eng.userWon) {
            cup = null
            val penText = if (eng.decidedOnPenalties) " بركلات الترجيح ${eng.userPenalties} مقابل ${eng.aiPenalties}" else ""
            val msg = "للأسف! خرجت من ${c.competition.name} في ${c.roundName()} بعد الخسارة أمام ${opp.name} ${eng.userScore} مقابل ${eng.aiScore}$penText"
            setScreen {
                addHeader("خروج من البطولة", 25f)
                addInfo(msg)
                addButton("جرب مرة ثانية", "بدء البطولة من جديد") { cup = Cup(c.competition, c.userTeam); showCupScreen() }
                addButton("الصفحة الرئيسية", "العودة للرئيسية") { showHome() }
            }
            sayNow(msg)
        } else if (c.teams.size <= 1) {
            cup = null
            val msg = "مبروك! ${c.userTeam.name} بطل ${c.competition.name}!"
            Achievements.addTrophy(this, c.competition.name)
            setScreen {
                addHeader("بطل البطولة", 25f)
                addInfo(msg)
                addButton("بداية بطولة جديدة", "بطولة جديدة") { cup = Cup(c.competition, c.userTeam); showCupScreen() }
                addButton("الصفحة الرئيسية", "العودة للرئيسية") { showHome() }
            }
            sayNow(msg)
        } else {
            val next = c.userOpponent()
            showCupScreen("تأهلت! النتيجة ${eng.userScore} مقابل ${eng.aiScore} أمام ${opp.name}. الدور القادم: ${c.roundName()} ضد ${next?.name ?: ""}")
        }
    }

    private fun showCupTeams(c: Cup) {
        setScreen {
            addHeader("الفرق الباقية في ${c.competition.name}", 22f)
            addInfo("الدور: ${c.roundName()}")
            for (t in c.teams) addRowText(t.name)
            addButton("رجوع", "رجوع") { showCupScreen() }
        }
    }

    // ---------------- World Cup 2026 ----------------

    private fun showWorldCupScreen(announce: String? = null) {
        val w = wc
        if (w == null) {
            showHome()
            return
        }
        if (w.stage == "DONE") {
            showWorldCupEnd(w)
            return
        }
        if (w.stage == "GROUP") {
            val opp = w.currentGroupOpponent()
            setScreen {
                addHeader("كأس العالم 2026 — دور المجموعات", 22f)
                addInfo("مجموعتك: " + w.groups[w.userGroup].joinToString("، ") { it.name })
                addInfo("الجولة ${w.groupRound + 1} من 3")
                if (opp != null) addInfo("المباراة القادمة ضد ${opp.name} — القوة ${opp.strength}")
                if (!announce.isNullOrBlank()) addInfo(announce)
                addButton("العب المباراة", "بدء المباراة ضد ${opp?.name ?: "الخصم"}") {
                    val o = opp
                    if (o != null) {
                        val comp = GameData.worldCup
                        startMatchScreen(w.userTeam, o, true, false, comp.name, comp.crew) { eng ->
                            w.applyGroupResult(eng.userScore, eng.aiScore)
                            if (w.stage == "DONE" && w.eliminated) {
                                showWorldCupEnd(w)
                            } else {
                                showWorldCupScreen("نتيجة مباراتك: ${eng.userScore} مقابل ${eng.aiScore} أمام ${o.name}")
                            }
                        }
                    }
                }
                addButton("جدول مجموعتك", "عرض ترتيب مجموعتك") { showWorldCupGroup(w) }
                addButton("الصفحة الرئيسية", "العودة للرئيسية") { showHome() }
            }
            sayNow("كأس العالم 2026، دور المجموعات، الجولة ${w.groupRound + 1} من 3. ${announce ?: ""}" + if (opp != null) " المباراة القادمة ضد ${opp.name}" else "")
            return
        }
        val opp = w.knockoutOpponent()
        setScreen {
            addHeader("كأس العالم 2026 — ${w.roundName()}", 22f)
            addInfo("فريقك: ${w.userTeam.name}")
            if (opp != null) addInfo("خصمك: ${opp.name} — القوة ${opp.strength}")
            if (!announce.isNullOrBlank()) addInfo(announce)
            addButton("العب المباراة", "بدء المباراة ضد ${opp?.name ?: "الخصم"}") {
                val o = opp
                if (o != null) {
                    val comp = GameData.worldCup
                    startMatchScreen(w.userTeam, o, true, true, comp.name, comp.crew) { eng ->
                        w.applyKnockoutResult(eng.userWon)
                        if (w.champion) Achievements.addTrophy(this, comp.name)
                        showWorldCupScreen("النتيجة: ${eng.userScore} مقابل ${eng.aiScore} أمام ${o.name}")
                    }
                }
            }
            addButton("الصفحة الرئيسية", "العودة للرئيسية") { showHome() }
        }
        sayNow("كأس العالم 2026، ${w.roundName()}. ${if (opp != null) "خصمك ${opp.name}" else ""} ${announce ?: ""}")
    }

    private fun showWorldCupGroup(w: WorldCup) {
        setScreen {
            addHeader("مجموعة ${w.userTeam.name}", 22f)
            val rows = w.groupTableRows(w.userGroup)
            for (i in rows.indices) {
                val r = rows[i]
                addRowText("${i + 1}. ${r.team.name} — ${r.points} نقطة، لعب ${r.played}، الفارق ${r.gd}")
            }
            addButton("رجوع", "رجوع") { showWorldCupScreen() }
        }
        sayNow("ترتيب مجموعتك")
    }

    private fun showWorldCupEnd(w: WorldCup) {
        val msg = if (w.champion) "مبروك! ${w.userTeam.name} بطل كأس العالم 2026!" else "خرجت من كأس العالم 2026 مع ${w.userTeam.name}"
        setScreen {
            addHeader("نهاية كأس العالم 2026", 24f)
            addInfo(msg)
            addButton("بطولة جديدة", "بدء كأس العالم من جديد") { wc = WorldCup(w.userTeam); showWorldCupScreen() }
            addButton("الصفحة الرئيسية", "العودة للرئيسية") { wc = null; showHome() }
        }
        sayNow(msg)
    }

    // ---------------- Squads browser ----------------

    private fun showSquadBrowser() {
        showPickCompetition("تشكيلة الفرق — اختر البطولة", GameData.all) { comp ->
            showPickTeam("اختر فريقاً في ${comp.name}", comp.teams) { team ->
                showSquadScreen(team, { showSquadBrowser() })
            }
        }
    }

    private fun showSquadScreen(team: Team, back: (() -> Unit)? = null) {
        val players = Squads.forTeam(team.name).sortedBy { it.number }
        setScreen {
            addHeader("تشكيلة ${team.name}", 24f)
            if (players.isEmpty()) {
                addInfo("لا توجد بيانات تشكيلة هذا الفريق حالياً")
            } else {
                addInfo("${players.size} لاعباً")
                for (p in players) {
                    addRowText("${p.name} — الرقم ${p.number} — ${positionArabic(p.position)}")
                }
            }
            addButton("اقرأ التشكيلة صوتياً", "قراءة أسماء اللاعبين وأرقامهم") {
                val sb = StringBuilder("تشكيلة ${team.name}: ")
                for (i in players.indices) {
                    val p = players[i]
                    if (i > 0) sb.append("، ")
                    sb.append("${p.name} رقم ${p.number} ${positionArabic(p.position)}")
                }
                sayNow(sb.toString())
            }
            addButton("رجوع", "العودة") {
                if (back != null) back() else showHome()
            }
        }
        sayNow("تشكيلة ${team.name}. اضغط اقرأ التشكيلة صوتياً لسماع كل اللاعبين")
    }

    // ---------------- Transfer market ----------------

    private fun showTransfersStart() {
        showPickCompetition("سوق الانتقالات — اختر بطولة فريقك", GameData.all) { comp ->
            showPickTeam("سوق الانتقالات — اختر فريقك", comp.teams) { team ->
                showTransferMenu(comp, team)
            }
        }
    }

    private fun showTransferMenu(comp: Competition, team: Team) {
        setScreen {
            addHeader("سوق الانتقالات — ${team.name}", 22f)
            addInfo("ميزانيتك: ${market.budget} مليون")
            addInfo("عدد لاعبي فريقك: ${Squads.forTeam(team.name).size}")
            addButton("شراء لاعب", "شراء لاعب من ناد آخر") { showBuyCompetitionPicker(team) }
            addButton("بيع لاعب من فريقي", "بيع لاعب من تشكيلة فريقك") { showSellList(team) }
            addButton("تشكيلة فريقي", "عرض تشكيلة فريقك الحالية") { showSquadScreen(team, { showTransferMenu(comp, team) }) }
            addButton("الصفحة الرئيسية", "العودة للرئيسية") { showHome() }
        }
        sayNow("سوق الانتقالات لفريق ${team.name}. ميزانيتك ${market.budget} مليون")
    }

    private fun showBuyCompetitionPicker(userTeam: Team) {
        setScreen {
            addHeader("شراء لاعب — اختر بطولة النادي البائع", 22f)
            for (comp in GameData.all) {
                addButton(comp.name, comp.name) { showBuyClubPicker(userTeam, comp) }
            }
            addButton("رجوع", "رجوع") { showTransfersStart() }
        }
    }

    private fun showBuyClubPicker(userTeam: Team, comp: Competition) {
        setScreen {
            addHeader("اختر النادي البائع", 22f)
            for (club in comp.teams) {
                if (club.name == userTeam.name) continue
                addButton(club.name, "${club.name}، القوة ${club.strength}") { showBuyPlayers(userTeam, club) }
            }
            addButton("رجوع", "رجوع") { showBuyCompetitionPicker(userTeam) }
        }
    }

    private fun showBuyPlayers(userTeam: Team, club: Team) {
        val players = Squads.forTeam(club.name)
        setScreen {
            addHeader("لاعبو ${club.name}", 22f)
            addInfo("ميزانيتك: ${market.budget} مليون")
            if (players.isEmpty()) addInfo("لا توجد بيانات")
            for (p in players) {
                val rating = market.playerRating(club.strength, p)
                val price = market.price(rating)
                addButton("${p.name} — ${positionArabic(p.position)} — تقييم $rating — السعر $price مليون", "${p.name}، ${positionArabic(p.position)}، تقييم $rating، السعر $price مليون. اضغط للشراء") {
                    showConfirmBuy(userTeam, club, p, price)
                }
            }
            addButton("رجوع", "رجوع") { showBuyClubPicker(userTeam, competitionForTeam(club)) }
        }
        sayNow("لاعبو ${club.name}. ${players.size} لاعباً")
    }

    private fun showConfirmBuy(userTeam: Team, club: Team, p: Player, price: Int) {
        setScreen {
            addHeader("تأكيد الشراء", 24f)
            addInfo("شراء ${p.name} من ${club.name} بسعر $price مليون؟")
            addInfo("ميزانيتك الحالية: ${market.budget} مليون")
            addButton("تأكيد الشراء", "تأكيد شراء ${p.name}") {
                val ok = market.buy(userTeam.name, club.name, p, price)
                if (ok) {
                    sayNow("تم الشراء! ${p.name} أصبح مع ${userTeam.name}. ميزانيتك ${market.budget} مليون")
                } else {
                    sayNow("تعذرت الصفقة: الميزانية غير كافية أو الفريق البائع لا يملك لاعبين كافيين")
                }
                showTransferMenu(competitionForTeam(userTeam), userTeam)
            }
            addButton("رجوع", "إلغاء") { showBuyPlayers(userTeam, club) }
        }
    }

    private fun competitionForTeam(team: Team): Competition =
        GameData.all.firstOrNull { c -> c.teams.any { it.name == team.name } } ?: GameData.all.first()

    private fun showSellList(userTeam: Team) {
        val players = Squads.forTeam(userTeam.name)
        setScreen {
            addHeader("بيع لاعب من ${userTeam.name}", 22f)
            addInfo("ميزانيتك: ${market.budget} مليون")
            val comp = competitionForTeam(userTeam)
            val strength = comp.teams.firstOrNull { it.name == userTeam.name }?.strength ?: 75
            for (p in players) {
                val rating = market.playerRating(strength, p)
                val price = market.price(rating)
                addButton("${p.name} — ${positionArabic(p.position)} — تقييم $rating — سعر البيع $price مليون", "${p.name}، ${positionArabic(p.position)}، تقييم $rating، سعر البيع $price مليون. اضغط للبيع") {
                    showConfirmSell(userTeam, p, price, strength)
                }
            }
            addButton("رجوع", "رجوع") { showTransferMenu(comp, userTeam) }
        }
        sayNow("اختر لاعباً لبيعه من ${userTeam.name}")
    }

    private fun showConfirmSell(userTeam: Team, p: Player, price: Int, strength: Int) {
        setScreen {
            addHeader("تأكيد البيع", 24f)
            addInfo("بيع ${p.name} بسعر $price مليون؟")
            addButton("تأكيد البيع", "تأكيد بيع ${p.name}") {
                val gain = market.sell(userTeam.name, strength, p)
                sayNow("تم البيع! حصلت على $gain مليون. ميزانيتك الآن ${market.budget} مليون")
                showTransferMenu(competitionForTeam(userTeam), userTeam)
            }
            addButton("رجوع", "إلغاء") { showSellList(userTeam) }
        }
    }

    // ---------------- Penalty shootout challenge ----------------

    private fun startShootout() {
        legendsMode = false
        showPickCompetition("تحدي ركلات الجزاء — اختر البطولة", GameData.all) { comp ->
            showPickTeam("اختر فريقك في ${comp.name}", comp.teams) { team ->
                val opps = comp.teams.filter { it.name != team.name }
                showPickTeam("اختر فريق الخصم", opps) { opp ->
                    shootout = Shootout(team, opp)
                    sound.startMatchAmbience()
                    showShootoutScreen(null)
                }
            }
        }
    }

    private fun pickScorerName(teamName: String): String? {
        val squad = Squads.forTeam(teamName)
        if (squad.isEmpty()) return null
        val attackers = squad.filter { it.position == "F" }
        val mids = squad.filter { it.position == "M" }
        val pool = if (attackers.isNotEmpty()) attackers else if (mids.isNotEmpty()) mids else squad
        return pool.random().name
    }

    private fun showShootoutScreen(announce: String?) {
        val st = shootout
        if (st == null) {
            showHome()
            return
        }
        if (st.finished) {
            showShootoutEnd(st)
            return
        }
        setScreen {
            addHeader("تحدي ركلات الجزاء", 24f)
            addInfo("${st.userTeam.name} ${st.userGoals} - ${st.aiGoals} ${st.oppTeam.name}")
            addInfo("الجولة ${st.round}" + if (st.sudden) " — الموت المفاجئ" else "")
            if (!announce.isNullOrBlank()) addInfo(announce)
            if (st.userShooting) {
                addInfo("دورك في التسديد: اختر مكان التسديدة")
                addButton("تسديد على اليسار", "تسديد ركلة الجزاء على يسار الحارس") { shootoutShoot(0) }
                addButton("تسديد في الوسط", "تسديد ركلة الجزاء في وسط المرمى") { shootoutShoot(1) }
                addButton("تسديد على اليمين", "تسديد ركلة الجزاء على يمين الحارس") { shootoutShoot(2) }
            } else {
                addInfo("دور الخصم في التسديد: اختر اتجاه ارتماء حارسك")
                addButton("ارتمِ يساراً", "ارتماء الحارس إلى اليسار") { shootoutDive(0) }
                addButton("ارتمِ في الوسط", "ارتماء الحارس في الوسط") { shootoutDive(1) }
                addButton("ارتمِ يميناً", "ارتماء الحارس إلى اليمين") { shootoutDive(2) }
            }
            addButton("الخروج", "العودة للقائمة الرئيسية") { leaveShootout() }
        }
        sayNow(if (st.userShooting) "دورك في التسديد. اختر مكان التسديدة" else "دور الخصم في التسديد. اختر اتجاه ارتماء حارسك")
    }

    private fun shootoutShoot(aim: Int) {
        val st = shootout ?: return
        if (st.finished || !st.userShooting || speechRunning) return
        val rnd = Random(System.currentTimeMillis())
        val keeperGuess = if (rnd.nextFloat() < 0.30f) aim else rnd.nextInt(3)
        val saved = if (keeperGuess == aim) rnd.nextFloat() < 0.62f else rnd.nextFloat() < 0.12f
        val wide = !saved && rnd.nextFloat() < 0.10f
        val scored = !saved && !wide
        val scorer = pickScorerName(st.userTeam.name)
        val text: String
        val cue: SoundCue
        if (scored) {
            st.userGoals++
            text = Commentary.penaltyGoal(st.userTeam.name, scorer, Commentary.scoreLine(st.userTeam.name, st.userGoals, st.oppTeam.name, st.aiGoals))
            cue = SoundCue.ROAR
        } else if (saved) {
            text = Commentary.penaltySaved(st.userTeam.name, scorer)
            cue = SoundCue.OOH
        } else {
            text = Commentary.penaltyWide(st.userTeam.name, scorer)
            cue = SoundCue.OOH
        }
        st.userKicks++
        st.userShooting = false
        checkShootoutDone(st)
        if (!st.finished && st.userKicks == st.aiKicks) st.round++
        shootoutSpeakAndRefresh(st, text, cue)
    }

    private fun shootoutDive(guess: Int) {
        val st = shootout ?: return
        if (st.finished || st.userShooting || speechRunning) return
        val rnd = Random(System.currentTimeMillis())
        val shot = if (rnd.nextFloat() < 0.12f) 1 else rnd.nextInt(3)
        val saved = if (shot == guess) rnd.nextFloat() < 0.62f else rnd.nextFloat() < 0.10f
        val wide = !saved && rnd.nextFloat() < 0.12f
        val scored = !saved && !wide
        val scorer = pickScorerName(st.oppTeam.name)
        val text: String
        val cue: SoundCue
        if (scored) {
            st.aiGoals++
            text = Commentary.penaltyGoal(st.oppTeam.name, scorer, Commentary.scoreLine(st.userTeam.name, st.userGoals, st.oppTeam.name, st.aiGoals))
            cue = SoundCue.ROAR
        } else if (saved) {
            text = Commentary.penaltySavedAgainstOpponent(scorer)
            cue = SoundCue.OOH
        } else {
            text = Commentary.penaltyWideAgainstOpponent(scorer)
            cue = SoundCue.OOH
        }
        st.aiKicks++
        st.userShooting = true
        if (st.aiKicks == st.userKicks) st.round++
        checkShootoutDone(st)
        shootoutSpeakAndRefresh(st, text, cue)
    }

    private fun checkShootoutDone(st: Shootout) {
        if (!st.sudden) {
            val userRemaining = 5 - st.userKicks
            val aiRemaining = 5 - st.aiKicks
            if (st.userGoals > st.aiGoals + aiRemaining) {
                st.finished = true
                st.userWon = true
                return
            }
            if (st.aiGoals > st.userGoals + userRemaining) {
                st.finished = true
                st.userWon = false
                return
            }
            if (st.userKicks >= 5 && st.aiKicks >= 5) {
                if (st.userGoals != st.aiGoals) {
                    st.finished = true
                    st.userWon = st.userGoals > st.aiGoals
                } else {
                    st.sudden = true
                }
            }
        } else {
            if (st.userKicks == st.aiKicks && st.userKicks > 5 && st.userGoals != st.aiGoals) {
                st.finished = true
                st.userWon = st.userGoals > st.aiGoals
            }
        }
    }

    private fun shootoutSpeakAndRefresh(st: Shootout, text: String, cue: SoundCue) {
        onSpeechIdle = {
            if (st.finished) showShootoutEnd(st) else showShootoutScreen(null)
        }
        enqueueSpeech(text, cue)
    }

    private fun showShootoutEnd(st: Shootout) {
        val msg = if (st.userWon) {
            Commentary.penaltyWin(st.userGoals, st.aiGoals) + " ${st.userTeam.name} ${st.userGoals} مقابل ${st.aiGoals} ${st.oppTeam.name}"
        } else {
            Commentary.penaltyLose(st.userGoals, st.aiGoals) + " ${st.userTeam.name} ${st.userGoals} مقابل ${st.aiGoals} ${st.oppTeam.name}"
        }
        setScreen {
            addHeader("نهاية تحدي ركلات الجزاء", 24f)
            addInfo(msg)
            addButton("العب مرة أخرى", "إعادة التحدي بنفس الفريقين") {
                shootout = Shootout(st.userTeam, st.oppTeam)
                showShootoutScreen(null)
            }
            addButton("الصفحة الرئيسية", "العودة للقائمة الرئيسية") { leaveShootout() }
        }
        sayNow(msg)
    }

    private fun leaveShootout() {
        stopSpeech()
        sound.stopMatchAmbience()
        shootout = null
        showHome()
    }

    // ---------------- Online ----------------

    private fun showOnlineMenu() {
        onlinePhase = "none"
        setScreen {
            addHeader("اللعب أونلاين", 25f)
            addInfo("اللعب أونلاين اختياري. اللعب الفردي يعمل بدون إنترنت.")
            addInfo("عنوان الخادم الحالي: ${if (serverUrl.isEmpty()) "غير محدد" else serverUrl}")
            addButton("بحث سريع عن خصم", "البحث عن أي خصم منتظر واللعب فوراً") {
                pendingOnlineAction = "quick"
                joinCode = ""
                connectOnline()
            }
            addButton("إنشاء غرفة", "إنشاء غرفة والحصول على رمز من 6 أحرف") {
                pendingOnlineAction = "create"
                joinCode = ""
                connectOnline()
            }
            addButton("الانضمام لغرفة", "الانضمام إلى غرفة برمز") { showJoinRoomScreen() }
            addButton("الأصدقاء", "قائمة الأصدقاء والدردشة") { openFriends() }
            addButton("تغيير عنوان الخادم", "تعديل عنوان خادم اللعب أونلاين") { showServerUrlScreen() }
            addButton("رجوع", "العودة للقائمة الرئيسية") { showHome() }
        }
        sayNow("اللعب أونلاين. اختر بحث سريع، إنشاء غرفة، الانضمام لغرفة أو الأصدقاء")
    }

    private fun showJoinRoomScreen() {
        setScreen {
            addHeader("الانضمام لغرفة", 24f)
            addInfo("أدخل رمز الغرفة المكون من 6 أحرف")
            val edit = EditText(this@MainActivity)
            edit.hint = "ABCDEF"
            edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            edit.filters = arrayOf(InputFilter.LengthFilter(6))
            edit.contentDescription = "رمز الغرفة"
            content.addView(edit)
            addButton("انضم للغرفة", "الاتصال والانضمام للغرفة") {
                val code = edit.text.toString().trim().uppercase()
                if (code.length < 4) {
                    sayNow("الرمز قصير جداً")
                } else {
                    joinCode = code
                    pendingOnlineAction = "join"
                    connectOnline()
                }
            }
            addButton("رجوع", "العودة") { showOnlineMenu() }
        }
    }

    private fun openFriends() {
        if (serverUrl.isEmpty()) {
            sayNow("حدد عنوان الخادم أولاً")
            return
        }
        val c = onlineClient
        if (c != null && c.isConnected()) {
            val o = JSONObject()
            o.put("type", "get_friends")
            o.put("name", myName())
            c.send(o)
            sayNow("جاري تحميل قائمة الأصدقاء")
        } else {
            pendingOnlineAction = "friends"
            joinCode = ""
            connectOnline()
        }
    }

    private fun connectOnline() {
        if (serverUrl.isEmpty()) {
            sayNow("حدد عنوان الخادم أولاً من تغيير عنوان الخادم")
            return
        }
        if (onlineClient == null) onlineClient = OnlineClient()
        showConnectingScreen()
        startConnectingWatch()
        onlineClient?.connect(serverUrl, "", "", object : OnlineClient.Listener {
            override fun onOpen() {
                handler.removeCallbacks(connectWatchRunnable)
                connectTries = 0
                when (pendingOnlineAction) {
                    "create" -> {
                        val o = JSONObject()
                        o.put("type", "create")
                        o.put("name", myName())
                        onlineClient?.send(o)
                    }
                    "join" -> {
                        val o = JSONObject()
                        o.put("type", "join")
                        o.put("code", joinCode)
                        o.put("name", myName())
                        onlineClient?.send(o)
                    }
                    "quick" -> {
                        val o = JSONObject()
                        o.put("type", "quick")
                        o.put("name", myName())
                        onlineClient?.send(o)
                    }
                    "friends" -> {
                        val o = JSONObject()
                        o.put("type", "get_friends")
                        o.put("name", myName())
                        onlineClient?.send(o)
                    }
                }
            }

            override fun onMessage(msg: JSONObject) {
                handleOnlineMessage(msg)
            }

            override fun onClosed(reason: String) {
                if (onlinePhase == "lobby" || onlinePhase == "match" || onlinePhase == "queue") sayNow("انقطع الاتصال بالخادم، جاري إعادة المحاولة")
            }
        })
        sayNow("جاري الاتصال بالسيرفر")
    }

    private fun showConnectingScreen() {
        onlinePhase = "connecting"
        connectFailed = false
        connectTries = 0
        setScreen {
            addHeader("اللعب أونلاين", 24f)
            val tv = TextView(this)
            tv.textSize = 19f
            tv.setTextColor(Color.WHITE)
            tv.setPadding(0, dp(6), 0, dp(10))
            tv.text = "جاري الاتصال بالسيرفر..."
            content.addView(tv)
            connectStatusView = tv
            addButton("إعادة المحاولة", "إعادة المحاولة في الاتصال بالسيرفر") { restartConnecting() }
            addButton("إلغاء", "إلغاء الاتصال والعودة للقائمة الرئيسية") {
                stopConnectingWatch()
                leaveOnline()
            }
        }
    }

    private fun updateConnectingText() {
        val tv = connectStatusView ?: return
        tv.text = when {
            connectFailed -> "تعذر الاتصال بالسيرفر. تأكد من الإنترنت ثم اضغط إعادة المحاولة"
            connectTries >= 2 -> "السيرفر قيد التشغيل، أول اتصال قد يأخذ حتى دقيقة..."
            else -> "جاري الاتصال بالسيرفر..."
        }
    }

    private fun startConnectingWatch() {
        stopConnectingWatch()
        connectTries = 0
        connectFailed = false
        handler.postDelayed(connectWatchRunnable, 6000L)
    }

    private fun stopConnectingWatch() {
        handler.removeCallbacks(connectWatchRunnable)
    }

    private fun restartConnecting() {
        stopConnectingWatch()
        connectTries = 0
        connectFailed = false
        sayNow("جاري إعادة المحاولة في الاتصال")
        connectOnline()
    }

    private fun handleOnlineMessage(msg: JSONObject) {
        val type = msg.optString("type", "")
        when (type) {
            "room" -> {
                roomCode = msg.optString("code", "")
                role = msg.optString("role", "host")
                onlineClient?.rememberRoom(roomCode, role)
                pendingOnlineAction = ""
                if (onlinePhase == "match") return
                val inviteTo = pendingInviteFriend
                pendingInviteFriend = ""
                if (inviteTo.isNotEmpty()) {
                    val inv = JSONObject()
                    inv.put("type", "invite")
                    inv.put("from", myName())
                    inv.put("to", inviteTo)
                    inv.put("code", roomCode)
                    onlineClient?.send(inv)
                    sayNow("تم إرسال الدعوة إلى $inviteTo")
                }
                onlinePhase = "lobby"
                showOnlineLobby()
                val spelled = roomCode.toCharArray().joinToString(" ")
                sayNow("رمز الغرفة هو $spelled")
            }
            "lobby" -> {
                onlineHostTeam = msg.optString("hostTeam", "")
                onlineGuestTeam = msg.optString("guestTeam", "")
                onlineHostName = msg.optString("hostName", onlineHostName)
                onlineGuestName = msg.optString("guestName", onlineGuestName)
                onlineComp = msg.optString("competition", "")
                onlineDiff = msg.optString("difficulty", "MEDIUM")
                if (onlinePhase == "lobby") showOnlineLobby()
            }
            "queue" -> {
                pendingOnlineAction = ""
                onlinePhase = "queue"
                setScreen {
                    addHeader("البحث عن خصم", 24f)
                    addInfo("جاري البحث عن خصم منتظر... ستبدأ المباراة فور انضمام خصم")
                    addButton("إلغاء البحث", "إلغاء البحث والعودة للقائمة الرئيسية") { leaveOnline() }
                }
                sayNow("جاري البحث عن خصم منتظر")
            }
            "guest_joined" -> sayNow("انضم الخصم إلى الغرفة")
            "start" -> {
                onlineHostTeam = msg.optString("hostTeam", onlineHostTeam)
                onlineGuestTeam = msg.optString("guestTeam", onlineGuestTeam)
                onlineHostName = msg.optString("hostName", onlineHostName)
                onlineGuestName = msg.optString("guestName", onlineGuestName)
                onlineComp = msg.optString("competition", onlineComp)
                onlineDiff = msg.optString("difficulty", onlineDiff)
                startOnlineMatch()
            }
            "state" -> {
                if (role == "guest") guestHandleState(msg)
            }
            "action" -> {
                if (role == "host") hostHandleRemoteAction(msg.optString("action", ""))
            }
            "friends" -> {
                pendingOnlineAction = ""
                friends.clear()
                val arr = msg.optJSONArray("list")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val f = arr.optString(i, "")
                        if (f.isNotEmpty()) friends.add(f)
                    }
                }
                showFriendsScreen()
            }
            "chat_msg" -> {
                val from = msg.optString("from", "")
                val kind = msg.optString("kind", "text")
                val payload = msg.optString("payload", "")
                if (kind == "audio") {
                    chatMessages.add("AUDIO|$from|$payload")
                    sayNow("رسالة صوتية من $from")
                    playAudioBase64(payload)
                } else {
                    chatMessages.add("TEXT|$from|$payload")
                    sayNow("رسالة من $from: $payload")
                }
                if (onlinePhase != "match" && chatWith == from) showChatScreen(from, null)
            }
            "invite" -> {
                val from = msg.optString("from", "")
                val code = msg.optString("code", "")
                if (code.isNotEmpty()) {
                    val spelled = code.toCharArray().joinToString(" ")
                    sayNow("دعوة من $from للعب. رمز الغرفة $spelled. جاري الانضمام")
                    joinCode = code
                    pendingOnlineAction = "join"
                    val o = JSONObject()
                    o.put("type", "join")
                    o.put("code", code)
                    o.put("name", myName())
                    onlineClient?.send(o)
                }
            }
            "error" -> {
                val m = msg.optString("message", "")
                val t = when (m) {
                    "room_not_found" -> "الغرفة غير موجودة، تأكد من الرمز"
                    "room_full" -> "الغرفة ممتلئة"
                    "teams_missing" -> "يجب أن يختار اللاعبان الفريقين أولاً"
                    else -> "حدث خطأ في الاتصال"
                }
                if (onlinePhase == "connecting") showOnlineMenu()
                sayNow(t)
            }
            "opponent_offline" -> sayNow("الخصم غير متصل حالياً، بانتظار عودته")
            "opponent_left" -> sayNow("غادر الخصم الغرفة")
        }
    }

    private fun showFriendsScreen() {
        setScreen {
            addHeader("الأصدقاء", 24f)
            addInfo("حسابك: ${myName()}")
            if (friends.isEmpty()) addInfo("لا يوجد أصدقاء بعد. أضف خصمك بعد مباراة أونلاين")
            for (f in friends) {
                addButton(f, "صديق: $f. اضغط للدردشة") { showChatScreen(f, null) }
            }
            addButton("تحديث القائمة", "تحديث قائمة الأصدقاء") {
                val o = JSONObject()
                o.put("type", "get_friends")
                o.put("name", myName())
                onlineClient?.send(o)
            }
            addButton("رجوع", "رجوع") { showOnlineMenu() }
        }
        sayNow("قائمة الأصدقاء: " + if (friends.isEmpty()) "لا يوجد أصدقاء" else friends.joinToString("، "))
    }

    private fun showChatScreen(friend: String, announce: String?) {
        chatWith = friend
        setScreen {
            addHeader("دردشة مع $friend", 22f)
            if (!announce.isNullOrBlank()) addInfo(announce)
            val recent = chatMessages.takeLast(6)
            for (m in recent) {
                val parts = m.split("|", limit = 3)
                val kind = parts[0]
                val from = if (parts.size > 1) parts[1] else ""
                val body = if (parts.size > 2) parts[2] else ""
                if (kind == "TEXT") {
                    addRowText("$from: $body")
                } else {
                    addButton("رسالة صوتية من $from — اضغط للاستماع", "تشغيل رسالة صوتية من $from") { playAudioBase64(body) }
                }
            }
            val edit = EditText(this@MainActivity)
            edit.hint = "اكتب رسالة"
            edit.contentDescription = "نص الرسالة"
            content.addView(edit)
            addButton("إرسال رسالة", "إرسال الرسالة النصية") {
                val txt = edit.text.toString().trim()
                if (txt.isNotEmpty()) {
                    sendChat(friend, "text", txt)
                    chatMessages.add("TEXT|${myName()}|$txt")
                    showChatScreen(friend, null)
                }
            }
            val recLabel = if (recording) "إيقاف التسجيل وإرسال" else "تسجيل رسالة صوتية"
            addButton(recLabel, "تسجيل رسالة صوتية وإرسالها") {
                if (!recording) startRecording(false) else stopRecordingAndSend(friend, false)
            }
            addButton("دعوة لمباراة", "إنشاء غرفة ودعوة $friend للعب") { inviteFriend(friend) }
            addButton("رجوع", "رجوع") { openFriends() }
        }
    }

    private fun sendChat(to: String, kind: String, payload: String) {
        val o = JSONObject()
        o.put("type", "chat")
        o.put("from", myName())
        o.put("to", to)
        o.put("kind", kind)
        o.put("payload", payload)
        onlineClient?.send(o)
    }

    private fun startRecording(inMatch: Boolean) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 77)
            sayNow("اسمح بالوصول إلى الميكروفون ثم أعد المحاولة")
            return
        }
        try {
            val f = File(cacheDir, "voice_msg.m4a")
            val rec = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setOutputFile(f.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            recFile = f
            recording = true
            sayNow("جاري التسجيل، اضغط مرة أخرى للإيقاف والإرسال")
            if (inMatch) buildOnlineMatchUi() else showChatScreen(chatWith, null)
        } catch (e: Exception) {
            recording = false
            sayNow("تعذر بدء التسجيل")
        }
    }

    private fun stopRecordingAndSend(friend: String, inMatch: Boolean) {
        val rec = recorder
        recording = false
        recorder = null
        try {
            rec?.stop()
            rec?.release()
        } catch (e: Exception) {
        }
        try {
            val f = recFile
            if (f != null && f.exists()) {
                val bytes = f.readBytes()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                sendChat(friend, "audio", b64)
                chatMessages.add("AUDIO|${myName()}|$b64")
                sayNow("تم إرسال الرسالة الصوتية")
                if (inMatch) buildOnlineMatchUi() else showChatScreen(friend, null)
            } else {
                sayNow("لم يتم تسجيل صوت")
            }
        } catch (e: Exception) {
            sayNow("تعذر إرسال الرسالة الصوتية")
        }
    }

    private fun playAudioBase64(b64: String) {
        try {
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            val f = File(cacheDir, "play_msg.m4a")
            FileOutputStream(f).use { it.write(bytes) }
            val mp = MediaPlayer()
            mp.setDataSource(f.absolutePath)
            mp.prepare()
            mp.start()
        } catch (e: Exception) {
            sayNow("تعذر تشغيل الرسالة الصوتية")
        }
    }

    private fun inviteFriend(friend: String) {
        pendingInviteFriend = friend
        val o = JSONObject()
        o.put("type", "create")
        o.put("name", myName())
        val sent = onlineClient?.send(o) ?: false
        if (!sent) {
            pendingOnlineAction = "create"
            connectOnline()
        }
    }

    private fun opponentPlayerName(): String = if (role == "host") onlineGuestName else onlineHostName

    private fun showOnlineLobby() {
        setScreen {
            addHeader("غرفة أونلاين", 24f)
            addInfo("رمز الغرفة: $roomCode")
            addInfo("أنت: ${if (role == "host") "المضيف" else "الضيف"}")
            addInfo("فريق المضيف: ${if (onlineHostTeam.isEmpty()) "لم يُختر بعد" else onlineHostTeam}")
            addInfo("فريق الضيف: ${if (onlineGuestTeam.isEmpty()) "لم يُختر بعد" else onlineGuestTeam}")
            addButton("اختر فريقك", "اختيار فريقك في هذه الغرفة") { chooseOnlineTeam() }
            if (role == "host" && onlineHostTeam.isNotEmpty() && onlineGuestTeam.isNotEmpty()) {
                addButton("ابدأ المباراة", "بدء المباراة أونلاين") {
                    val o = JSONObject()
                    o.put("type", "start")
                    onlineClient?.send(o)
                }
            }
            addButton("مغادرة الغرفة", "مغادرة الغرفة والعودة") { leaveOnline() }
        }
    }

    private fun chooseOnlineTeam() {
        showPickCompetition("اختر البطولة", GameData.all) { comp ->
            showPickTeam("اختر فريقك في ${comp.name}", comp.teams) { team ->
                val o = JSONObject()
                o.put("type", "pick")
                o.put("team", team.name)
                o.put("competition", comp.name)
                o.put("difficulty", difficulty.name)
                onlineClient?.send(o)
                showOnlineLobby()
            }
        }
    }

    private fun leaveOnline() {
        stopSpeech()
        try {
            val o = JSONObject()
            o.put("type", "leave")
            onlineClient?.send(o)
        } catch (e: Exception) {
        }
        onlineClient?.disconnect()
        onlineClient = null
        onlinePhase = "none"
        duel = null
        chatWith = ""
        sound.stopMatchAmbience()
        showHome()
    }

    private fun startOnlineMatch() {
        val hTeam = GameData.findTeam(onlineHostTeam) ?: Team(onlineHostTeam.ifEmpty { "المضيف" }, 80)
        val gTeam = GameData.findTeam(onlineGuestTeam) ?: Team(onlineGuestTeam.ifEmpty { "الضيف" }, 80)
        val comp = GameData.all.firstOrNull { it.name == onlineComp } ?: GameData.championsLeague
        val diff = try {
            Difficulty.valueOf(onlineDiff)
        } catch (e: Exception) {
            difficulty
        }
        onlinePhase = "match"
        onlineSeq = 0
        onlineLastSeq = -1
        oFinished = false
        oMinute = 0
        oHs = 0
        oGs = 0
        oPoss = 0
        oZone = Zone.MIDFIELD
        onlineMyTurn = false
        stopSpeech()
        if (role == "host") {
            duel = DuelEngine(hTeam, gTeam, comp.name, comp.crew, diff, Squads.forTeam(hTeam.name), Squads.forTeam(gTeam.name))
            buildOnlineMatchUi()
            sound.startMatchAmbience()
            val events = duel?.preMatchEvents() ?: emptyList()
            updateOnlineStatus()
            setOnlineButtonsEnabled(false)
            sendOnlineState(events)
            onSpeechIdle = { hostAfterEventsPrompt() }
            enqueueEvents(events)
        } else {
            duel = null
            buildOnlineMatchUi()
            sound.startMatchAmbience()
            updateOnlineStatus()
            setOnlineButtonsEnabled(false)
            sayNow("بدأت المباراة، بانتظار دور الخصم")
        }
    }

    private fun buildOnlineMatchUi() {
        content.removeAllViews()
        onlineButtons.clear()
        scroll.scrollTo(0, 0)
        addHeader("أونلاين: $onlineHostTeam ضد $onlineGuestTeam", 21f)
        val status = TextView(this)
        status.textSize = 19f
        status.setTextColor(Color.WHITE)
        status.setPadding(0, dp(4), 0, dp(8))
        status.text = "الدقيقة $oMinute | $onlineHostTeam $oHs - $oGs $onlineGuestTeam"
        content.addView(status)
        for (a in Action.values()) {
            val b = addButton(a.label, "${a.label}. ${a.description}") { onOnlineAction(a) }
            onlineButtons.add(b)
        }
        addButton("رسالة: حظاً سعيداً", "إرسال رسالة حظاً سعيداً للخصم") { sendMatchQuickText("حظاً سعيداً!") }
        addButton("رسالة: هدف رائع", "إرسال رسالة هدف رائع للخصم") { sendMatchQuickText("هدف رائع!") }
        addButton("رسالة: أحسنت", "إرسال رسالة أحسنت للخصم") { sendMatchQuickText("أحسنت!") }
        val voiceLabel = if (recording) "إيقاف وإرسال الرسالة الصوتية" else "رسالة صوتية سريعة للخصم"
        addButton(voiceLabel, "تسجيل رسالة صوتية قصيرة وإرسالها للخصم") {
            val opp = opponentPlayerName()
            if (!recording) startRecording(true) else stopRecordingAndSend(opp, true)
        }
        addButton("الخروج من المباراة", "مغادرة المباراة أونلاين") { leaveOnline() }
        setOnlineButtonsEnabled(onlineMyTurn)
    }

    private fun sendMatchQuickText(text: String) {
        val opp = opponentPlayerName()
        if (opp.isEmpty()) {
            sayNow("اسم الخصم غير معروف")
            return
        }
        sendChat(opp, "text", text)
        sayNow("تم إرسال الرسالة للخصم")
    }

    private fun setOnlineButtonsEnabled(enabled: Boolean) {
        onlineMyTurn = enabled
        for (b in onlineButtons) b.isEnabled = enabled
    }

    private fun updateOnlineStatus() {
        val eng = duel
        if (role == "host" && eng != null) {
            oMinute = eng.minute
            oHs = eng.hostScore
            oGs = eng.guestScore
            oPoss = eng.possession
            oZone = eng.zone
            oFinished = eng.finished
        }
    }

    private fun sendOnlineState(events: List<MatchEvent>) {
        val eng = duel ?: return
        updateOnlineStatus()
        onlineSeq++
        val o = JSONObject()
        o.put("type", "state")
        o.put("seq", onlineSeq)
        o.put("minute", eng.minute)
        o.put("hs", eng.hostScore)
        o.put("gs", eng.guestScore)
        o.put("poss", eng.possession)
        o.put("zone", eng.zone.name)
        o.put("finished", eng.finished)
        val arr = JSONArray()
        for (e in events) {
            val eo = JSONObject()
            eo.put("t", e.text)
            eo.put("c", e.cue.name)
            arr.put(eo)
        }
        o.put("events", arr)
        onlineClient?.send(o)
    }

    private fun hostAfterEventsPrompt() {
        val eng = duel
        if (eng == null) return
        updateOnlineStatus()
        if (eng.finished) {
            sound.stopMatchAmbience()
            showOnlineResult(eng.hostWon)
            return
        }
        if (eng.possession == 0) {
            onSpeechIdle = { setOnlineButtonsEnabled(true) }
            enqueueSpeech(eng.situationTextFor(0) + ". " + Commentary.whatNext())
        } else {
            setOnlineButtonsEnabled(false)
            sayNow("دور الخصم")
        }
    }

    private fun onOnlineAction(action: Action) {
        if (onlinePhase != "match" || speechRunning) return
        if (role == "host") {
            val eng = duel ?: return
            if (eng.finished || eng.possession != 0) return
            setOnlineButtonsEnabled(false)
            val events = eng.act(0, action)
            sendOnlineState(events)
            onSpeechIdle = { hostAfterEventsPrompt() }
            enqueueEvents(events)
        } else {
            if (oFinished || oPoss != 1) return
            setOnlineButtonsEnabled(false)
            val o = JSONObject()
            o.put("type", "action")
            o.put("action", action.name)
            onlineClient?.send(o)
            sayNow("تم إرسال حركتك، بانتظار الخصم")
        }
    }

    private fun hostHandleRemoteAction(actionName: String) {
        val eng = duel ?: return
        if (eng.finished || eng.possession != 1) return
        val act = Action.values().firstOrNull { it.name == actionName } ?: return
        val events = eng.act(1, act)
        sendOnlineState(events)
        onSpeechIdle = { hostAfterEventsPrompt() }
        enqueueEvents(events)
    }

    private fun guestHandleState(msg: JSONObject) {
        if (onlinePhase != "match") return
        val seq = msg.optInt("seq", 0)
        if (seq <= onlineLastSeq) return
        onlineLastSeq = seq
        oMinute = msg.optInt("minute", 0)
        oHs = msg.optInt("hs", 0)
        oGs = msg.optInt("gs", 0)
        oPoss = msg.optInt("poss", 0)
        val z = msg.optString("zone", "MIDFIELD")
        oZone = try {
            Zone.valueOf(z)
        } catch (e: Exception) {
            Zone.MIDFIELD
        }
        oFinished = msg.optBoolean("finished", false)
        val events = ArrayList<MatchEvent>()
        val arr = msg.optJSONArray("events")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val eo = arr.optJSONObject(i) ?: continue
                val t = eo.optString("t", "")
                val c = try {
                    SoundCue.valueOf(eo.optString("c", "NONE"))
                } catch (e: Exception) {
                    SoundCue.NONE
                }
                events.add(MatchEvent(t, c))
            }
        }
        setOnlineButtonsEnabled(false)
        if (oFinished) {
            onSpeechIdle = {
                sound.stopMatchAmbience()
                showOnlineResult(oHs > oGs)
            }
            enqueueEvents(events)
            if (events.isEmpty()) {
                sound.stopMatchAmbience()
                showOnlineResult(oHs > oGs)
            }
            return
        }
        if (oPoss == 1) {
            onSpeechIdle = {
                setOnlineButtonsEnabled(true)
            }
            enqueueEvents(events)
            enqueueSpeech(Commentary.situation(oMinute, onlineGuestTeam, oGs, onlineHostTeam, oHs, oZone) + ". " + Commentary.whatNext())
        } else {
            onSpeechIdle = { sayNow("دور الخصم") }
            enqueueEvents(events)
            if (events.isEmpty()) sayNow("دور الخصم")
        }
    }

    private fun showOnlineResult(hostWon: Boolean) {
        val youAreHost = role == "host"
        val youWon = if (youAreHost) hostWon else !hostWon
        val msg = if (youWon) "مبروك! فزت في المباراة أونلاين" else "للأسف خسرت في المباراة أونلاين"
        val oppPlayer = if (youAreHost) onlineGuestName else onlineHostName
        setScreen {
            addHeader("نهاية المباراة أونلاين", 24f)
            addInfo("$onlineHostTeam $oHs - $oGs $onlineGuestTeam")
            addInfo(msg)
            if (oppPlayer.isNotEmpty()) {
                addButton("إضافة $oppPlayer كصديق", "إضافة الخصم $oppPlayer إلى قائمة الأصدقاء") {
                    val o = JSONObject()
                    o.put("type", "add_friend")
                    o.put("name", myName())
                    o.put("friend", oppPlayer)
                    onlineClient?.send(o)
                    sayNow("تمت إضافة $oppPlayer إلى الأصدقاء")
                }
            }
            addButton("الأصدقاء", "قائمة الأصدقاء والدردشة") { openFriends() }
            addButton("الصفحة الرئيسية", "العودة للقائمة الرئيسية") { leaveOnline() }
        }
        sayNow(msg)
    }
}
