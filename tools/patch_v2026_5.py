#!/usr/bin/env python3
import os, re
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)

# Enable R8 minify + resource shrinking + proguard rules
BG = os.path.join(ROOT, "app", "build.gradle.kts")
g = open(BG, encoding="utf-8").read()
if "isMinifyEnabled = false" in g:
    g = g.replace("isMinifyEnabled = false",
                  "isMinifyEnabled = true\n            isShrinkResources = true\n            proguardFiles(getDefaultProguardFile(\"proguard-android-optimize.txt\"), \"proguard-rules.pro\")", 1)
    open(BG, "w", encoding="utf-8").write(g)
    print("R8 minify + shrinkResources enabled")

MA = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "MainActivity.kt")
s = open(MA, encoding="utf-8").read()

# 1) add the 2D PitchView to the match screen (visual only, decorative)
if "PitchView(this, eng)" not in s:
    marker = "        matchStatusView = status\n        val voiceProblem = voiceProblemMessage()"
    repl = ("        matchStatusView = status\n"
            "        val pitch = PitchView(this, eng)\n"
            "        pitch.layoutParams = LinearLayout.LayoutParams(\n"
            "            LinearLayout.LayoutParams.MATCH_PARENT, dp(238)\n"
            "        )\n"
            "        content.addView(pitch)\n"
            "        val voiceProblem = voiceProblemMessage()")
    if marker in s:
        s = s.replace(marker, repl, 1)
        print("PitchView added to match screen")
    else:
        print("WARN match UI marker not found")

# visual status line (score/time at top) is for sighted players only
if "status.importantForAccessibility" not in s:
    old_status = "        status.text = statusText(eng)\n        content.addView(status)"
    new_status = ("        status.text = statusText(eng)\n"
                  "        status.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO\n"
                  "        content.addView(status)")
    if old_status in s:
        s = s.replace(old_status, new_status, 1)
        print("visual status line marked decorative")

# 2) speak the full refereeing crew including VAR and AVAR
old_ref = 'sayNow("حكم المباراة: ${c.referee}. الحكمان المساعدان: ${c.assistant1} و ${c.assistant2}. الحكم الرابع: ${c.fourth}")'
new_ref = 'sayNow("طاقم التحكيم: حكم الساحة ${c.referee}. مساعد أول ${c.assistant1}. مساعد ثاني ${c.assistant2}. الحكم الرابع ${c.fourth}. حكم الفار ${c.varReferee}. مساعد الفار ${c.avarReferee}")'
if old_ref in s:
    s = s.replace(old_ref, new_ref, 1)
    print("speakReferee expanded")

s = s.replace('addButton("طاقم التحكيم", "أسماء حكم المباراة والمساعدين والحكم الرابع") { speakReferee() }',
              'addButton("طاقم التحكيم", "أسماء حكم الساحة والمساعدين والحكم الرابع وحكم الفار ومساعد الفار") { speakReferee() }')

open(MA, "w", encoding="utf-8").write(s)
print("v2026.5 patch applied")
