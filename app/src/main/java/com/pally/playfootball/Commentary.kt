package com.pally.playfootball

object Commentary {

    var language: String = "ar"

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

    fun num(n: Int): String = if (language == "ar") arabicNumber(n) else n.toString()

    fun teamLabel(name: String): String = if (language == "ar") name else (LATIN_TEAMS[name] ?: transliterate(name))

    fun personLabel(name: String): String = if (language == "ar") name else transliterate(name)

    fun compLabel(name: String): String = if (language == "ar") name else (LATIN_COMPS[name] ?: name)

    private fun zoneLabel(zone: Zone): String = when (language) {
        "en" -> when (zone) {
            Zone.DEFENSE -> "your defensive third"
            Zone.MIDFIELD -> "midfield"
            else -> "the attacking third"
        }
        "fr" -> when (zone) {
            Zone.DEFENSE -> "votre tiers défensif"
            Zone.MIDFIELD -> "le milieu de terrain"
            else -> "le tiers offensif"
        }
        "es" -> when (zone) {
            Zone.DEFENSE -> "tu tercio defensivo"
            Zone.MIDFIELD -> "el mediocampo"
            else -> "el tercio ofensivo"
        }
        else -> zone.label
    }

    private fun localZone(label: String): String = when (label) {
        Zone.DEFENSE.label -> zoneLabel(Zone.DEFENSE)
        Zone.MIDFIELD.label -> zoneLabel(Zone.MIDFIELD)
        Zone.ATTACK.label -> zoneLabel(Zone.ATTACK)
        else -> label
    }

    private fun l4(ar: List<String>, en: List<String>, fr: List<String>, es: List<String>): String = when (language) {
        "en" -> pick(en)
        "fr" -> pick(fr)
        "es" -> pick(es)
        else -> pick(ar)
    }

    fun scoreLine(teamA: String, sa: Int, teamB: String, sb: Int): String {
        val a = teamLabel(teamA)
        val b = teamLabel(teamB)
        return when (language) {
            "ar" -> "${a} ${num(sa)} مقابل ${num(sb)} ${b}"
            else -> "${a} ${num(sa)}, ${b} ${num(sb)}"
        }
    }

    fun situation(minute: Int, teamA: String, sa: Int, teamB: String, sb: Int, zone: Zone): String {
        val a = teamLabel(teamA)
        val b = teamLabel(teamB)
        val z = zoneLabel(zone)
        return when (language) {
            "en" -> "Minute ${num(minute)}. $a ${num(sa)}, $b ${num(sb)}. You have the ball in $z"
            "fr" -> "Minute ${num(minute)}. $a ${num(sa)}, $b ${num(sb)}. Vous avez le ballon dans $z"
            "es" -> "Minuto ${num(minute)}. $a ${num(sa)}, $b ${num(sb)}. Tienes el balón en $z"
            else -> "الدقيقة ${num(minute)}. النتيجة: $a ${num(sa)} مقابل ${num(sb)} $b. الكرة عندك في $z"
        }
    }

    fun whatNext(): String = when (language) {
        "en" -> "What do you choose?"
        "fr" -> "Que choisissez-vous ?"
        "es" -> "¿Qué eliges?"
        else -> "ماذا تختار؟"
    }

    fun opening(home: String, away: String, competition: String, referee: String): String {
        val h = teamLabel(home)
        val a = teamLabel(away)
        val c = compLabel(competition)
        val r = personLabel(referee)
        return l4(
            listOf(
                "أهلاً بكم في مباراة $h ضد $a ضمن $c. حكم المباراة اليوم هو $r.",
                "مرحباً بكم في لقاء $h مع $a في $c. يدير المباراة الحكم $r."
            ),
            listOf(
                "Welcome to the match between $h and $a in the $c. Today's referee is $r.",
                "Good evening and welcome to $h versus $a in the $c. The referee is $r."
            ),
            listOf(
                "Bienvenue pour le match entre $h et $a en $c. L'arbitre de la rencontre est $r.",
                "Bonsoir et bienvenue à $h contre $a en $c. L'arbitre est $r."
            ),
            listOf(
                "Bienvenidos al partido entre $h y $a. El árbitro del encuentro es $r.",
                "Buenas noches y bienvenidos a $h contra $a. El árbitro es $r."
            )
        )
    }

    fun lineupLine(teamName: String, players: List<Player>): String {
        val team = teamLabel(teamName)
        val header = when (language) {
            "en" -> "Starting line-up for $team: "
            "fr" -> "Le onze de départ de $team : "
            "es" -> "Alineación titular de $team: "
            else -> "تشكيلة فريق $team الأساسية: "
        }
        val parts = ArrayList<String>()
        for (p in players) {
            val nm = personLabel(p.name)
            parts.add(when (language) {
                "en" -> "number ${num(p.number)} $nm"
                "fr" -> "numéro ${num(p.number)} $nm"
                "es" -> "número ${num(p.number)} $nm"
                else -> "رقم ${num(p.number)} $nm"
            })
        }
        val sep = if (language == "ar") "، " else ", "
        return header + parts.joinToString(sep) + "."
    }

