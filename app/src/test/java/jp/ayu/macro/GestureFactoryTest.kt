package jp.ayu.macro

import android.accessibilityservice.GestureDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** GestureFactory の上限処理 */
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
}
