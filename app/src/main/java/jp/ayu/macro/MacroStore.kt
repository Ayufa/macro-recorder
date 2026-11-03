package jp.ayu.macro

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** アプリ専用領域 (files/macros/ 内の JSON) にのみ保存。外部ストレージやネットワークは使わない。 */
class MacroStore(context: Context) {
    private val dir = File(context.filesDir, "macros").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("macro_prefs", Context.MODE_PRIVATE)

    // v0.11: 一覧のキャッシュ。ファイル名・サイズ・更新時刻のスタンプで検証するので、
    // 別インスタンス（Activity / サービス）が書き換えても古い一覧は返らない。
    private var cachedStamp: Int? = null
    private var cachedList: List<Macro> = emptyList()
    private var broken: List<String> = emptyList()

    /** 直近の list() で読み込めなかったファイル名（壊れている可能性の可視化用） */
    fun brokenFiles(): List<String> = broken

    private fun stampOf(files: List<File>): Int =
        files.fold(17) { acc, f -> acc * 31 + (f.name.hashCode() xor f.length().hashCode() xor f.lastModified().hashCode()) }

    fun list(): List<Macro> {
        val files = dir.listFiles { f -> f.name.endsWith(".json") }?.sortedBy { it.name } ?: emptyList()
        val stamp = stampOf(files)
        if (cachedStamp == stamp) return cachedList
        val ok = ArrayList<Macro>()
        val bad = ArrayList<String>()
        for (f in files) {
            val m = runCatching { Macro.fromJson(JSONObject(f.readText())) }.getOrNull()
            if (m != null) ok.add(m) else bad.add(f.name)
        }
        broken = bad
        cachedList = ok.sortedByDescending { it.createdAt }
        cachedStamp = stamp
        return cachedList
    }

    fun get(id: String): Macro? = File(dir, "$id.json").takeIf { it.exists() }
        ?.let { runCatching { Macro.fromJson(JSONObject(it.readText())) }.getOrNull() }

    fun save(m: Macro) {
        val tmp = File(dir, "${m.id}.json.tmp")
        tmp.writeText(m.toJson().toString())
        tmp.renameTo(File(dir, "${m.id}.json"))
        cachedStamp = null
    }

    fun delete(id: String) {
        File(dir, "$id.json").delete()
        cachedStamp = null
        if (selectedId == id) selectedId = null
    }

    /** フローティングボタンの「再生」で使うマクロ */
    var selectedId: String?
        get() = prefs.getString("selected", null)
        set(v) { prefs.edit().putString("selected", v).apply() }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()

        /** 書き出し形式（v0.11）: {"version":1,"macros":[Macro.toJson(), ...]} */
        fun exportJson(macros: List<Macro>): JSONObject = JSONObject().apply {
            put("version", 1)
            put("macros", org.json.JSONArray().apply { macros.forEach { put(it.toJson()) } })
        }

        /** 読み込み: 形式が違う・壊れている要素は読み飛ばす。読めた分だけ返す */
        fun importJson(root: JSONObject): List<Macro> {
            val arr = root.optJSONArray("macros") ?: return emptyList()
            val out = ArrayList<Macro>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                runCatching { Macro.fromJson(o) }.getOrNull()?.let { out.add(it) }
            }
            return out
        }
    }
}