    fun kickoff(home: String, away: String): String {
        val h = teamLabel(home)
        val a = teamLabel(away)
        return l4(
            listOf("صافرة البداية! انطلقت المباراة بين $h و$a. يلا نتابع", "الحكم صفّر، بدأت المباراة بين $h و$a"),
            listOf("Kick-off! The match between $h and $a is under way.", "The referee blows the whistle, and we are off: $h against $a."),
            listOf("Coup d'envoi ! Le match entre $h et $a commence.", "L'arbitre siffle le début de la rencontre : $h contre $a."),
            listOf("¡Comienza el partido! $h contra $a, el balón ya rueda.", "El árbitro pita el inicio: $h frente a $a.")
        )
    }

    fun stoppageTime(minutes: Int): String {
        val n = num(minutes)
        return l4(
            listOf("وقت بدل ضائع: $n دقائق"),
            listOf("There will be $n minutes of added time."),
            listOf("Il y aura $n minutes de temps additionnel."),
            listOf("Habrá $n minutos de tiempo añadido.")
        )
    }

    fun yellowCard(team: String, player: String?, referee: String): String {
        val t = teamLabel(team)
        val p = player?.let { personLabel(it) } ?: t
        val r = personLabel(referee)
        return l4(
            listOf("بطاقة صفراء للحكم $r في وجه $p من فريق $t!", "الحكم $r ينذر $p من فريق $t ببطاقة صفراء"),
            listOf("Yellow card from referee $r for $p of $t!", "Referee $r books $p of $t."),
            listOf("Carton jaune de l'arbitre $r pour $p de $t !", "L'arbitre $r avertit $p de $t."),
            listOf("¡Tarjeta amarilla del árbitro $r para $p de $t!", "El árbitro $r amonesta a $p de $t.")
        )
    }

    fun redCard(team: String, player: String?, referee: String): String {
        val t = teamLabel(team)
        val p = player?.let { personLabel(it) } ?: t
        val r = personLabel(referee)
        return l4(
            listOf("بطاقة حمراء! الحكم $r يطرد $p من فريق $t!", "طرد مباشر! $p من فريق $t يخرج من الملعب بعد قرار الحكم $r"),
            listOf("Red card! Referee $r sends off $p of $t!", "A straight red card! $p of $t is sent off by referee $r."),
            listOf("Carton rouge ! L'arbitre $r expulse $p de $t !", "Carton rouge direct ! $p de $t est expulsé par l'arbitre $r."),
            listOf("¡Tarjeta roja! ¡El árbitro $r expulsa a $p de $t!", "¡Roja directa! $p de $t deja el campo por decisión del árbitro $r.")
        )
    }

    fun substitutionDone(team: String, playerIn: String, playerOut: String): String {
        val t = teamLabel(team)
        val pi = personLabel(playerIn)
        val po = personLabel(playerOut)
        return l4(
            listOf("تبديل لفريق $t: $pi يدخل مكان $po"),
            listOf("Substitution for $t: $pi comes on for $po."),
            listOf("Changement pour $t : $pi entre à la place de $po."),
            listOf("Cambio en $t: $pi entra por $po.")
        )
    }

    fun halfTime(scoreLine: String): String = l4(
        listOf("صافرة نهاية الشوط الأول. $scoreLine", "انتهى الشوط الأول. $scoreLine"),
        listOf("Half-time! $scoreLine.", "The referee ends the first half. $scoreLine."),
        listOf("Mi-temps ! $scoreLine.", "L'arbitre siffle la fin de la première période. $scoreLine."),
        listOf("¡Descanso! $scoreLine.", "El árbitro señala el final de la primera parte. $scoreLine.")
    )

    fun secondHalfStart(): String = l4(
        listOf("انطلق الشوط الثاني! يلا شد حالك", "صافرة البداية للشوط الثاني. عدنا إلى الملعب"),
        listOf("The second half is under way!", "We are back on the pitch for the second half."),
        listOf("La seconde période est lancée !", "Nous sommes de retour sur le terrain pour la deuxième mi-temps."),
        listOf("¡Arranca la segunda parte!", "Volvemos al campo para la segunda mitad.")
    )

    fun fullTime(scoreLine: String): String = l4(
        listOf("صافرة النهاية! النتيجة النهائية: $scoreLine", "انتهت المباراة! النتيجة النهائية: $scoreLine"),
        listOf("Full time! Final score: $scoreLine.", "The referee blows the final whistle. Final score: $scoreLine."),
        listOf("Coup de sifflet final ! Score final : $scoreLine.", "Le match est terminé. Score final : $scoreLine."),
        listOf("¡Final del partido! Resultado final: $scoreLine.", "El árbitro pita el final. Resultado final: $scoreLine.")
    )

    fun youWin(): String = l4(
        listOf("مبروك! فوز مستحق، أداء رائع", "فوز جميل! مبروك عليك"),
        listOf("Congratulations! A well-deserved win.", "What a win! Well played."),
        listOf("Félicitations ! Une victoire méritée.", "Belle victoire ! Bravo."),
        listOf("¡Enhorabuena! Victoria merecida.", "¡Gran victoria! Muy bien jugado.")
    )

