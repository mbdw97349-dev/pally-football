package com.pally.playfootball

import kotlin.math.exp
import kotlin.random.Random

data class Team(val name: String, val strength: Int)

enum class CompetitionType { LEAGUE, CUP }

data class RefereeCrew(
    val referee: String,
    val assistant1: String,
    val assistant2: String,
    val fourth: String
)

data class Competition(
    val id: String,
    val name: String,
    val teams: List<Team>,
    val type: CompetitionType,
    val crew: RefereeCrew
)

object GameData {
    private fun t(name: String, strength: Int) = Team(name, strength)

    val premierLeague = Competition(
        "epl", "الدوري الإنجليزي الممتاز",
        listOf(
            t("مانشستر سيتي", 90), t("أرسنال", 87), t("ليفربول", 87), t("مانشستر يونايتد", 82),
            t("تشيلسي", 82), t("توتنهام", 80), t("نيوكاسل", 79), t("أستون فيلا", 78),
            t("برايتون", 75), t("وست هام", 74)
        ),
        CompetitionType.LEAGUE,
        RefereeCrew("أنتوني تايلور", "غاري بيسيك", "آدم نان", "مايكل أوليفر")
    )

    val laLiga = Competition(
        "laliga", "الدوري الإسباني",
        listOf(
            t("ريال مدريد", 91), t("برشلونة", 87), t("أتلتيكو مدريد", 84), t("إشبيلية", 78),
            t("ريال سوسيداد", 78), t("فياريال", 78), t("ريال بيتيس", 76), t("أتلتيك بلباو", 76),
            t("فالنسيا", 74), t("جيرونا", 75)
        ),
        CompetitionType.LEAGUE,
        RefereeCrew("خيسوس خيل مانزانو", "أنخل نيفادو رودريغيز", "خافيير مارتينيز نيكولاس", "خوسيه ماريا سانشيز مارتينيز")
    )

    val serieA = Competition(
        "seriea", "الدوري الإيطالي",
        listOf(
            t("إنتر ميلان", 86), t("ميلان", 82), t("يوفنتوس", 82), t("نابولي", 81),
            t("روما", 80), t("لاتسيو", 79), t("أتالانتا", 80), t("فيورنتينا", 77),
            t("بولونيا", 76), t("تورينو", 73)
        ),
        CompetitionType.LEAGUE,
        RefereeCrew("ماوريتسيو مارياني", "أليساندرو جياللاتيني", "فيليبو ميلي", "دانييلي دوفيري")
    )

    val bundesliga = Competition(
        "bundesliga", "الدوري الألماني",
        listOf(
            t("بايرن ميونخ", 89), t("بوروسيا دورتموند", 84), t("باير ليفركوزن", 85),
            t("لايبزيغ", 81), t("آينتراخت فرانكفورت", 78), t("شتوتغارت", 78),
            t("فولفسبورغ", 75), t("فرايبورغ", 75), t("هوفنهايم", 72), t("فيردر بريمن", 72)
        ),
        CompetitionType.LEAGUE,
        RefereeCrew("فيليكس تسفاير", "شتيفان لوب", "كريستيان جيتلمان", "دانييل زيبرت")
    )

    val ligue1 = Competition(
        "ligue1", "الدوري الفرنسي",
        listOf(
            t("باريس سان جيرمان", 89), t("مارسيليا", 80), t("موناكو", 79), t("ليون", 78),
            t("ليل", 78), t("نيس", 76), t("رين", 74), t("لانس", 74), t("تولوز", 72), t("نانت", 70)
        ),
        CompetitionType.LEAGUE,
        RefereeCrew("كليمان توربان", "سيريل غرينغور", "مهدي راهموني", "بينوا باستيان")
    )

