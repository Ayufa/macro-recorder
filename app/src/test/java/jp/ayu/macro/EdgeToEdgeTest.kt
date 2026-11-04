package jp.ayu.macro

import android.app.Activity
import android.view.View
import android.view.Window
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** v0.12: Edge-to-Edge が全 API で有効になること（背景は端まで、余白はインセット側で確保する前提） */
@RunWith(RobolectricTestRunner::class)
class EdgeToEdgeTest {

    @Test @Config(sdk = [35])
    fun api30PlusDisablesDecorFits() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val field = runCatching {
            Window::class.java.getDeclaredField("mDecorFitsSystemWindows").apply { isAccessible = true }
        }.getOrNull()
        assumeTrue("framework field available", field != null)
        assertTrue(field!!.getBoolean(activity.window))
        EdgeToEdge.apply(activity.window)
        assertEquals(false, field.getBoolean(activity.window))
    }

    @Test @Config(sdk = [29])
    fun api29SetsLayoutFlags() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        EdgeToEdge.apply(activity.window)
        val vis = activity.window.decorView.systemUiVisibility
        assertTrue(vis and View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN != 0)
        assertTrue(vis and View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION != 0)
        assertTrue(vis and View.SYSTEM_UI_FLAG_LAYOUT_STABLE != 0)
    }
}