    fun youLose(): String = l4(
        listOf("خسارة موجعة، لكن المباراة القادمة ستكون أفضل", "للأسف خسرنا اليوم. المهم أن نتعلم ونعود أقوى"),
        listOf("A tough defeat, but the next match will be better.", "We lost today, but we will come back stronger."),
        listOf("Une défaite difficile, mais le prochain match sera meilleur.", "Défaite aujourd'hui, mais on reviendra plus forts."),
        listOf("Una derrota dura, pero el próximo partido será mejor.", "Hoy perdimos, pero volveremos más fuertes.")
    )

    fun drawLine(): String = l4(
        listOf("تعادل، النقطة تبقى مفيدة", "انتهت المباراة بالتعادل"),
        listOf("A draw, and the point still counts.", "The match ends in a draw."),
        listOf("Un match nul, le point compte quand même.", "La rencontre se termine sur un match nul."),
        listOf("Empate, y el punto cuenta.", "El partido termina en empate.")
    )

    fun goalUser(team: String, scorer: String?, scoreLine: String): String {
        val t = teamLabel(team)
        val s = scorer?.let { personLabel(it) }
        if (s != null) {
            return l4(
                listOf("جوووول! هدف رائع لفريق $t عن طريق $s! النتيجة الآن: $scoreLine", "جوووول! $s يسجل لفريق $t! الجمهور يشتعل في المدرجات! النتيجة الآن: $scoreLine"),
                listOf("Goal! A wonderful goal for $t by $s! The score is now $scoreLine.", "Goal! $s scores for $t! The crowd erupts! The score is now $scoreLine."),
                listOf("But ! Quel but pour $t signé $s ! Le score est maintenant $scoreLine.", "But ! $s marque pour $t ! Le stade explose ! Le score est maintenant $scoreLine."),
                listOf("¡Gol! ¡Un golazo de $t obra de $s! El marcador es ahora $scoreLine.", "¡Gol! ¡$s marca para $t! ¡El estadio estalla! El marcador es ahora $scoreLine.")
            )
        }
        return l4(
            listOf("جوووول! هدف رائع لفريق $t! النتيجة الآن: $scoreLine"),
            listOf("Goal! A wonderful goal for $t! The score is now $scoreLine."),
            listOf("But ! Quel but pour $t ! Le score est maintenant $scoreLine."),
            listOf("¡Gol! ¡Gran gol para $t! El marcador es ahora $scoreLine.")
        )
    }

    fun goalAgainst(team: String, scorer: String?, scoreLine: String): String {
        val t = teamLabel(team)
        val s = scorer?.let { personLabel(it) }
        if (s != null) {
            return l4(
                listOf("هدف للخصم! فريق $t يسجل عن طريق $s. النتيجة الآن: $scoreLine. لا بأس، الوقت ما زال طويلاً", "آخ! $s يسجل لفريق $t. النتيجة الآن: $scoreLine. علينا الرد بسرعة"),
                listOf("Goal for the opponents! $s scores for $t. The score is now $scoreLine. There is still time.", "Oh no! $s scores for $t. The score is now $scoreLine. We need to respond quickly."),
                listOf("But pour l'adversaire ! $s marque pour $t. Le score est maintenant $scoreLine. Il reste du temps.", "Oh non ! $s marque pour $t. Le score est maintenant $scoreLine. Il faut réagir vite."),
                listOf("¡Gol del rival! $s marca para $t. El marcador es ahora $scoreLine. Todavía hay tiempo.", "¡Ay! $s marca para $t. El marcador es ahora $scoreLine. Hay que reaccionar rápido.")
            )
        }
        return l4(
            listOf("هدف للخصم! فريق $t يسجل. النتيجة الآن: $scoreLine. علينا الرد بسرعة"),
            listOf("Goal for the opponents! $t score. The score is now $scoreLine."),
            listOf("But pour l'adversaire ! $t marque. Le score est maintenant $scoreLine."),
            listOf("¡Gol del rival! $t marca. El marcador es ahora $scoreLine.")
        )
    }

    fun varGoalCheck(team: String, referee: String): String {
        val t = teamLabel(team)
        val r = personLabel(referee)
        return l4(
            listOf("الحكم $r يشير إلى تقنية الفيديو لمراجعة هدف فريق $t. لحظة من فضلك", "مراجعة من تقنية الفيديو! الحكم $r يتحقق من هدف فريق $t. انتظروا القرار"),
            listOf("The referee $r signals a VAR review of the goal for $t. One moment please.", "VAR review! Referee $r is checking the goal for $t. Please wait for the decision."),
            listOf("L'arbitre $r fait appel à la VAR pour vérifier le but de $t. Un instant s'il vous plaît.", "Vérification VAR ! L'arbitre $r contrôle le but de $t. Attendez la décision."),
            listOf("El árbitro $r señala revisión VAR del gol de $t. Un momento, por favor.", "¡Revisión VAR! El árbitro $r comprueba el gol de $t. Esperen la decisión.")
        )
    }