    val tunisia = Competition(
        "tnl1", "الدوري التونسي",
        listOf(
            t("الترجي التونسي", 84), t("النجم الساحلي", 80), t("النادي الإفريقي", 78),
            t("الصفاقسي", 77), t("الاتحاد المنستيري", 74), t("الملعب التونسي", 72),
            t("النادي البنزرتي", 71), t("اتحاد بن قردان", 70), t("شبيبة القيروان", 69),
            t("المستقبل القابسي", 68)
        ),
        CompetitionType.LEAGUE,
        RefereeCrew("الصادق السالمي", "أيمن إسماعيل", "مروان الزغلامي", "هيثم القصعي")
    )

    val egypt = Competition(
        "egypt", "الدوري المصري",
        listOf(
            t("الأهلي", 85), t("الزمالك", 82), t("بيراميدز", 80), t("المصري البورسعيدي", 75),
            t("الإسماعيلي", 73), t("الاتحاد السكندري", 72), t("سموحة", 72), t("إنبي", 70),
            t("سيراميكا كليوباترا", 71), t("البنك الأهلي", 69)
        ),
        CompetitionType.LEAGUE,
        RefereeCrew("محمود البنا", "هاني العراقي", "شريف عبد الله", "محمد عادل")
    )

    val syria = Competition(
        "syria", "الدوري السوري",
        listOf(
            t("الفتوة", 74), t("الجيش", 73), t("الكرامة", 72), t("تشرين", 71),
            t("الوحدة", 70), t("الاتحاد بحلب", 70), t("حطين", 68), t("الطليعة", 67),
            t("الشرطة", 67), t("جبلة", 66)
        ),
        CompetitionType.LEAGUE,
        RefereeCrew("مصطفى غربال", "عبد الحق بلعز", "أحمد بن براهيم", "رضوان جيد")
    )

    val iraq = Competition(
        "iraq", "الدوري العراقي",
        listOf(
            t("الزوراء", 78), t("القوة الجوية", 78), t("الشرطة العراقي", 77), t("الطلبة", 72),
            t("أربيل", 71), t("دهوك", 70), t("نفط الوسط", 71), t("كربلاء", 69),
            t("النجف", 70), t("الميناء", 69)
        ),
        CompetitionType.LEAGUE,
        RefereeCrew("مهند قاسم", "رافد شاكر", "أحمد صباح", "علي صباح")
    )

    val championsLeague = Competition(
        "ucl", "دوري أبطال أوروبا",
        listOf(
            t("ريال مدريد", 91), t("مانشستر سيتي", 90), t("بايرن ميونخ", 88), t("باريس سان جيرمان", 88),
            t("ليفربول", 87), t("إنتر ميلان", 86), t("برشلونة", 86), t("أرسنال", 86),
            t("أتلتيكو مدريد", 84), t("بوروسيا دورتموند", 83), t("ميلان", 82), t("يوفنتوس", 82),
            t("نابولي", 81), t("بورتو", 80), t("بنفيكا", 80), t("لايبزيغ", 80)
        ),
        CompetitionType.CUP,
        RefereeCrew("شيمون مارتشينياك", "بافل سوكولنيتسكي", "توماش ليستكيفيتش", "دانييلي دوفيري")
    )

    val europaLeague = Competition(
        "uel", "الدوري الأوروبي",
        listOf(
            t("مانشستر يونايتد", 82), t("روما", 80), t("لاتسيو", 79), t("إشبيلية", 79),
            t("فياريال", 78), t("أياكس", 79), t("ليون", 77), t("آينتراخت فرانكفورت", 77)
        ),
        CompetitionType.CUP,
        RefereeCrew("محمد عبد الله حسن", "محمد أحمد يوسف", "حسن المهري", "رضوان جيد")
    )

    val conferenceLeague = Competition(
        "uecl", "دوري المؤتمر الأوروبي",
        listOf(
            t("فيورنتينا", 78), t("أستون فيلا", 78), t("ليل", 77), t("بشكتاش", 76),
            t("نيس", 76), t("سلافيا براغ", 74), t("ألكمار", 74), t("بازل", 72)
        ),
        CompetitionType.CUP,
        RefereeCrew("رضوان جيد", "مصطفى أكركاض", "لحسن أزغاو", "مصطفى غربال")
    )

