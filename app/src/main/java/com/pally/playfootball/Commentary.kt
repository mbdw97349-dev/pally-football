package com.pally.playfootball

object Commentary {

    fun pick(lines: List<String>): String = lines.random()

    fun arabicNumber(n: Int): String {
        if (n == 0) return "صِفر"
        if (n < 0) return "سالب " + arabicNumber(-n)
        val ones = arrayOf(
            "صِفر", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة",
            "عشرة", "أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر", "ستة عشر",
            "سبعة عشر", "ثمانية عشر", "تسعة عشر"
        )
        val tens = arrayOf("", "", "عِشرون", "ثلاثون", "أربعون", "خمسون", "ستون", "سبعون", "ثمانون", "تسعون")
        val hundreds = arrayOf("", "مِائة", "مائتان", "ثلاثمائة", "أربعمائة", "خمسمائة", "ستمائة", "سبعمائة", "ثمانمائة", "تسعمائة")
        if (n < 20) return ones[n]
        if (n < 100) {
            val t = n / 10
            val o = n % 10
            return if (o == 0) tens[t] else ones[o] + " و" + tens[t]
        }
        if (n < 1000) {
            val h = n / 100
            val r = n % 100
            return if (r == 0) hundreds[h] else hundreds[h] + " و" + arabicNumber(r)
        }
        return n.toString()
    }

    fun num(n: Int): String = arabicNumber(n)

    fun opening(home: String, away: String, competition: String, referee: String): String = pick(listOf(
        "أهلاً بكم في مباراة ${home} ضد ${away} ضمن ${competition}. حكم المباراة اليوم هو ${referee}.",
        "مرحباً بكم في لقاء ${home} مع ${away} في ${competition}. يدير المباراة الحكم ${referee}.",
        "أجواء مباراة ${home} و${away} في ${competition} جاهزة. حكم اللقاء هو ${referee}."
    ))

    fun lineupLine(teamName: String, players: List<Player>): String {
        val sb = StringBuilder()
        sb.append("تشكيلة فريق ${teamName} الأساسية: ")
        val i = 0
        for (p in players) {
            if (i > 0) sb.append("، ")
            sb.append("رقم ${arabicNumber(p.number)} ${p.name}")
        }
        sb.append(".")
        return sb.toString()
    }

    fun kickoff(home: String, away: String): String = pick(listOf(
        "صافرة البداية! انطلقت المباراة بين ${home} و${away}. يلا نتابع",
        "الحكم صفّر، بدأت المباراة بين ${home} و${away}. نتمنى لكم متابعة ممتعة",
        "الكرة في الملعب! ${home} ضد ${away}، والمباراة بدأت الآن"
    ))

    fun halfTime(scoreLine: String): String = pick(listOf(
        "صافرة نهاية الشوط الأول. ${scoreLine}",
        "انتهى الشوط الأول. ${scoreLine}. خذ نفساً وارتاح",
        "الحكم يطلق صافرته لنهاية الشوط الأول. ${scoreLine}"
    ))

    fun secondHalfStart(): String = pick(listOf(
        "انطلق الشوط الثاني! يلا شد حالك",
        "صافرة البداية للشوط الثاني. عدنا إلى الملعب",
        "بدأ الشوط الثاني. النتيجة ما زالت قريبة"
    ))

    fun fullTime(scoreLine: String): String = pick(listOf(
        "صافرة النهاية! النتيجة النهائية: ${scoreLine}",
        "انتهت المباراة! النتيجة النهائية: ${scoreLine}"
    ))

    fun youWin(): String = pick(listOf(
        "مبروك! فوز مستحق، أداء رائع",
        "فوز جميل! مبروك عليك",
        "مبروك! ثلاث نقاط في الجيب"
    ))

    fun youLose(): String = pick(listOf(
        "خسارة موجعة، لكن المباراة القادمة ستكون أفضل",
        "للأسف خسرنا اليوم. المهم أن نتعلم ونعود أقوى"
    ))