    fun varGoalStands(team: String, scorer: String?, scoreLine: String): String {
        val t = teamLabel(team)
        val s = scorer?.let { personLabel(it) }
        if (s != null) {
            return l4(
                listOf("قرار الفيديو: الهدف صحيح! هدف لفريق $t عن طريق $s! النتيجة الآن: $scoreLine"),
                listOf("VAR decision: the goal stands! $s scores for $t! The score is now $scoreLine."),
                listOf("Décision VAR : le but est validé ! $s marque pour $t ! Le score est maintenant $scoreLine."),
                listOf("Decisión VAR: ¡el gol vale! ¡$s marca para $t! El marcador es ahora $scoreLine.")
            )
        }
        return l4(
            listOf("قرار الفيديو: الهدف صحيح! هدف لفريق $t! النتيجة الآن: $scoreLine"),
            listOf("VAR decision: the goal stands for $t! The score is now $scoreLine."),
            listOf("Décision VAR : le but est validé pour $t ! Le score est maintenant $scoreLine."),
            listOf("Decisión VAR: ¡el gol vale para $t! El marcador es ahora $scoreLine.")
        )
    }

    fun varGoalDisallowed(team: String, offside: Boolean): String {
        val t = teamLabel(team)
        val reason = when (language) {
            "en" -> if (offside) "offside" else "a foul in the build-up"
            "fr" -> if (offside) "un hors-jeu" else "une faute dans l'action"
            "es" -> if (offside) "fuera de juego" else "una falta en la jugada"
            else -> if (offside) "التسلل" else "وجود خطأ في بناء الهجمة"
        }
        return l4(
            listOf("قرار الفيديو: الهدف ملغى بسبب $reason! لا هدف لفريق $t", "بعد مراجعة تقنية الفيديو: الهدف لا يحتسب، والسبب $reason. تبقى النتيجة كما هي"),
            listOf("VAR decision: the goal is disallowed for $reason! No goal for $t.", "After the VAR review, the goal is ruled out for $reason. The score stays the same for $t."),
            listOf("Décision VAR : le but est annulé pour $reason ! Pas de but pour $t.", "Après la VAR, le but est refusé pour $reason. Le score reste inchangé pour $t."),
            listOf("Decisión VAR: ¡gol anulado por $reason! No hay gol para $t.", "Tras la revisión, el gol queda anulado por $reason. El marcador no cambia para $t.")
        )
    }

    fun varPenaltyCheck(team: String, referee: String): String {
        val t = teamLabel(team)
        val r = personLabel(referee)
        return l4(
            listOf("الحكم $r يشير إلى نقطة الجزاء! ركلة جزاء مبدئية لفريق $t. مراجعة الفيديو جارية", "مراجعة الفيديو! الحكم $r يتحقق من وجود ركلة جزاء لفريق $t"),
            listOf("The referee $r points to the spot! A penalty for $t, pending a VAR review.", "VAR review! Referee $r is checking a possible penalty for $t."),
            listOf("L'arbitre $r désigne le point de penalty ! Penalty pour $t, en attente de la VAR.", "Vérification VAR ! L'arbitre $r vérifie un possible penalty pour $t."),
            listOf("¡El árbitro $r señala el punto de penalti! Penalti para $t, pendiente de revisión VAR.", "¡Revisión VAR! El árbitro $r comprueba un posible penalti para $t.")
        )
    }

    fun varPenaltyGiven(team: String): String {
        val t = teamLabel(team)
        return l4(
            listOf("قرار الفيديو: ركلة الجزاء ثابتة! ركلة جزاء لفريق $t", "بعد المراجعة، الحكم يؤكد: ركلة جزاء لفريق $t!"),
            listOf("VAR decision: the penalty stands! Penalty to $t.", "After the review, the referee confirms: penalty for $t!"),
            listOf("Décision VAR : le penalty est confirmé ! Penalty pour $t.", "Après la vérification, l'arbitre confirme : penalty pour $t !"),
            listOf("Decisión VAR: ¡el penalti se mantiene! Penalti para $t.", "Tras la revisión, el árbitro confirma: ¡penalti para $t!")
        )
    }

    fun varPenaltyCancelled(team: String): String {
        val t = teamLabel(team)
        return l4(
            listOf("قرار الفيديو: لا توجد ركلة جزاء! الحكم يلغي ركلة الجزاء لفريق $t", "بعد المراجعة: الحكم يلغي ركلة الجزاء! لا شيء لفريق $t"),
            listOf("VAR decision: no penalty! The referee overturns the penalty for $t.", "After the review, the referee cancels the penalty. No penalty for $t."),
            listOf("Décision VAR : pas de penalty ! L'arbitre annule le penalty pour $t.", "Après la vérification, l'arbitre annule le penalty. Rien pour $t."),
            listOf("Decisión VAR: ¡no hay penalti! El árbitro anula el penalti para $t.", "Tras la revisión, el árbitro cancela el penalti. Nada para $t.")
        )
    }

