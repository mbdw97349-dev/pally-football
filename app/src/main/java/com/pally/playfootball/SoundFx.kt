package com.pally.playfootball

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper

class SoundFx(private val context: Context) {

    private var pool: SoundPool? = null
    private var calm: MediaPlayer? = null
    private var excited: MediaPlayer? = null
    private var music: MediaPlayer? = null
    private var kickId = 0
    private var whistleId = 0
    private var roarId = 0
    private var oohId = 0
    private var booId = 0
    var sfxEnabled: Boolean = true
    var musicEnabled: Boolean = true
        set(value) {
            field = value
            if (value) {
                if (musicWanted && !matchActive) startMusic()
            } else {
                try {
                    music?.let { if (it.isPlaying) it.pause() }
                } catch (e: Exception) {
                }
            }
        }
    private var intensity = 0.3f
    private var ducked = false
    private var matchActive = false
    private var musicWanted = false
    private val handler = Handler(Looper.getMainLooper())
    private var curCalm = 0f
    private var curExc = 0f
    private var curMusic = 0f
    private var ramping = false
    private val rampRunnable = object : Runnable {
        override fun run() {
            if (!ramping) return
            val tCalm = targetCalm()
            val tExc = targetExc()
            val tMusic = targetMusic()
            curCalm = step(curCalm, tCalm)
            curExc = step(curExc, tExc)
            curMusic = step(curMusic, tMusic)
            try { calm?.setVolume(curCalm, curCalm) } catch (e: Exception) {}
            try { excited?.setVolume(curExc, curExc) } catch (e: Exception) {}
            try { music?.setVolume(curMusic, curMusic) } catch (e: Exception) {}
            if (curCalm != tCalm || curExc != tExc || curMusic != tMusic) {
                handler.postDelayed(this, 50L)
            } else {
                ramping = false
            }
        }
    }

    private fun step(cur: Float, target: Float): Float {
        val diff = target - cur
        return when {
            kotlin.math.abs(diff) < 0.004f -> target
            diff > 0f -> cur + minOf(0.055f, diff)
            else -> cur - minOf(0.055f, -diff)
        }
    }

    fun init() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val p = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build()
        pool = p
        kickId = p.load(context, R.raw.kick, 1)
        whistleId = p.load(context, R.raw.whistle, 1)
        roarId = p.load(context, R.raw.roar, 1)
        oohId = p.load(context, R.raw.ooh, 1)
        booId = p.load(context, R.raw.boo, 1)
    }

    fun playCue(cue: SoundCue) {
        when (cue) {
            SoundCue.KICK -> play(kickId, 0.85f)
            SoundCue.WHISTLE -> play(whistleId, 0.9f)
            SoundCue.ROAR -> play(roarId, 0.86f)
            SoundCue.OOH -> play(oohId, 0.6f)
            SoundCue.BOO -> play(booId, 0.55f)
            SoundCue.NONE -> { }
        }
    }

    private fun play(id: Int, vol: Float) {
        if (!sfxEnabled || id == 0) return
        try {
            pool?.play(id, vol, vol, 1, 0, 1.0f)
        } catch (e: Exception) {
        }
    }

    private fun ensurePlayers() {
        if (calm == null) {
            try {
                val mp = MediaPlayer.create(context, R.raw.crowd_loop)
                if (mp != null) {
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    calm = mp
                }
            } catch (e: Exception) {
                calm = null
            }
        }
        if (excited == null) {
            try {
                val mp = MediaPlayer.create(context, R.raw.crowd_excited)
                if (mp != null) {
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    excited = mp
                }
            } catch (e: Exception) {
                excited = null
            }
        }
    }

    fun startMusic() {
        musicWanted = true
        if (!musicEnabled || matchActive) return
        try {
            if (music == null) {
                val mp = MediaPlayer.create(context, R.raw.music_loop)
                if (mp != null) {
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    music = mp
                }
            }
            val mp2 = music
            if (mp2 != null && !mp2.isPlaying) mp2.start()
            ramp()
        } catch (e: Exception) {
        }
    }

    fun stopMusic() {
        musicWanted = false
        try {
            music?.let { if (it.isPlaying) it.pause() }
        } catch (e: Exception) {
        }
        curMusic = 0f
        try { music?.setVolume(0f, 0f) } catch (e: Exception) {}
    }

    fun startMatchAmbience() {
        matchActive = true
        try {
            music?.let { if (it.isPlaying) it.pause() }
        } catch (e: Exception) {
        }
        curMusic = 0f
        if (!sfxEnabled) return
        ensurePlayers()
        try {
            calm?.let { if (!it.isPlaying) { it.setVolume(0f, 0f); it.start() } }
        } catch (e: Exception) {
        }
        try {
            excited?.let { if (!it.isPlaying) { it.setVolume(0f, 0f); it.start() } }
        } catch (e: Exception) {
        }
        ramp()
    }

    fun stopMatchAmbience() {
        matchActive = false
        ramping = false
        handler.removeCallbacks(rampRunnable)
        try {
            calm?.let { if (it.isPlaying) it.pause() }
        } catch (e: Exception) {
        }
        try {
            excited?.let { if (it.isPlaying) it.pause() }
        } catch (e: Exception) {
        }
        curCalm = 0f
        curExc = 0f
        try { calm?.setVolume(0f, 0f) } catch (e: Exception) {}
        try { excited?.setVolume(0f, 0f) } catch (e: Exception) {}
        if (musicWanted && musicEnabled) startMusic()
    }

    fun setIntensity(value: Float) {
        intensity = value.coerceIn(0f, 1f)
        ramp()
    }

    fun setDucked(value: Boolean) {
        ducked = value
        ramp()
    }

    private fun targetCalm(): Float {
        val duck = if (ducked) 0.30f else 1.0f
        val on = sfxEnabled && matchActive
        return if (on) (0.46f - 0.22f * intensity) * duck else 0f
    }

    private fun targetExc(): Float {
        val duck = if (ducked) 0.30f else 1.0f
        val on = sfxEnabled && matchActive
        return if (on) (((intensity - 0.40f).coerceAtLeast(0f) / 0.60f) * 0.62f * duck) else 0f
    }

    private fun targetMusic(): Float {
        val on = musicEnabled && musicWanted && !matchActive
        return if (on) (if (ducked) 0.06f else 0.26f) else 0f
    }

    private fun ramp() {
        if (ramping) return
        if (!matchActive && targetMusic() == 0f) {
            applyInstant()
            return
        }
        ramping = true
        handler.removeCallbacks(rampRunnable)
        handler.post(rampRunnable)
    }

    private fun applyInstant() {
        curCalm = targetCalm()
        curExc = targetExc()
        curMusic = targetMusic()
        try { calm?.setVolume(curCalm, curCalm) } catch (e: Exception) {}
        try { excited?.setVolume(curExc, curExc) } catch (e: Exception) {}
        try { music?.setVolume(curMusic, curMusic) } catch (e: Exception) {}
    }

    fun release() {
        ramping = false
        handler.removeCallbacks(rampRunnable)
        try {
            calm?.release()
        } catch (e: Exception) {
        }
        calm = null
        try {
            excited?.release()
        } catch (e: Exception) {
        }
        excited = null
        try {
            music?.release()
        } catch (e: Exception) {
        }
        music = null
        try {
            pool?.release()
        } catch (e: Exception) {
        }
        pool = null
    }
}
