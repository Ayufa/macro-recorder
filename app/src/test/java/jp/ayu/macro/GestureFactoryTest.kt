package jp.ayu.macro

import android.accessibilityservice.GestureDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** v0.11: GestureFactory の上限処理と InjectionMatcher の判定 */
@RunWith(RobolectricTestRunner::class)
class GestureFactoryTest {

    private fun stroke(start: Long, dur: Long, x: Float = 10f, y: Float = 10f) =
        Stroke(start, listOf(TouchPoint(x, y, 0), TouchPoint(x + 5, y + 5, dur)))

    @Test @Config(sdk = [35])
    fun emptyStepBuildsNull() {
        assertNull(GestureFactory.build(Step(0, emptyList()), 1f, 100, 100, 100, 100))
        assertNull(GestureFactory.build(Step(0, listOf(Stroke(0, emptyList()))), 1f, 100, 100, 100, 100))
    }

    @Test @Config(sdk = [35])
    fun strokeCountIsCapped() {
        val max = GestureDescription.getMaxStrokeCount()
        val step = Step(0, (0 until max + 3).map { stroke(it * 10L, 50) })
        val g = GestureFactory.build(step, 1f, 100, 100, 100, 100)!!
        assertEquals(max, g.strokeCount)
    }

    @Test @Config(sdk = [35])
    fun durationIsCapped() {
        val maxDur = GestureDescription.getMaxGestureDuration()
        val step = Step(0, listOf(stroke(0, maxDur * 3)))
        val g = GestureFactory.build(step, 1f, 100, 100, 100, 100)!!
        val s = g.getStroke(0)
        assertTrue("start+duration within max", s.startTime + s.duration <= maxDur)
        assertTrue("duration positive", s.duration >= 1)
    }

    @Test
    fun injectionMatcher() {
        val starts = listOf(100f to 200f, 300f to 400f)
        // 窓の中・開始点の近く → 反響
        assertTrue(InjectionMatcher.isInjected(starts, 1000, 3000, 1500, 105f, 195f))
        // 時刻が窓の外
        assertFalse(InjectionMatcher.isInjected(starts, 1000, 3000, 500, 100f, 200f))
        assertFalse(InjectionMatcher.isInjected(starts, 1000, 3000, 3500, 100f, 200f))
        // 場所が遠い（本物の別タッチ）
        assertFalse(InjectionMatcher.isInjected(starts, 1000, 3000, 1500, 600f, 600f))
        // 2本目の開始点でも一致する
        assertTrue(InjectionMatcher.isInjected(starts, 1000, 3000, 2000, 300f, 400f))
    }
}