    fun varOffside(team: String, referee: String): String {
        val t = teamLabel(team)
        val r = personLabel(referee)
        return l4(
            listOf("الحكم المساعد يرفع الراية! تسلل على فريق $t. تقنية الفيديو تؤكد قرار الحكم $r", "تسلل! الراية مرفوعة ضد فريق $t، ومراجعة الفيديو تؤكد القرار"),
            listOf("The assistant referee raises his flag! Offside against $t. VAR confirms the call by referee $r.", "Offside! The flag is up against $t, and the VAR review backs the decision."),
            listOf("L'arbitre assistant lève son drapeau ! Hors-jeu contre $t. La VAR confirme la décision de l'arbitre $r.", "Hors-jeu ! Le drapeau est levé contre $t, et la VAR confirme la décision."),
            listOf("¡El asistente levanta la bandera! Fuera de juego de $t. El VAR confirma la decisión del árbitro $r.", "¡Fuera de juego! La bandera está levantada contra $t y la revisión VAR confirma la decisión.")
        )
    }

    fun penaltyGoal(team: String, scorer: String?, scoreLine: String): String {
        val t = teamLabel(team)
        val s = scorer?.let { personLabel(it) }
        if (s != null) {
            return l4(
                listOf("جوووول! $s يسدد ركلة الجزاء بثقة في الشباك لفريق $t! النتيجة الآن: $scoreLine"),
                listOf("Goal! $s calmly converts the penalty for $t! The score is now $scoreLine."),
                listOf("But ! $s transforme le penalty avec sang-froid pour $t ! Le score est maintenant $scoreLine."),
                listOf("¡Gol! ¡$s transforma el penalti con calma para $t! El marcador es ahora $scoreLine.")
            )
        }
        return l4(
            listOf("جوووول! ركلة الجزاء تتحول إلى هدف لفريق $t! النتيجة الآن: $scoreLine"),
            listOf("Goal! The penalty is converted for $t! The score is now $scoreLine."),
            listOf("But ! Le penalty est transformé pour $t ! Le score est maintenant $scoreLine."),
            listOf("¡Gol! ¡El penalti se convierte en gol para $t! El marcador es ahora $scoreLine.")
        )
    }

    fun penaltySaved(team: String, scorer: String?): String {
        val t = teamLabel(team)
        val s = scorer?.let { personLabel(it) }
        if (s != null) {
            return l4(
                listOf("الحارس يتصدى لركلة جزاء $s من فريق $t! تبقى النتيجة كما هي"),
                listOf("The goalkeeper saves the penalty from $s of $t! The score stays the same."),
                listOf("Le gardien arrête le penalty de $s, joueur de $t ! Le score reste inchangé."),
                listOf("¡El portero para el penalti de $s, de $t! El marcador no cambia.")
            )
        }
        return l4(
            listOf("الحارس يتصدى لركلة جزاء فريق $t! تبقى النتيجة كما هي"),
            listOf("The goalkeeper saves the penalty from $t! The score stays the same."),
            listOf("Le gardien arrête le penalty de $t ! Le score reste inchangé."),
            listOf("¡El portero para el penalti de $t! El marcador no cambia.")
        )
    }

    fun penaltyWide(team: String, scorer: String?): String {
        val t = teamLabel(team)
        val s = scorer?.let { personLabel(it) }
        if (s != null) {
            return l4(
                listOf("$s يهدر ركلة الجزاء لفريق $t، الكرة خارج المرمى!"),
                listOf("$s misses the penalty for $t, the ball goes wide!"),
                listOf("$s manque son penalty pour $t, le ballon passe à côté !"),
                listOf("¡$s falla el penalti para $t, el balón se va fuera!")
            )
        }
        return l4(
            listOf("ركلة جزاء فريق $t ضائعة خارج المرمى!"),
            listOf("The penalty for $t goes wide!"),
            listOf("Le penalty de $t passe à côté !"),
            listOf("¡El penalti de $t se va fuera!")
        )
    }

    fun penaltySavedAgainstOpponent(scorer: String?): String {
        val s = scorer?.let { personLabel(it) }
        if (s != null) {
            return l4(
                listOf("حارسك يتصدى لركلة جزاء $s! إنقاذ رائع!"),
                listOf("Your goalkeeper saves the penalty from $s! What a stop!"),
                listOf("Votre gardien arrête le penalty de $s ! Quel arrêt !"),
                listOf("¡Tu portero para el penalti de $s! ¡Qué parada!")
            )
        }
        return l4(
            listOf("حارسك يتصدى لركلة الجزاء! إنقاذ رائع!"),
            listOf("Your goalkeeper saves the penalty! What a stop!"),
            listOf("Votre gardien arrête le penalty ! Quel arrêt !"),
            listOf("¡Tu portero para el penalti! ¡Qué parada!")
        )
    }

