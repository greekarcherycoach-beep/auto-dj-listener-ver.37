package com.djape1.player

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** «Like» κομματιών: /r/<token>/likes (GET λίστα, POST like/unlike/toggle/clear). Η λίστα ζει στον σταθμό, ανά πρόσκληση. */
object LikesApi {
    private val io = Executors.newSingleThreadExecutor()

    private fun open(inv: Invite): HttpURLConnection {
        val c = URL(inv.base + "/r/" + inv.token + "/likes").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 12000
        c.setRequestProperty("User-Agent", "DjApe1-Android/1.0"); c.setRequestProperty("Cache-Control", "no-cache")
        return c
    }

    private fun readAll(c: HttpURLConnection): String {
        val code = c.responseCode
        val s = if (code in 200..299) c.inputStream else (c.errorStream ?: throw PartyError("HTTP $code"))
        val txt = s.bufferedReader(Charsets.UTF_8).use { it.readText() }
        if (code !in 200..299) throw PartyError(try { JSONObject(txt).optString("error", "HTTP $code") } catch (e: Exception) { "HTTP $code" })
        return txt
    }

    fun list(inv: Invite): JSONObject { val c = open(inv); try { return JSONObject(readAll(c)) } finally { c.disconnect() } }

    fun post(inv: Invite, body: JSONObject): JSONObject {
        val c = open(inv)
        try {
            c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            return JSONObject(readAll(c))
        } finally { c.disconnect() }
    }

    /** Μικρή καρδιά ♡/♥ για λίστες κομματιών. Πατιέται μόνη της και ενημερώνει τον σταθμό. */
    fun heart(ctx: Context, inv: Invite, p: Palette, id: String, liked: Boolean): TextView {
        var on = liked
        val v = TextView(ctx)
        fun paint() { v.text = if (on) "♥" else "♡"; v.setTextColor(if (on) 0xFFE0245E.toInt() else p.sub) }
        v.textSize = 22f; v.typeface = Typeface.DEFAULT_BOLD; v.gravity = Gravity.CENTER
        val d = ctx.resources.displayMetrics.density
        v.setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
        v.contentDescription = "Like"
        paint()
        v.setOnClickListener {
            on = !on; paint()
            io.execute {
                try { post(inv, JSONObject().put("a", if (on) "like" else "unlike").put("id", id)) }
                catch (e: Exception) { v.post { on = !on; paint(); Toast.makeText(ctx, e.message ?: "Error", Toast.LENGTH_SHORT).show() } }
            }
        }
        return v
    }
}
