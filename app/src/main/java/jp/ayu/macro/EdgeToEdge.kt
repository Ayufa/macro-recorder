package jp.ayu.macro

import android.os.Build
import android.view.View
import android.view.Window

/**
 * v0.12: Edge-to-Edge を全 API で有効にする。
 *
 * 参考: Miyayu さん（@miyayu_jp）の資料「Edge-to-Edge とは？ 背景は端まで、重要なUIは安全な位置へ」。
 * 背景は画面の端まで描き、操作 UI や文字は WindowInsets の安全な領域に置く、という原則に合わせる。
 *
 * 従来はテーマでシステムバーを透明にしていただけだったので、Android 15+（端まで描画が強制される）
 * 以外では内容がバーの領域をよけて配置され、端まで使えていなかった。
 * - API 30+: Window.setDecorFitsSystemWindows(false)
 * - API 26〜29: レイアウト系の systemUiVisibility フラグ（バーの下までレイアウトする）
 * 呼び出し側はインセットを受けて、重要な UI の余白を自分で確保すること。
 */
internal object EdgeToEdge {
    fun apply(window: Window) {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            val decor = window.decorView
            decor.systemUiVisibility = decor.systemUiVisibility or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        }
    }
}
