package com.pally.playfootball

private val AR_TO_LAT: Map<Char, String> = mapOf(
    'ا' to "a", 'أ' to "a", 'إ' to "i", 'آ' to "a", 'ب' to "b", 'ت' to "t", 'ث' to "th",
    'ج' to "j", 'ح' to "h", 'خ' to "kh", 'د' to "d", 'ذ' to "dh", 'ر' to "r", 'ز' to "z",
    'س' to "s", 'ش' to "sh", 'ص' to "s", 'ض' to "d", 'ط' to "t", 'ظ' to "z", 'ع' to "a",
    'غ' to "gh", 'ف' to "f", 'ق' to "k", 'ك' to "k", 'ل' to "l", 'م' to "m", 'ن' to "n",
    'ه' to "h", 'و' to "ou", 'ي' to "i", 'ى' to "a", 'ة' to "a", 'ء' to "", 'ؤ' to "ou", 'ئ' to "i",
    'ـ' to "", 'ً' to "an", 'ٌ' to "oun", 'ٍ' to "in", 'َ' to "a", 'ُ' to "ou", 'ِ' to "i", 'ّ' to "", 'ْ' to ""
)

fun transliterate(name: String): String {
    val sb = StringBuilder()
    for (ch in name) {
        val m = AR_TO_LAT[ch]
        if (m != null) {
            sb.append(m)
        } else if (ch == ' ') {
            sb.append(' ')
        } else if (ch.isLetterOrDigit()) {
            sb.append(ch)
        }
    }
    val s = sb.toString().trim()
    if (s.isEmpty()) return name
    return s.replaceFirstChar { it.uppercase() }
}

val LATIN_TEAMS: Map<String, String> = mapOf(
    "مانشستر سيتي" to "Manchester City",
    "أرسنال" to "Arsenal",
    "ليفربول" to "Liverpool",
    "مانشستر يونايتد" to "Manchester United",
    "تشيلسي" to "Chelsea",
    "توتنهام" to "Tottenham",
    "نيوكاسل" to "Newcastle",
    "أستون فيلا" to "Aston Villa",
    "برايتون" to "Brighton",
    "وست هام" to "West Ham",
    "ريال مدريد" to "Real Madrid",
    "برشلونة" to "Barcelona",
    "أتلتيكو مدريد" to "Atletico Madrid",
    "إشبيلية" to "Sevilla",
    "ريال سوسيداد" to "Real Sociedad",
    "فياريال" to "Villarreal",
    "ريال بيتيس" to "Real Betis",
    "أتلتيك بلباو" to "Athletic Bilbao",
    "فالنسيا" to "Valencia",
    "جيرونا" to "Girona",
    "إنتر ميلان" to "Inter Milan",
    "ميلان" to "AC Milan",
    "يوفنتوس" to "Juventus",
    "نابولي" to "Napoli",
    "روما" to "Roma",
    "لاتسيو" to "Lazio",
    "أتالانتا" to "Atalanta",
    "فيورنتينا" to "Fiorentina",
    "بولونيا" to "Bologna",
    "تورينو" to "Torino",
    "بايرن ميونخ" to "Bayern Munich",
    "بوروسيا دورتموند" to "Borussia Dortmund",
    "باير ليفركوزن" to "Bayer Leverkusen",
    "لايبزيغ" to "RB Leipzig",
    "آينتراخت فرانكفورت" to "Eintracht Frankfurt",
    "شتوتغارت" to "Stuttgart",
    "فولفسبورغ" to "Wolfsburg",
    "فرايبورغ" to "Freiburg",
    "هوفنهايم" to "Hoffenheim",
    "فيردر بريمن" to "Werder Bremen",
    "باريس سان جيرمان" to "Paris Saint-Germain",
    "مارسيليا" to "Marseille",
    "موناكو" to "Monaco",
    "ليون" to "Lyon",
    "ليل" to "Lille",
    "نيس" to "Nice",
    "رين" to "Rennes",
    "لانس" to "Lens",
    "تولوز" to "Toulouse",
    "نانت" to "Nantes",
    "الترجي التونسي" to "Esperance de Tunis",
    "النجم الساحلي" to "Etoile du Sahel",
    "النادي الإفريقي" to "Club Africain",
    "الصفاقسي" to "CS Sfaxien",
    "الاتحاد المنستيري" to "US Monastir",
    "الملعب التونسي" to "Stade Tunisien",
    "النادي البنزرتي" to "CA Bizertin",
    "اتحاد بن قردان" to "US Ben Guerdane",
    "شبيبة القيروان" to "JS Kairouan",
    "المستقبل القابسي" to "Al Mustaqbal Al Qabsi",
    "الأهلي" to "Al Ahly",
    "الزمالك" to "Zamalek",
    "بيراميدز" to "Pyramids FC",
    "المصري البورسعيدي" to "Al Masry",
    "الإسماعيلي" to "Ismaily",
    "الاتحاد السكندري" to "Ittihad of Alexandria",
    "سموحة" to "Smouha",
    "إنبي" to "ENPPI",
    "سيراميكا كليوباترا" to "Ceramica Cleopatra",
    "البنك الأهلي" to "National Bank of Egypt",
    "الفتوة" to "Al-Fotuwa",
    "الجيش" to "Al-Jaish",
    "الكرامة" to "Al-Karamah",
    "تشرين" to "Tishreen",
    "الوحدة" to "Al-Wahda",
    "الاتحاد بحلب" to "Al-Ittihad Aleppo",
    "حطين" to "Hutteen",
    "الطليعة" to "Al-Taliya",
    "الشرطة" to "Al-Shorta",
    "جبلة" to "Jableh",
    "بورتو" to "Porto",
    "بنفيكا" to "Benfica",
    "أياكس" to "Ajax",
    "بشكتاش" to "Besiktas",
    "سلافيا براغ" to "Slavia Prague",
    "ألكمار" to "AZ Alkmaar",
    "بازل" to "Basel",
    "المغرب" to "Morocco",
    "الجزائر" to "Algeria",
    "مصر" to "Egypt",
    "تونس" to "Tunisia",
    "السعودية" to "Saudi Arabia",
    "الأرجنتين" to "Argentina",
    "البرازيل" to "Brazil",
    "فرنسا" to "France",
    "إنجلترا" to "England",
    "إسبانيا" to "Spain",
    "ألمانيا" to "Germany",
    "البرتغال" to "Portugal",
    "هولندا" to "Netherlands",
    "بلجيكا" to "Belgium",
    "إيطاليا" to "Italy",
    "كرواتيا" to "Croatia"
)

val LATIN_COMPS: Map<String, String> = mapOf(
    "الدوري الإنجليزي الممتاز" to "Premier League",
    "الدوري الإسباني" to "La Liga",
    "الدوري الإيطالي" to "Serie A",
    "الدوري الألماني" to "Bundesliga",
    "الدوري الفرنسي" to "Ligue 1",
    "الدوري التونسي" to "Tunisian Ligue 1",
    "الدوري المصري" to "Egyptian Premier League",
    "الدوري السوري" to "Syrian Premier League",
    "دوري أبطال أوروبا" to "UEFA Champions League",
    "الدوري الأوروبي" to "UEFA Europa League",
    "دوري المؤتمر الأوروبي" to "UEFA Conference League",
    "كأس العالم" to "World Cup"
)
