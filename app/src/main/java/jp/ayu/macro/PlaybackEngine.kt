package jp.ayu.macro

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Point
import android.os.Handler
import android.os.SystemClock

/**
 * 再生エンジン（v0.11: MacroAccessibilityService から分離）。
 *
 * v0.11: 絶対時刻スケジューリング。前ステップの「予定終了時刻」を基準に
 * 次ステップの開始予定を決めるため、ディスパッチの完了コールバックが遅れても
 * 遅れが累積しない（実開始が予定より遅れたステップだけ、その分を基準にし直す）。
 * 世代トークンで古い予約・コールバックを無効化する（従来どおり）。
 *
 * dispatch はサービスの dispatchGesture を渡す。テストでは差し替えられる。
 */
class PlaybackEngine(
    private val handler: Handler,
    private val dispatch: (GestureDescription, AccessibilityService.GestureResultCallback) -> Boolean,
    private val screenSize: () -> Point,
    private val clock: () -> Long = { SystemClock.uptimeMillis() },
    private val listener: Listener,
) {
    interface Listener {
        /** 進み具合が変わった（ステップ完了・ループ境界） */
        fun onProgress()
        /** 最後まで再生し終わった。中断されたジェスチャーの件数つき */
        fun onFinished(cancelledCount: Int)
        /** dispatchGesture が false を返した */
        fun onDispatchFailed()
    }

    var playing: Macro? = null
        private set
    var loopIndex = 0
        private set
    var stepIndex = 0
        private set
    var cancelledCount = 0
        private set
    val isPlaying: Boolean get() = playing != null

    private var token = 0
    /** 前ステップの予定終了時刻（uptime）。絶対スケジュールの基準 */
    private var prevEndUptime = 0L

    /** steps が空でないマクロを再生する。再生中なら止めてから始める */
    fun play(macro: Macro, initialDelayMs: Long = 0L) {
        stop()
        if (macro.steps.isEmpty()) return
        playing = macro
        loopIndex = 0
        stepIndex = 0
        cancelledCount = 0
        val t = ++token
        prevEndUptime = clock() + initialDelayMs
        scheduleStep(t)
    }

    fun stop() {
        token++
        playing = null
    }

    private fun scheduleStep(t: Int) {
        if (t != token) return
        val m = playing ?: return
        if (stepIndex >= m.steps.size) {
            loopIndex++
            if (m.repeatCount in 1..loopIndex) {
                val c = cancelledCount
                stop()
                listener.onFinished(c)
                return
            }
            stepIndex = 0
            prevEndUptime += ReplayMath.scaleTime(m.loopIntervalMs, m.speed)
            listener.onProgress()
            scheduleStep(t)
            return
        }
        val step = m.steps[stepIndex]
        val startAt = prevEndUptime + ReplayMath.scaleTime(step.delayMs, m.speed)
        val wait = (startAt - clock()).coerceAtLeast(0L)
        handler.postDelayed({
            if (t != token || playing == null) return@postDelayed
            val s = screenSize()
            val g = GestureFactory.build(step, m.speed, m.screenWidth, m.screenHeight, s.x, s.y)
            if (g == null) {
                prevEndUptime = maxOf(startAt, clock())
                stepIndex++
                listener.onProgress()
                scheduleStep(t)
                return@postDelayed
            }
            // 予定終了 = 開始予定 + 再生時間。実開始が遅れたら実開始を基準にする
            val base = maxOf(startAt, clock())
            prevEndUptime = base + ReplayMath.scaleTime(step.totalDurationMs, m.speed)
            val ok = dispatch(g, object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (t != token) return
                    stepIndex++
                    listener.onProgress()
                    scheduleStep(t)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (t != token) return
                    // 画面に触れた等で中断された場合も、次の操作へ進む
                    cancelledCount++
                    stepIndex++
                    listener.onProgress()
                    scheduleStep(t)
                }
            })
            if (!ok) {
                stop()
                listener.onDispatchFailed()
            }
        }, wait)
    }
}
