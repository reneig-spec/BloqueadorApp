package com.example.bloqueador

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Faixa de horário em minutos desde 00:00. start == end significa dia todo. */
data class Slot(val start: Int, val end: Int) {
    /**
     * Retorna 0 se a faixa vale agora e começou hoje, 1 se é a parte pós-meia-noite
     * de uma faixa que começou ontem, ou null se não vale agora.
     * days usa Calendar.DAY_OF_WEEK (1 = domingo ... 7 = sábado) e refere-se ao dia de início.
     */
    fun offset(days: Set<Int>, day: Int, min: Int): Int? {
        if (start == end) return if (day in days) 0 else null
        if (start < end) return if (day in days && min in start until end) 0 else null
        val prev = if (day == 1) 7 else day - 1
        return when {
            day in days && min >= start -> 0
            prev in days && min < end -> 1
            else -> null
        }
    }
}

data class Rule(
    val id: String,
    val pkg: String,
    val label: String,
    val days: Set<Int>,
    val slots: List<Slot>,
    val on: Boolean
) {
    fun offsets(day: Int, min: Int): List<Int> = slots.mapNotNull { it.offset(days, day, min) }
}

object RuleStore {
    private fun prefs(c: Context) = c.getSharedPreferences("bloqueador", Context.MODE_PRIVATE)

    fun load(c: Context): List<Rule> {
        val arr = JSONArray(prefs(c).getString("rules", "[]"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val d = o.getJSONArray("days")
            val sa = o.optJSONArray("slots")
            val slots = if (sa != null) {
                (0 until sa.length()).map { j ->
                    val s = sa.getJSONObject(j)
                    Slot(s.getInt("start"), s.getInt("end"))
                }
            } else {
                // formato antigo: um único horário
                listOf(Slot(o.getInt("start"), o.getInt("end")))
            }
            Rule(
                o.getString("id"), o.getString("pkg"), o.getString("label"),
                (0 until d.length()).map { d.getInt(it) }.toSet(),
                slots, o.getBoolean("on")
            )
        }
    }

    fun save(c: Context, rules: List<Rule>) {
        val arr = JSONArray()
        rules.forEach { r ->
            val sa = JSONArray()
            r.slots.forEach { s -> sa.put(JSONObject().put("start", s.start).put("end", s.end)) }
            arr.put(JSONObject().apply {
                put("id", r.id); put("pkg", r.pkg); put("label", r.label)
                put("days", JSONArray(r.days.toList()))
                put("slots", sa); put("on", r.on)
            })
        }
        prefs(c).edit().putString("rules", arr.toString()).apply()
    }

    private fun key(cal: Calendar) =
        "%04d-%02d-%02d".format(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))

    private fun yesterday(): Calendar = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -1) }

    private fun pausedSet(c: Context): Set<String> =
        prefs(c).getStringSet("paused", emptySet()) ?: emptySet()

    fun isPausedToday(c: Context) = key(Calendar.getInstance()) in pausedSet(c)

    /** Pausa (ou retoma) todos os bloqueios que pertencem ao dia de hoje. Expira sozinho. */
    fun setPausedToday(c: Context, paused: Boolean) {
        val today = key(Calendar.getInstance())
        val y = key(yesterday())
        val set = pausedSet(c).toMutableSet()
        set.retainAll(setOf(today, y))
        if (paused) {
            set.add(today)
            if (inTailNow(c)) set.add(y) // já está na parte pós-meia-noite de ontem
        } else {
            set.remove(today); set.remove(y)
        }
        prefs(c).edit().putStringSet("paused", set).apply()
    }

    private fun inTailNow(c: Context): Boolean {
        val now = Calendar.getInstance()
        val day = now.get(Calendar.DAY_OF_WEEK)
        val min = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return load(c).any { it.on && it.offsets(day, min).contains(1) }
    }

    fun isBlockedNow(c: Context, pkg: String): Boolean {
        if (UnlockFlow.isUnlocked(c, pkg)) return false
        val now = Calendar.getInstance()
        val day = now.get(Calendar.DAY_OF_WEEK)
        val min = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val paused = pausedSet(c)
        val tk = key(now)
        val yk = key(yesterday())
        return load(c).any { r ->
            r.on && r.pkg == pkg && r.offsets(day, min).any { o ->
                (if (o == 0) tk else yk) !in paused
            }
        }
    }
}

/** Espera de 5 min antes de liberar um app bloqueado na hora, e liberação temporária depois disso. */
object UnlockFlow {
    private const val DEFAULT_WAIT_MIN = 5
    private const val DEFAULT_GRANT_MIN = 15

    private fun prefs(c: Context) = c.getSharedPreferences("bloqueador", Context.MODE_PRIVATE)

    fun waitMinutes(c: Context) = prefs(c).getInt("wait_minutes", DEFAULT_WAIT_MIN)
    fun grantMinutes(c: Context) = prefs(c).getInt("grant_minutes", DEFAULT_GRANT_MIN)

    fun setWaitMinutes(c: Context, v: Int) = prefs(c).edit().putInt("wait_minutes", v).apply()
    fun setGrantMinutes(c: Context, v: Int) = prefs(c).edit().putInt("grant_minutes", v).apply()

    sealed class Status {
        object None : Status()
        data class Waiting(val secondsLeft: Int) : Status()
        object Ready : Status()
        data class Unlocked(val minutesLeft: Int) : Status()
    }

    fun status(c: Context, pkg: String): Status {
        val p = prefs(c)
        val grantUntil = p.getLong("grant_$pkg", 0L)
        val now = System.currentTimeMillis()
        if (now < grantUntil) return Status.Unlocked((((grantUntil - now) / 60000) + 1).toInt())
        val reqAt = p.getLong("req_$pkg", 0L)
        if (reqAt == 0L) return Status.None
        val waitMs = waitMinutes(c) * 60_000L
        val elapsed = now - reqAt
        return if (elapsed >= waitMs) Status.Ready else Status.Waiting(((waitMs - elapsed) / 1000).toInt())
    }

    fun isUnlocked(c: Context, pkg: String): Boolean =
        System.currentTimeMillis() < prefs(c).getLong("grant_$pkg", 0L)

    fun startWait(c: Context, pkg: String) {
        val p = prefs(c)
        if (p.getLong("req_$pkg", 0L) == 0L) p.edit().putLong("req_$pkg", System.currentTimeMillis()).apply()
    }

    fun cancelWait(c: Context, pkg: String) {
        prefs(c).edit().remove("req_$pkg").apply()
    }

    fun confirmUnlock(c: Context, pkg: String) {
        val p = prefs(c)
        p.edit()
            .remove("req_$pkg")
            .putLong("grant_$pkg", System.currentTimeMillis() + grantMinutes(c) * 60_000L)
            .apply()
    }
}
