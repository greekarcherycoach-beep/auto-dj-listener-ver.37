package com.djape1.player

import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/** «My likes»: η λίστα με τα τραγούδια που σου άρεσαν. Αφαίρεση, προσθήκη στο party, καθαρισμός. */
class LikesActivity : AppCompatActivity() {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var p: Palette
    private lateinit var inv: Invite
    private lateinit var list: LinearLayout
    private lateinit var sub: TextView
    private lateinit var actions: LinearLayout
    private var items: JSONArray = JSONArray()
    private var alive = true

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun dpi(v: Float): Int = dp(v).toInt()
    private fun shape(fill: Int, r: Float, stroke: Int = 0) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(r); if (stroke != 0) setStroke(dpi(1.5f), stroke) }
    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply { this.text = text; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD }
    private fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT) = LinearLayout.LayoutParams(w, h)
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    private fun btn(text: String, primary: Boolean = false, fn: () -> Unit) = tv(text, 14f, if (primary) p.accentFg else p.fg, true).apply {
        gravity = Gravity.CENTER; setPadding(dpi(12f), dpi(10f), dpi(12f), dpi(10f))
        background = if (primary) shape(p.accent, 12f) else shape(p.field, 12f, p.line); setOnClickListener { fn() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = Prefs.invite(this)
        if (i == null) { finish(); return }
        inv = i
        val dark = Prefs.dark(this)
        p = Mood.palette(intent.getStringExtra("mood") ?: "ape1", dark)
        window.statusBarColor = p.page; window.navigationBarColor = p.page
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(p.page); fitsSystemWindows = true }
        try { WindowInsetsControllerCompat(window, root).isAppearanceLightStatusBars = !dark } catch (e: Exception) { }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dpi(8f), dpi(8f), dpi(16f), dpi(4f)) }
        head.addView(tv("←", 24f, p.fg, true).apply { gravity = Gravity.CENTER; setPadding(dpi(12f), dpi(4f), dpi(12f), dpi(4f)); contentDescription = "Back"; setOnClickListener { finish() } })
        head.addView(tv("♥ My likes", 20f, p.fg, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(head)
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dpi(16f), dpi(4f), dpi(16f), dpi(24f)) }
        sub = tv("", 13.5f, p.sub)
        col.addView(sub)
        actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dpi(10f), 0, dpi(6f)) }
        col.addView(actions, lp())
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(list, lp())
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        sub.text = "Loading…"
    }

    override fun onResume() { super.onResume(); alive = true; load() }
    override fun onPause() { super.onPause(); alive = false }
    override fun onDestroy() { super.onDestroy(); alive = false; io.shutdownNow() }

    private fun load() {
        io.execute {
            try { val j = LikesApi.list(inv); main.post { if (alive) { items = j.optJSONArray("items") ?: JSONArray(); draw(j.optInt("max", 500)) } } }
            catch (e: Exception) { main.post { if (alive) sub.text = e.message ?: "Could not reach the station." } }
        }
    }

    private fun addToParty(ids: List<String>) {
        if (ids.isEmpty()) return
        io.execute {
            try {
                var added = 0
                for (c in ids.chunked(50)) { val r = PartyApi.act(inv, "add", JSONObject().put("ids", JSONArray(c))); added += r.optInt("added", c.size) }
                main.post { toast("$added song(s) added to your party") }
            } catch (e: Exception) { main.post { toast(e.message ?: "Join or start a party first (Party zone).") } }
        }
    }

    private fun draw(max: Int) {
        list.removeAllViews(); actions.removeAllViews()
        val n = items.length()
        sub.text = if (n == 0) "Nothing here yet.\nTap the ♡ next to the song title while something is playing." else "$n of $max songs, newest first. Your list is kept on the station, so it survives reinstalling the app."
        if (n == 0) return
        val ids = (0 until n).map { items.getJSONObject(it) }.filter { !it.optBoolean("missing") }.map { it.optString("id") }
        actions.addView(btn("Add all to party", true) { addToParty(ids) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dpi(6f) })
        actions.addView(btn("Clear all") {
            AlertDialog.Builder(this).setMessage("Remove all $n liked songs?").setPositiveButton("Remove") { _, _ ->
                io.execute { try { LikesApi.post(inv, JSONObject().put("a", "clear")); main.post { load() } } catch (e: Exception) { main.post { toast(e.message ?: "Error") } } }
            }.setNegativeButton("Cancel", null).show()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        for (k in 0 until n) {
            val t = items.getJSONObject(k)
            val id = t.optString("id"); val missing = t.optBoolean("missing")
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = shape(p.card, 12f, p.line); setPadding(dpi(12f), dpi(10f), dpi(8f), dpi(10f)) }
            val d = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            d.addView(tv(t.optString("title").ifBlank { "—" }, 15.5f, p.fg, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            val bpm = t.optInt("bpm")
            d.addView(tv(listOf(t.optString("artist"), if (missing) "no longer in the library" else if (bpm > 0) "$bpm BPM" else "").filter { it.isNotEmpty() }.joinToString(" · "), 13f, p.sub).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            r.addView(d, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (!missing) r.addView(btn("＋ Party") { addToParty(listOf(id)) }, lp(ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dpi(6f) })
            r.addView(btn("✕") {
                io.execute { try { LikesApi.post(inv, JSONObject().put("a", "unlike").put("id", id)); main.post { load() } } catch (e: Exception) { main.post { toast(e.message ?: "Error") } } }
            }, lp(ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dpi(6f) })
            list.addView(r, lp().apply { topMargin = dpi(6f) })
        }
    }
}