    fun drawLine(): String = pick(listOf(
        "تعادل، النقطة تبقى مفيدة",
        "انتهت المباراة بالتعادل"
    ))

    fun goalUser(team: String, scorer: String?, scoreLine: String): String {
        if (scorer != null) {
            return pick(listOf(
                "جوووول! هدف رائع لفريق ${team} عن طريق ${scorer}! النتيجة الآن: ${scoreLine}",
                "جوووول! ${scorer} يسجل لفريق ${team}! الجمهور يشتعل في المدرجات! النتيجة الآن: ${scoreLine}",
                "هدف! تسديدة رائعة من ${scorer}! فريق ${team} يتقدم! النتيجة الآن: ${scoreLine}"
            ))
        }
        return pick(listOf(
            "جوووول! هدف رائع لفريق ${team}! النتيجة الآن: ${scoreLine}",
            "جوووول! الكرة في الشباك لفريق ${team}! النتيجة الآن: ${scoreLine}"
        ))
    }

    fun goalAgainst(team: String, scorer: String?, scoreLine: String): String {
        if (scorer != null) {
            return pick(listOf(
                "هدف للخصم! فريق ${team} يسجل عن طريق ${scorer}. النتيجة الآن: ${scoreLine}. لا بأس، الوقت ما زال طويلاً",
                "آخ! ${scorer} يسجل لفريق ${team}. النتيجة الآن: ${scoreLine}. علينا الرد بسرعة"
            ))
        }
        return pick(listOf(
            "هدف للخصم! فريق ${team} يسجل. النتيجة الآن: ${scoreLine}. علينا الرد بسرعة",
            "آخ! هدف لفريق ${team}. النتيجة الآن: ${scoreLine}"
        ))
    }

    fun varGoalCheck(team: String, referee: String): String = pick(listOf(
        "الحكم ${referee} يشير إلى تقنية الفيديو لمراجعة هدف فريق ${team}. لحظة من فضلك",
        "مراجعة من تقنية الفيديو! الحكم ${referee} يتحقق من هدف فريق ${team}. انتظروا القرار"
    ))

    fun varGoalStands(team: String, scorer: String?, scoreLine: String): String {
        if (scorer != null) {
            return "قرار الفيديو: الهدف صحيح! هدف لفريق ${team} عن طريق ${scorer}! النتيجة الآن: ${scoreLine}"
        }
        return "قرار الفيديو: الهدف صحيح! هدف لفريق ${team}! النتيجة الآن: ${scoreLine}"
    }

    fun varGoalDisallowed(team: String, offside: Boolean): String {
        val reason = if (offside) "التسلل" else "وجود خطأ في بناء الهجمة"
        return pick(listOf(
            "قرار الفيديو: الهدف ملغى بسبب ${reason}! لا هدف لفريق ${team}",
            "بعد مراجعة تقنية الفيديو: الهدف لا يحتسب، والسبب ${reason}. تبقى النتيجة كما هي"
        ))
    }

    fun varPenaltyCheck(team: String, referee: String): String = pick(listOf(
        "الحكم ${referee} يشير إلى نقطة الجزاء! ركلة جزاء مبدئية لفريق ${team}. مراجعة الفيديو جارية",
        "مراجعة الفيديو! الحكم ${referee} يتحقق من وجود ركلة جزاء لفريق ${team}"
    ))

    fun varPenaltyGiven(team: String): String = pick(listOf(
        "قرار الفيديو: ركلة الجزاء ثابتة! ركلة جزاء لفريق ${team}",
        "بعد المراجعة، الحكم يؤكد: ركلة جزاء لفريق ${team}!"
    ))

    fun varPenaltyCancelled(team: String): String = pick(listOf(
        "قرار الفيديو: لا توجد ركلة جزاء! الحكم يلغي ركلة الجزاء لفريق ${team}",
        "بعد المراجعة: الحكم يلغي ركلة الجزاء! لا شيء لفريق ${team}"
    ))