    fun penaltyWideAgainstOpponent(scorer: String?): String {
        val s = scorer?.let { personLabel(it) }
        if (s != null) {
            return l4(
                listOf("$s يهدر ركلة الجزاء للخصم، الكرة خارج المرمى!"),
                listOf("$s misses the penalty for the opponents, the ball goes wide!"),
                listOf("$s manque le penalty de l'adversaire, le ballon passe à côté !"),
                listOf("¡$s falla el penalti del rival, el balón se va fuera!")
            )
        }
        return l4(
            listOf("ركلة الجزاء للخصم ضائعة خارج المرمى!"),
            listOf("The opponents' penalty goes wide!"),
            listOf("Le penalty de l'adversaire passe à côté !"),
            listOf("¡El penalti del rival se va fuera!")
        )
    }

    fun passOk(label: String): String {
        val z = localZone(label)
        return l4(
            listOf("تمريرة جميلة، الكرة تصل إلى $z", "تمريرة دقيقة، الكرة الآن في $z"),
            listOf("A fine pass, the ball moves into $z.", "Accurate passing, the ball is now in $z."),
            listOf("Belle passe, le ballon arrive dans $z.", "Passe précise, le ballon est maintenant dans $z."),
            listOf("Buen pase, el balón llega a $z.", "Pase preciso, el balón está ahora en $z.")
        )
    }

    fun passFail(): String = l4(
        listOf("انقطعت التمريرة! الخصم يقطع الكرة", "تمريرة خاطئة، الخصم يستفيد منها"),
        listOf("The pass is intercepted! The opponent wins the ball.", "A misplaced pass, and the opponent takes advantage."),
        listOf("La passe est interceptée ! L'adversaire récupère le ballon.", "Passe ratée, l'adversaire en profite."),
        listOf("¡El pase es interceptado! El rival se queda con el balón.", "Pase fallido, el rival lo aprovecha.")
    )

    fun dribbleOk(label: String): String {
        val z = localZone(label)
        return l4(
            listOf("مراوغة رائعة! اللاعب يتقدم بالكرة إلى $z", "مهارة جميلة! تجاوز المدافع والكرة الآن في $z"),
            listOf("A great dribble! He beats the defender and moves into $z.", "Skillful run! The ball is now in $z."),
            listOf("Un dribble magnifique ! Il élimine le défenseur et le ballon arrive dans $z.", "Quelle technique ! Le ballon est maintenant dans $z."),
            listOf("¡Gran regate! Se lleva al defensor y el balón llega a $z.", "¡Qué habilidad! El balón está ahora en $z.")
        )
    }

    fun dribbleFail(): String = l4(
        listOf("الكرة تضيع بعد المراوغة! الخصم يسترجعها", "المدافع ينتزع الكرة بعد محاولة المراوغة"),
        listOf("The ball is lost after the dribble! The opponent recovers it.", "The defender wins the ball after the dribble attempt."),
        listOf("Le ballon est perdu après le dribble ! L'adversaire le récupère.", "Le défenseur récupère le ballon après le dribble."),
        listOf("¡El balón se pierde tras el regate! El rival lo recupera.", "El defensor se queda con el balón tras el regate.")
    )

    fun foulForUser(referee: String): String {
        val r = personLabel(referee)
        return l4(
            listOf("خطأ! الحكم $r يطلق صافرته. ضربة حرة لك", "الحكم $r يحتسب خطأً على الخصم. ضربة حرة لفريقك"),
            listOf("Foul! Referee $r blows the whistle. Free kick for you.", "Referee $r gives a foul against the opponent. Free kick for your team."),
            listOf("Faute ! L'arbitre $r siffle. Coup franc pour vous.", "L'arbitre $r siffle une faute contre l'adversaire. Coup franc pour votre équipe."),
            listOf("¡Falta! El árbitro $r pita. Falta a tu favor.", "El árbitro $r señala falta del rival. Tiro libre para tu equipo.")
        )
    }

    fun clearOk(): String = l4(
        listOf("تشتيت آمن! الكرة تبتعد عن مرماك", "إبعاد جيد! الكرة تخرج من منطقتك"),
        listOf("A safe clearance! The ball is away from your goal.", "Good clearance! The ball leaves your area."),
        listOf("Un dégagement sûr ! Le ballon s'éloigne de votre but.", "Bon dégagement ! Le ballon sort de votre zone."),
        listOf("¡Despeje seguro! El balón se aleja de tu portería.", "¡Buen despeje! El balón sale de tu zona.")
    )

    fun userShotSaved(): String = l4(
        listOf("تسديدة قوية! لكن الحارس يتصدى لها ببراعة", "الحارس يتصدى لتسديدتك!"),
        listOf("A powerful shot! But the goalkeeper makes a great save.", "The goalkeeper saves your shot!"),
        listOf("Une frappe puissante ! Mais le gardien fait un bel arrêt.", "Le gardien arrête ta frappe !"),
        listOf("¡Disparo potente! Pero el portero hace una gran parada.", "¡El portero para tu disparo!")
    )

