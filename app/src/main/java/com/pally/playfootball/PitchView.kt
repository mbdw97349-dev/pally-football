package com.pally.playfootball

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.sin

/** 2D pitch view for sighted players; fully described for screen readers. */
class PitchView(context: Context, private val eng: MatchEngine) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var running = false
    private var lastDescTick = 0L

    private val userBase = arrayOf(
        0.055f to 0.50f,
        0.20f to 0.20f, 0.20f to 0.40f, 0.20f to 0.60f, 0.20f to 0.80f,
        0.36f to 0.30f, 0.36f to 0.50f, 0.36f to 0.70f,
        0.56f to 0.22f, 0.60f to 0.50f, 0.56f to 0.78f
    )

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            phase += 0.045f
            invalidate()
            val now = System.currentTimeMillis()
            if (now - lastDescTick > 600L) {
                lastDescTick = now
                contentDescription = describe()
            }
            postOnAnimation(this)
        }
    }

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = describe()
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (dp(238f)).toInt())
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        postOnAnimation(ticker)
    }

    override fun onDetachedFromWindow() {
        running = false
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    private fun describe(): String {
        val user = eng.userTeam.name
        val opp = eng.opponentTeam.name
        val team = if (eng.userPossession) user else opp
        val sp = eng.pendingSetPiece
        val extra = when (sp) {
            SetPiece.THROW_IN -> " رم ية تماس"
            SetPiece.CORNER -> " ركلة ركنية"
            SetPiece.FREE_KICK -> " ركلة حرة"
            SetPiece.GOAL_KICK -> " ركلة مرمى"
            SetPiece.PENALTY -> " ركلة جزاء"
            null -> ""
        }
        return "ملعب المباراة. $user ${eng.userScore} مقابل ${eng.aiScore} $opp. الدقيقة ${eng.minute}. " +
            "الكرة مع $team في ${eng.zone.label}.$extra"
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val boardH = dp(36f)

        // scoreboard
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(12, 26, 44)
        canvas.drawRoundRect(RectF(dp(4f), dp(2f), w - dp(4f), boardH + dp(2f)), dp(7f), dp(7f), paint)
        textPaint.style = Paint.Style.FILL
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE
        textPaint.textSize = dp(14f)
        textPaint.isFakeBoldText = true
        val cx = w / 2f
        val cy = boardH / 2f + dp(3f)
        val score = "${eng.userScore} - ${eng.aiScore}"
        canvas.drawText(score, cx, cy + dp(5f), textPaint)
        textPaint.textSize = dp(12f)
        val userW = textPaint.measureText(eng.userTeam.name)
        val oppW = textPaint.measureText(eng.opponentTeam.name)
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(eng.userTeam.name, dp(14f), cy + dp(4f), textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(eng.opponentTeam.name, w - dp(14f), cy + dp(4f), textPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = dp(10f)
        textPaint.color = Color.rgb(255, 214, 90)
        val half = when (eng.half) { 1 -> "الشوط الأول"; 2 -> "الشوط الثاني"; else -> "وقت إضافي" }
        canvas.drawText("د ${eng.minute}  •  $half", cx, cy + dp(17f), textPaint)

        // pitch area
        val top = boardH + dp(10f)
        val bottom = h - dp(8f)
        val goalDepth = dp(10f)
        val left = dp(18f) + goalDepth
        val right = w - dp(18f) - goalDepth
        val pitch = RectF(left, top, right, bottom)
        val pw = pitch.width()
        val ph = pitch.height()

        paint.style = Paint.Style.FILL
        val stripes = 10
        for (i in 0 until stripes) {
            paint.color = if (i % 2 == 0) Color.rgb(46, 139, 62) else Color.rgb(56, 155, 72)
            canvas.drawRect(pitch.left + pw * i / stripes, pitch.top, pitch.left + pw * (i + 1) / stripes, pitch.bottom, paint)
        }

        paint.style = Paint.Style.STROKE
        paint.color = Color.rgb(240, 250, 240)
        paint.strokeWidth = dp(1.6f)
        canvas.drawRect(pitch, paint)
        canvas.drawLine(pitch.centerX(), pitch.top, pitch.centerX(), pitch.bottom, paint)
        canvas.drawCircle(pitch.centerX(), pitch.centerY(), ph * 0.13f, paint)
        canvas.drawCircle(pitch.centerX(), pitch.centerY(), dp(2.2f), paint)
        val boxW = pw * 0.145f
        val boxH = ph * 0.55f
        val sixW = pw * 0.055f
        val sixH = ph * 0.26f
        canvas.drawRect(pitch.left, pitch.centerY() - boxH / 2f, pitch.left + boxW, pitch.centerY() + boxH / 2f, paint)
        canvas.drawRect(pitch.right - boxW, pitch.centerY() - boxH / 2f, pitch.right, pitch.centerY() + boxH / 2f, paint)
        canvas.drawRect(pitch.left, pitch.centerY() - sixH / 2f, pitch.left + sixW, pitch.centerY() + sixH / 2f, paint)
        canvas.drawRect(pitch.right - sixW, pitch.centerY() - sixH / 2f, pitch.right, pitch.centerY() + sixH / 2f, paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(pitch.left + boxW * 0.72f, pitch.centerY(), dp(1.8f), paint)
        canvas.drawCircle(pitch.right - boxW * 0.72f, pitch.centerY(), dp(1.8f), paint)

        // goals
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2f)
        paint.color = Color.rgb(235, 235, 235)
        val gTop = pitch.centerY() - ph * 0.12f
        val gBot = pitch.centerY() + ph * 0.12f
        canvas.drawRect(pitch.left - goalDepth, gTop, pitch.left, gBot, paint)
        canvas.drawRect(pitch.right, gTop, pitch.right + goalDepth, gBot, paint)

        // ball position
        val dir = if (eng.userPossession) 1f else -1f
        val zonePush = when (eng.zone) {
            Zone.DEFENSE -> -0.22f
            Zone.MIDFIELD -> 0f
            Zone.ATTACK -> 0.28f
        }
        var bx = (0.5f + zonePush * dir).coerceIn(0.12f, 0.88f)
        var by = 0.5f + 0.16f * sin(phase * 0.85f)
        when (eng.pendingSetPiece) {
            SetPiece.CORNER -> { bx = if (dir > 0) 0.96f else 0.04f; by = if (sin(phase) >= 0) 0.03f else 0.97f }
            SetPiece.PENALTY -> { bx = if (dir > 0) 0.88f else 0.12f; by = 0.5f }
            SetPiece.GOAL_KICK -> { bx = if (dir > 0) 0.06f else 0.94f; by = 0.5f }
            SetPiece.THROW_IN -> { by = if (sin(phase * 0.5f) >= 0) 0.02f else 0.98f }
            else -> { }
        }

        // players
        val playerR = dp(5.2f)
        for (i in 0 until 11) {
            val (ux, uy) = userBase[i]
            val wobX = sin(phase * 0.9f + i * 0.7f) * 0.012f
            val wobY = sin(phase * 1.1f + i * 1.3f) * 0.018f
            val shiftX = (bx - 0.5f) * (if (i == 0) 0.12f else 0.55f)
            val px = (ux + shiftX + wobX).coerceIn(0.025f, 0.975f)
            val py = (uy + wobY).coerceIn(0.05f, 0.95f)
            drawPlayer(canvas, pitch, px, py, playerR, Color.rgb(40, 120, 255), i == 0)

            val ox = 1f - ux
            val oshift = (bx - 0.5f) * (if (i == 0) 0.12f else 0.55f)
            val opx = (ox + oshift - wobX * 0.8f).coerceIn(0.025f, 0.975f)
            val opy = (1f - uy + wobY * 0.8f).coerceIn(0.05f, 0.95f)
            drawPlayer(canvas, pitch, opx, opy, playerR, Color.rgb(235, 64, 52), i == 0)
        }

        // ball
        val ballX = pitch.left + bx * pw
        val ballY = pitch.top + by * ph
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawCircle(ballX, ballY, dp(3.4f), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1f)
        paint.color = Color.rgb(25, 25, 25)
        canvas.drawCircle(ballX, ballY, dp(3.4f), paint)
        canvas.drawCircle(ballX, ballY, dp(1.3f), paint)
    }

    private fun drawPlayer(canvas: Canvas, pitch: RectF, nx: Float, ny: Float, r: Float, color: Int, keeper: Boolean) {
        val cx = pitch.left + nx * pitch.width()
        val cy = pitch.top + ny * pitch.height()
        paint.style = Paint.Style.FILL
        paint.color = if (keeper) Color.rgb(255, 196, 40) else color
        canvas.drawCircle(cx, cy, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1.2f)
        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, r, paint)
    }
}