    fun varOffside(team: String, referee: String): String = pick(listOf(
        "الحكم المساعد يرفع الراية! تسلل على فريق ${team}. تقنية الفيديو تؤكد قرار الحكم ${referee}",
        "تسلل! الراية مرفوعة ضد فريق ${team}، ومراجعة الفيديو تؤكد القرار"
    ))

    fun penaltyGoal(team: String, scorer: String?, scoreLine: String): String {
        if (scorer != null) return "جوووول! ${scorer} يسدد ركلة الجزاء بثقة في الشباك لفريق ${team}! النتيجة الآن: ${scoreLine}"
        return "جوووول! ركلة الجزاء تتحول إلى هدف لفريق ${team}! النتيجة الآن: ${scoreLine}"
    }

    fun penaltySaved(team: String, scorer: String?): String {
        if (scorer != null) return "الحارس يتصدى لركلة جزاء ${scorer} من فريق ${team}! تبقى النتيجة كما هي"
        return "الحارس يتصدى لركلة جزاء فريق ${team}! تبقى النتيجة كما هي"
    }

    fun penaltyWide(team: String, scorer: String?): String {
        if (scorer != null) return "${scorer} يهدر ركلة الجزاء لفريق ${team}، الكرة خارج المرمى!"
        return "ركلة جزاء فريق ${team} ضائعة خارج المرمى!"
    }

    fun penaltySavedAgainstOpponent(scorer: String?): String {
        if (scorer != null) return "حارسك يتصدى لركلة جزاء ${scorer}! إنقاذ رائع!"
        return "حارسك يتصدى لركلة الجزاء! إنقاذ رائع!"
    }

    fun penaltyWideAgainstOpponent(scorer: String?): String {
        if (scorer != null) return "${scorer} يهدر ركلة الجزاء للخصم، الكرة خارج المرمى!"
        return "ركلة الجزاء للخصم ضائعة خارج المرمى!"
    }

    fun passOk(zoneLabel: String): String = pick(listOf(
        "تمريرة جميلة، الكرة تصل إلى ${zoneLabel}",
        "تمريرة دقيقة، الكرة الآن في ${zoneLabel}",
        "أحسنت، تمريرة ناجحة إلى ${zoneLabel}"
    ))

    fun passFail(): String = pick(listOf(
        "انقطعت التمريرة! الخصم يقطع الكرة",
        "تمريرة خاطئة، الخصم يستفيد منها",
        "الكرة تضيع من التمريرة"
    ))

    fun dribbleOk(zoneLabel: String): String = pick(listOf(
        "مراوغة رائعة! اللاعب يتقدم بالكرة إلى ${zoneLabel}",
        "مهارة جميلة! تجاوز المدافع والكرة الآن في ${zoneLabel}",
        "مراوغة ناجحة، الكرة تصل إلى ${zoneLabel}"
    ))

    fun dribbleFail(): String = pick(listOf(
        "الكرة تضيع بعد المراوغة! الخصم يسترجعها",
        "المدافع ينتزع الكرة بعد محاولة المراوغة"
    ))

    fun foulForUser(referee: String): String = pick(listOf(
        "خطأ! الحكم ${referee} يطلق صافرته. ضربة حرة لك",
        "الحكم ${referee} يحتسب خطأً على الخصم. ضربة حرة لفريقك"
    ))

    fun clearOk(): String = pick(listOf(
        "تشتيت آمن! الكرة تبتعد عن مرماك",
        "إبعاد جيد! الكرة تخرج من منطقتك",
        "تشتيت محسوب، الخطر يزول مؤقتاً"
    ))

    fun userShotSaved(): String = pick(listOf(
        "تسديدة قوية! لكن الحارس يتصدى لها ببراعة",
        "تسديدة في المرمى، والحارس ينقذها",
        "الحارس يتصدى لتسديدتك!"
    ))