    fun userCorner(): String = l4(
        listOf("الحارس يحولها إلى ركنية! فرصة جديدة", "تسديدة صدها الحارس إلى ركنية"),
        listOf("The goalkeeper tips it behind for a corner! Another chance."),
        listOf("Le gardien repousse le tir en corner ! Nouvelle occasion."),
        listOf("¡El portero desvía el disparo a córner! Nueva ocasión.")
    )

    fun userShotWide(): String = l4(
        listOf("تسديدة فوق العارضة! كادت أن تكون هدفاً", "الكرة تخرج بجوار القائم! فرصة مهدرة"),
        listOf("The shot goes over the bar! So close.", "The ball goes wide of the post! A chance missed."),
        listOf("La frappe passe au-dessus de la barre ! Tout près.", "Le ballon frôle le poteau ! Occasion manquée."),
        listOf("¡El disparo se va por encima del larguero! Muy cerca.", "¡El balón se va junto al poste! Ocasión fallada.")
    )

    fun userShotWideFar(): String = l4(
        listOf("تسديدة من بعيد، الكرة بعيدة عن المرمى", "تسديدة ضعيفة، الحارس يتعامل معها بسهولة"),
        listOf("A shot from distance, well off target.", "A weak shot, easily gathered by the goalkeeper."),
        listOf("Une frappe de loin, loin du cadre.", "Un tir faible, facilement capté par le gardien."),
        listOf("Un disparo desde lejos, muy desviado.", "Un disparo flojo, el portero lo atrapa fácilmente.")
    )

    fun aiAdvance(zone: Zone, opp: String): String {
        val o = teamLabel(opp)
        return when (zone) {
            Zone.DEFENSE -> l4(
                listOf("فريق $o يمرر في منطقته الدفاعية", "الخصم يخرج بالكرة من الدفاع"),
                listOf("$o are passing in their own half.", "The opponents play the ball out from the back."),
                listOf("$o fait circuler le ballon dans sa moitié de terrain.", "L'adversaire relance depuis sa défense."),
                listOf("$o mueve el balón en su campo.", "El rival saca el balón desde atrás.")
            )
            Zone.MIDFIELD -> l4(
                listOf("فريق $o يضغط في وسط الملعب", "الكرة عند الخصم في وسط الملعب"),
                listOf("$o are pressing in midfield.", "The opponents have the ball in midfield."),
                listOf("$o presse au milieu de terrain.", "L'adversaire a le ballon au milieu."),
                listOf("$o presiona en el mediocampo.", "El rival tiene el balón en el mediocampo.")
            )
            Zone.ATTACK -> l4(
                listOf("هجمة خطيرة لفريق $o!", "فريق $o يصل إلى منطقتك الهجومية، انتبه"),
                listOf("Dangerous attack from $o!", "$o are advancing into your final third, watch out."),
                listOf("Attaque dangereuse de $o !", "$o arrive dans votre dernier tiers, attention."),
                listOf("¡Ataque peligroso de $o!", "$o llega a tu último tercio, cuidado.")
            )
        }
    }

    fun userTackle(): String = l4(
        listOf("قطعت الكرة! الكرة رجعت إليك", "استعدت الكرة! دفاعك متماسك"),
        listOf("You win the ball back!", "Good tackle, the ball is yours again."),
        listOf("Vous récupérez le ballon !", "Bon tacle, le ballon est à vous."),
        listOf("¡Recuperas el balón!", "Buen quite, el balón vuelve a ser tuyo.")
    )

    fun aiShotSaved(): String = l4(
        listOf("تسديدة من الخصم! حارسك يتصدى لها ببراعة", "إنقاذ رائع من حارسك!"),
        listOf("A shot from the opponents! Your goalkeeper makes a great save.", "A superb save from your goalkeeper!"),
        listOf("Une frappe de l'adversaire ! Votre gardien fait un bel arrêt.", "Un superbe arrêt de votre gardien !"),
        listOf("¡Disparo del rival! Tu portero hace una gran parada.", "¡Una parada espectacular de tu portero!")
    )

    fun aiCorner(): String = l4(
        listOf("ركنية للخصم", "الخصم يحصل على ركلة ركنية"),
        listOf("A corner for the opponents."),
        listOf("Corner pour l'adversaire."),
        listOf("Córner para el rival.")
    )

    fun aiShotMissed(): String = l4(
        listOf("تسديدة الخصم بعيدة عن المرمى", "الخصم يسدد، والكرة تخرج خارج المرمى"),
        listOf("The opponents' shot goes wide.", "The opponent shoots, and the ball goes off target."),
        listOf("La frappe de l'adversaire passe à côté.", "L'adversaire tire, et le ballon sort du cadre."),
        listOf("El disparo del rival se va fuera.", "El rival dispara y el balón sale desviado.")
    )

    fun userWinsBall(): String = l4(
        listOf("استعدت الكرة بالضغط!", "الكرة أصبحت بحوزتك"),
        listOf("You win the ball back with pressure!", "The ball is yours again."),
        listOf("Vous récupérez le ballon grâce au pressing !", "Le ballon est de nouveau à vous."),
        listOf("¡Recuperas el balón con la presión!", "El balón vuelve a ser tuyo.")
    )

