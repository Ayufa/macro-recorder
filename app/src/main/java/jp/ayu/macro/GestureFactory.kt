package jp.ayu.macro

import android.accessibilityservice.GestureDescription
import android.graphics.Path

/**
 * 記録のパススルーで自分が注入したジェスチャーの「反響」かどうかを判定する（純粋関数）。
 * v0.11: パススルー中もキャプチャを止めない（取りこぼし対策）ため、注入したイベントが
 * CaptureView に戻ってきたら、開始点と時刻の一致で見分けて記録から除外する。
 * 利用者の本物のタッチが注入の開始点と偶然重なった場合はそのタッチを取りこぼす（既知の割り切り）。
 */
object InjectionMatcher {
    fun isInjected(
        expectedStarts: List<Pair<Float, Float>>,
        windowStartMs: Long,
        windowEndMs: Long,
        downTimeMs: Long,
        x: Float,
        y: Float,
        tolerancePx: Float = 24f,
    ): Boolean {
        if (downTimeMs < windowStartMs || downTimeMs > windowEndMs) return false
        val tol2 = tolerancePx * tolerancePx
        return expectedStarts.any { (ex, ey) ->
            val dx = x - ex; val dy = y - ey
            dx * dx + dy * dy <= tol2
        }
    }
}

object GestureFactory {
    /** 記録したステップを GestureDescription に変換。speed で時間を短縮/延長、画面サイズ差は比例変換。 */
    fun build(step: Step, speed: Float, recW: Int, recH: Int, curW: Int, curH: Int): GestureDescription? {
        val maxStrokes = GestureDescription.getMaxStrokeCount()
        val maxDuration = GestureDescription.getMaxGestureDuration()
        val builder = GestureDescription.Builder()
        var count = 0
        for (s in step.strokes) {
            if (count >= maxStrokes || s.points.isEmpty()) continue
            val path = Path()
            s.points.forEachIndexed { i, p ->
                val (x, y) = ReplayMath.scalePoint(p.x, p.y, recW, recH, curW, curH)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val start = ReplayMath.scaleTime(s.startOffsetMs, speed).coerceIn(0L, maxDuration - 1)
            val dur = ReplayMath.scaleTime(s.durationMs, speed).coerceIn(1L, maxDuration - start)
            builder.addStroke(GestureDescription.StrokeDescription(path, start, dur))
            count++
        }
        return if (count == 0) null else builder.build()
    }
}