    fun userCorner(): String = pick(listOf(
        "الحارس يحولها إلى ركنية! فرصة جديدة",
        "تسديدة صدها الحارس إلى ركنية"
    ))

    fun userShotWide(): String = pick(listOf(
        "تسديدة فوق العارضة! كادت أن تكون هدفاً",
        "الكرة تخرج بجوار القائم! فرصة مهدرة",
        "تسديدة خارج المرمى"
    ))

    fun userShotWideFar(): String = pick(listOf(
        "تسديدة من بعيد، الكرة بعيدة عن المرمى",
        "تسديدة ضعيفة، الحارس يتعامل معها بسهولة"
    ))

    fun aiAdvance(zone: Zone, opp: String): String = when (zone) {
        Zone.DEFENSE -> pick(listOf("فريق ${opp} يمرر في منطقته الدفاعية", "الخصم يخرج بالكرة من الدفاع"))
        Zone.MIDFIELD -> pick(listOf("فريق ${opp} يضغط في وسط الملعب", "الكرة عند الخصم في وسط الملعب"))
        Zone.ATTACK -> pick(listOf("هجمة خطيرة لفريق ${opp}!", "فريق ${opp} يصل إلى منطقتك الهجومية، انتبه"))
    }

    fun userTackle(): String = pick(listOf(
        "قطعت الكرة! الكرة رجعت إليك",
        "استعدت الكرة! دفاعك متماسك"
    ))

    fun aiShotSaved(): String = pick(listOf(
        "تسديدة من الخصم! حارسك يتصدى لها ببراعة",
        "إنقاذ رائع من حارسك!"
    ))

    fun aiCorner(): String = pick(listOf("ركنية للخصم", "الخصم يحصل على ركلة ركنية"))

    fun aiShotMissed(): String = pick(listOf(
        "تسديدة الخصم بعيدة عن المرمى",
        "الخصم يسدد، والكرة تخرج خارج المرمى"
    ))

    fun userWinsBall(): String = pick(listOf(
        "استعدت الكرة بالضغط!",
        "الكرة أصبحت بحوزتك"
    ))

    fun extraTimeStart(scoreLine: String): String = pick(listOf(
        "نهاية الوقت الأصلي بالتعادل: ${scoreLine}. سنلعب وقتاً إضافياً",
        "التعادل مستمر: ${scoreLine}. الحسم في الوقت الإضافي"
    ))

    fun extraTimeHalf(): String = pick(listOf(
        "نهاية الشوط الإضافي الأول",
        "انتهى الشوط الإضافي الأول، وما زال هناك وقت"
    ))

    fun penaltiesIntro(): String = pick(listOf(
        "سنذهب إلى ركلات الترجيح! يا رب",
        "الوقت الإضافي لم يحسمها. الحسم بركلات الترجيح"
    ))

    fun penaltyRound(round: Int, userScored: Boolean, aiScored: Boolean): String {
        val u = if (userScored) "سجلت" else "أهدرت"
        val a = if (aiScored) "والخصم سجل" else "والخصم أهدر"
        return "الجولة ${arabicNumber(round)} من ركلات الترجيح: ${u}، ${a}"
    }

    fun penaltyWin(u: Int, a: Int): String = pick(listOf(
        "مبروك! فزت بركلات الترجيح ${arabicNumber(u)} مقابل ${arabicNumber(a)}",
        "يا سلام! فوز بركلات الترجيح ${arabicNumber(u)} مقابل ${arabicNumber(a)}"
    ))

    fun penaltyLose(u: Int, a: Int): String = pick(listOf(
        "للأسف، خسارة بركلات الترجيح ${arabicNumber(u)} مقابل ${arabicNumber(a)}",
        "خسرت بركلات الترجيح ${arabicNumber(u)} مقابل ${arabicNumber(a)}. المرة القادمة أفضل"
    ))
}
