package jp.ayu.macro

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** v0.11: CaptureView のタッチ解析（単指・複数指・注入の反響の除外） */
@RunWith(RobolectricTestRunner::class)
class CaptureViewTest {

    private class Recorder {
        val calls = ArrayList<List<Stroke>>()
        val view = CaptureView(RuntimeEnvironment.getApplication()) { _, _, strokes -> calls.add(strokes) }
    }

    private fun ev(down: Long, time: Long, action: Int, x: Float, y: Float): MotionEvent =
        MotionEvent.obtain(down, time, action, x, y, 0)

    private fun multi(down: Long, time: Long, action: Int, points: List<Pair<Float, Float>>): MotionEvent {
        val props = points.mapIndexed { i, _ ->
            MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER }
        }.toTypedArray()
        val coords = points.map { (x, y) ->
            MotionEvent.PointerCoords().apply { this.x = x; this.y = y }
        }.toTypedArray()
        return MotionEvent.obtain(down, time, action, points.size, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
    }

    @Test @Config(sdk = [35])
    fun singleTapIsCaptured() {
        val r = Recorder()
        r.view.dispatchTouchEvent(ev(1000, 1000, MotionEvent.ACTION_DOWN, 100f, 200f))
        r.view.dispatchTouchEvent(ev(1000, 1100, MotionEvent.ACTION_UP, 100f, 200f))
        assertEquals(1, r.calls.size)
        assertEquals(1, r.calls[0].size)
        assertTrue(r.calls[0][0].points.size >= 2)
        assertEquals(100f, r.calls[0][0].points.first().x)
    }

    @Test @Config(sdk = [35])
    fun injectedEchoIsIgnored() {
        val r = Recorder()
        r.view.injectionProbe = { _, x, y -> x == 100f && y == 200f }
        r.view.dispatchTouchEvent(ev(1000, 1000, MotionEvent.ACTION_DOWN, 100f, 200f))
        r.view.dispatchTouchEvent(ev(1000, 1100, MotionEvent.ACTION_UP, 100f, 200f))
        assertEquals(0, r.calls.size)
        // 反響の後は普通のタッチを記録できる
        r.view.injectionProbe = null
        r.view.dispatchTouchEvent(ev(2000, 2000, MotionEvent.ACTION_DOWN, 50f, 60f))
        r.view.dispatchTouchEvent(ev(2000, 2100, MotionEvent.ACTION_UP, 50f, 60f))
        assertEquals(1, r.calls.size)
    }

    @Test @Config(sdk = [35])
    fun realTouchDuringInjectionIsCaptured() {
        val r = Recorder()
        // 注入の開始点 (100,200) と違う場所のタッチは本物として記録する
        r.view.injectionProbe = { _, x, y -> x == 100f && y == 200f }
        r.view.dispatchTouchEvent(ev(1000, 1000, MotionEvent.ACTION_DOWN, 500f, 600f))
        r.view.dispatchTouchEvent(ev(1000, 1100, MotionEvent.ACTION_UP, 500f, 600f))
        assertEquals(1, r.calls.size)
    }

    @Test @Config(sdk = [35])
    fun twoFingerGestureIsCaptured() {
        val r = Recorder()
        val down = MotionEvent.ACTION_DOWN
        val pDown = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        val pUp = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        r.view.dispatchTouchEvent(multi(1000, 1000, down, listOf(100f to 100f)))
        r.view.dispatchTouchEvent(multi(1000, 1050, pDown, listOf(100f to 100f, 300f to 300f)))
        r.view.dispatchTouchEvent(multi(1000, 1200, pUp, listOf(100f to 100f, 300f to 300f)))
        r.view.dispatchTouchEvent(ev(1000, 1250, MotionEvent.ACTION_UP, 100f, 100f))
        assertEquals(1, r.calls.size)
        assertEquals(2, r.calls[0].size)
    }
}
