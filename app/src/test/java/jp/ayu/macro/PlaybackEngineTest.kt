package jp.ayu.macro

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Point
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** v0.11: PlaybackEngine の絶対時刻スケジューリングと世代管理 */
@RunWith(RobolectricTestRunner::class)
class PlaybackEngineTest {

    private class Harness {
        val dispatched = ArrayList<Long>()
        val callbacks = ArrayList<AccessibilityService.GestureResultCallback>()
        var finishedWith: Int? = null
        var failed = false
        var progress = 0
        val engine = PlaybackEngine(
            handler = Handler(Looper.getMainLooper()),
            dispatch = { _, cb ->
                dispatched.add(SystemClock.uptimeMillis())
                callbacks.add(cb)
                true
            },
            screenSize = { Point(100, 200) },
            listener = object : PlaybackEngine.Listener {
                override fun onProgress() { progress++ }
                override fun onFinished(cancelledCount: Int) { finishedWith = cancelledCount }
                override fun onDispatchFailed() { failed = true }
            },
        )

        fun completeLast() = callbacks.last().onCompleted(null)
        fun advance(ms: Long) { shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS) }
    }

    private fun macro(delays: List<Long>, dur: Long = 200, repeat: Int = 1) = Macro(
        id = "t", name = "t", createdAt = 0, screenWidth = 100, screenHeight = 200,
        steps = delays.map { d ->
            Step(d, listOf(Stroke(0, listOf(TouchPoint(10f, 10f, 0), TouchPoint(11f, 11f, dur)))))
        },
        repeatCount = repeat, loopIntervalMs = 1000, speed = 1f,
    )

    @Test @Config(sdk = [35])
    fun stepsFireAtRecordedDelays() {
        val h = Harness()
        val t0 = SystemClock.uptimeMillis()
        h.engine.play(macro(listOf(1000, 500)))
        h.advance(999)
        assertEquals(0, h.dispatched.size)
        h.advance(1)
        assertEquals(1, h.dispatched.size)
        assertEquals(t0 + 1000, h.dispatched[0])
        h.completeLast()
        // 次は「前ステップの予定終了 (1000+200) + delay 500」= 1700
        h.advance(699)
        assertEquals(1, h.dispatched.size)
        h.advance(1)
        assertEquals(2, h.dispatched.size)
        assertEquals(t0 + 1700, h.dispatched[1])
        h.completeLast()
        assertEquals(0, h.finishedWith)
    }

    @Test @Config(sdk = [35])
    fun slowCompletionDoesNotAccumulateDrift() {
        val h = Harness()
        val t0 = SystemClock.uptimeMillis()
        h.engine.play(macro(listOf(1000, 500)))
        h.advance(1000)
        assertEquals(1, h.dispatched.size)
        // 完了コールバックが 300ms 遅れても、次の開始予定 (1700) は動かない
        h.advance(300)
        h.completeLast()
        h.advance(399)
        assertEquals(1, h.dispatched.size)
        h.advance(1)
        assertEquals(2, h.dispatched.size)
        assertEquals(t0 + 1700, h.dispatched[1])
    }

    @Test @Config(sdk = [35])
    fun stopPreventsFurtherSteps() {
        val h = Harness()
        h.engine.play(macro(listOf(100, 100)))
        h.advance(100)
        assertEquals(1, h.dispatched.size)
        h.engine.stop()
        h.completeLast() // 止めた後の完了コールバックは無効
        h.advance(10_000)
        assertEquals(1, h.dispatched.size)
        assertEquals(null, h.finishedWith)
    }

    @Test @Config(sdk = [35])
    fun repeatLoopsThenFinishes() {
        val h = Harness()
        h.engine.play(macro(listOf(100), repeat = 2))
        h.advance(100)
        assertEquals(1, h.dispatched.size)
        h.completeLast()
        // 2周目の開始予定 = 予定終了 (100+200) + ループ間隔 1000 + delay 100 = 開始から 1400
        h.advance(1099)
        assertEquals(1, h.dispatched.size)
        h.advance(201)
        assertTrue(h.dispatched.size >= 2)
        h.completeLast()
        assertEquals(0, h.finishedWith)
    }

    @Test @Config(sdk = [35])
    fun cancelledStepsAreCounted() {
        val h = Harness()
        h.engine.play(macro(listOf(100, 100)))
        h.advance(100)
        h.callbacks.last().onCancelled(null)
        h.advance(10_000)
        // 2ステップ目も進み、最後に中断件数 1 で終わる
        if (h.callbacks.size >= 2) h.callbacks.last().onCompleted(null)
        assertEquals(1, h.finishedWith)
    }
}