    fun extraTimeStart(scoreLine: String): String = l4(
        listOf("نهاية الوقت الأصلي بالتعادل: $scoreLine. سنلعب وقتاً إضافياً", "التعادل مستمر: $scoreLine. الحسم في الوقت الإضافي"),
        listOf("The match is level at the end of normal time: $scoreLine. We go to extra time.", "Still level at $scoreLine. Extra time will decide it."),
        listOf("Le temps réglementaire se termine à égalité : $scoreLine. Place aux prolongations.", "Toujours à égalité : $scoreLine. Les prolongations vont décider."),
        listOf("Empate al final del tiempo reglamentario: $scoreLine. Vamos a la prórroga.", "Sigue el empate: $scoreLine. La prórroga decidirá.")
    )

    fun extraTimeHalf(): String = l4(
        listOf("نهاية الشوط الإضافي الأول", "انتهى الشوط الإضافي الأول، وما زال هناك وقت"),
        listOf("The first half of extra time is over."),
        listOf("La première période des prolongations est terminée."),
        listOf("Termina la primera parte de la prórroga.")
    )

    fun penaltiesIntro(): String = l4(
        listOf("سنذهب إلى ركلات الترجيح! يا رب", "الوقت الإضافي لم يحسمها. الحسم بركلات الترجيح"),
        listOf("We are going to a penalty shoot-out!", "Extra time could not separate them. It all comes down to penalties."),
        listOf("On va aux tirs au but !", "Les prolongations n'ont rien changé. Tout se jouera aux tirs au but."),
        listOf("¡Vamos a la tanda de penaltis!", "La prórroga no decidió. Todo se decidirá en los penaltis.")
    )

    fun penaltyRound(round: Int, userScored: Boolean, aiScored: Boolean): String {
        val r = num(round)
        return l4(
            listOf("الجولة $r من ركلات الترجيح: ${if (userScored) "سجلت" else "أهدرت"}، ${if (aiScored) "والخصم سجل" else "والخصم أهدر"}"),
            listOf("Penalty number $r: ${if (userScored) "you score" else "you miss"}, ${if (aiScored) "and the opponent scores" else "and the opponent misses"}."),
            listOf("Tir au but numéro $r : ${if (userScored) "vous marquez" else "vous manquez"}, ${if (aiScored) "et l'adversaire marque" else "et l'adversaire manque"}."),
            listOf("Penalti número $r: ${if (userScored) "marcas" else "fallas"}, ${if (aiScored) "y el rival marca" else "y el rival falla"}.")
        )
    }

    fun penaltyWin(u: Int, a: Int): String = l4(
        listOf("مبروك! فزت بركلات الترجيح ${num(u)} مقابل ${num(a)}"),
        listOf("Congratulations! You win the shoot-out ${num(u)} to ${num(a)}."),
        listOf("Félicitations ! Vous gagnez aux tirs au but ${num(u)} à ${num(a)}."),
        listOf("¡Enhorabuena! Ganas la tanda de penaltis por ${num(u)} a ${num(a)}.")
    )

    fun penaltyLose(u: Int, a: Int): String = l4(
        listOf("للأسف، خسارة بركلات الترجيح ${num(u)} مقابل ${num(a)}"),
        listOf("Unfortunately you lose the shoot-out ${num(u)} to ${num(a)}."),
        listOf("Malheureusement, vous perdez aux tirs au but ${num(u)} à ${num(a)}."),
        listOf("Lamentablemente pierdes la tanda de penaltis por ${num(u)} a ${num(a)}.")
    )

    fun penaltyDuelRound(round: Int, hostScored: Boolean, guestScored: Boolean): String {
        val r = num(round)
        return l4(
            listOf("الجولة $r من ركلات الترجيح: ${if (hostScored) "المضيف سجل" else "المضيف أهدر"}، ${if (guestScored) "والضيف سجل" else "والضيف أهدر"}"),
            listOf("Penalty number $r: ${if (hostScored) "the host scores" else "the host misses"}, ${if (guestScored) "the guest scores" else "the guest misses"}."),
            listOf("Tir au but numéro $r : ${if (hostScored) "l'hôte marque" else "l'hôte manque"}, ${if (guestScored) "l'invité marque" else "l'invité manque"}."),
            listOf("Penalti número $r: ${if (hostScored) "el local marca" else "el local falla"}, ${if (guestScored) "el visitante marca" else "el visitante falla"}.")
        )
    }

    fun penaltyDuelResult(h: Int, g: Int): String = l4(
        listOf("انتهت ركلات الترجيح: المضيف ${num(h)} مقابل ${num(g)} للضيف"),
        listOf("The shoot-out is over: host ${num(h)}, guest ${num(g)}."),
        listOf("Les tirs au but sont terminés : l'hôte ${num(h)}, l'invité ${num(g)}."),
        listOf("La tanda de penaltis termina: local ${num(h)}, visitante ${num(g)}.")
    )
}