    val worldCup = Competition(
        "worldcup", "كأس العالم 2026",
        listOf(
            t("الولايات المتحدة", 80), t("كندا", 78), t("المكسيك", 80),
            t("إنجلترا", 88), t("فرنسا", 90), t("إسبانيا", 88), t("البرتغال", 87),
            t("ألمانيا", 86), t("إيطاليا", 85), t("هولندا", 85), t("بلجيكا", 83),
            t("كرواتيا", 82), t("سويسرا", 80), t("النمسا", 80), t("النرويج", 81),
            t("الدنمارك", 80), t("إسكتلندا", 77), t("بولندا", 78), t("تركيا", 79),
            t("الأرجنتين", 92), t("البرازيل", 90), t("أوروغواي", 84), t("كولومبيا", 83),
            t("الإكوادور", 80), t("باراغواي", 77),
            t("اليابان", 82), t("كوريا الجنوبية", 80), t("إيران", 80), t("أستراليا", 78),
            t("السعودية", 75), t("قطر", 75), t("أوزبكستان", 75), t("العراق", 76),
            t("المغرب", 84), t("السنغال", 82), t("مصر", 78), t("الجزائر", 80),
            t("تونس", 76), t("نيجيريا", 80), t("غانا", 78), t("ساحل العاج", 79), t("الكاميرون", 78),
            t("بنما", 74), t("كوستاريكا", 74), t("جامايكا", 73),
            t("نيوزيلندا", 72), t("الكونغو الديمقراطية", 76), t("الإمارات", 73)
        ),
        CompetitionType.CUP,
        RefereeCrew("مصطفى غربال", "مصطفى أكركاض", "لحسن أزغاو", "محمد عبد الله حسن")
    )

    val all: List<Competition> = listOf(
        premierLeague, laLiga, serieA, bundesliga, ligue1,
        tunisia, egypt, syria, iraq,
        championsLeague, europaLeague, conferenceLeague, worldCup
    )

    fun allTeams(): List<Team> = all.flatMap { it.teams }.distinctBy { it.name }

    fun findTeam(name: String): Team? = allTeams().firstOrNull { it.name == name }
}

data class TableRow(val team: Team) {
    var played = 0
    var won = 0
    var drawn = 0
    var lost = 0
    var gf = 0
    var ga = 0
    val points: Int get() = won * 3 + drawn
    val gd: Int get() = gf - ga
}

fun generateRoundRobin(teams: List<Team>): List<List<Pair<Team, Team>>> {
    val n = teams.size
    if (n < 2 || n % 2 != 0) {
        return listOf(teams.chunked(2).filter { it.size == 2 }.map { Pair(it[0], it[1]) })
    }
    val list = teams.toMutableList()
    val rounds = mutableListOf<List<Pair<Team, Team>>>()
    for (round in 0 until n - 1) {
        val pairs = mutableListOf<Pair<Team, Team>>()
        for (i in 0 until n / 2) {
            val a = list[i]
            val b = list[n - 1 - i]
            if (round % 2 == 0) pairs.add(Pair(a, b)) else pairs.add(Pair(b, a))
        }
        rounds.add(pairs)
        val fixed = list[0]
        val rest = list.subList(1, n).toMutableList()
        val last = rest.removeAt(rest.size - 1)
        rest.add(0, last)
        list.clear()
        list.add(fixed)
        list.addAll(rest)
    }
    return rounds
}

fun poissonSample(lambda: Double, rnd: Random): Int {
    val l = exp(-lambda)
    var k = 0
    var p = 1.0
    do {
        k++
        p *= rnd.nextDouble()
    } while (p > l)
    return k - 1
}
