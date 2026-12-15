package com.example.myvpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-server reputation learned from real usage: handshake successes/failures
 * and recent ping samples. Quick Connect ranks by [score] (lower is better):
 * fresh ping if available, otherwise the rolling average, penalised by the
 * failure rate. Persisted as JSON in plain prefs (no secrets involved).
 */
object ServerScoreStore {

    data class Stats(
        val success: Int = 0,
        val failure: Int = 0,
        val pingSum: Long = 0,
        val pingCount: Int = 0,
        val pings: List<Long> = emptyList()
    ) {
        val avgPing: Double get() = if (pingCount > 0) pingSum.toDouble() / pingCount else 500.0
        val failureRate: Double
            get() {
                val total = success + failure
                return if (total == 0) 0.25 else failure.toDouble() / total
            }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("server_scores", Context.MODE_PRIVATE)

    fun loadAll(context: Context): Map<String, Stats> {
        val root = try {
            JSONObject(prefs(context).getString("scores", "{}") ?: "{}")
        } catch (e: Exception) {
            return emptyMap()
        }
        val out = mutableMapOf<String, Stats>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            try {
                val o = root.getJSONObject(id)
                val arr = o.optJSONArray("pings") ?: JSONArray()
                val pings = (0 until arr.length()).map { arr.optLong(it, -1) }.filter { it >= 0 }
                out[id] = Stats(
                    success = o.optInt("s", 0),
                    failure = o.optInt("f", 0),
                    pingSum = o.optLong("sum", 0),
                    pingCount = o.optInt("n", 0),
                    pings = pings
                )
            } catch (e: Exception) {
                AppLog.add("Scores", "skipped malformed entry $id")
            }
        }
        return out
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }

    private fun saveAll(context: Context, all: Map<String, Stats>) {
        val root = JSONObject()
        all.forEach { (id, st) ->
            val arr = JSONArray()
            st.pings.forEach { arr.put(it) }
            root.put(
                id, JSONObject()
                    .put("s", st.success).put("f", st.failure)
                    .put("sum", st.pingSum).put("n", st.pingCount)
                    .put("pings", arr)
            )
        }
        prefs(context).edit().putString("scores", root.toString()).apply()
    }

    private fun update(context: Context, id: String, block: (Stats) -> Stats): Stats {
        if (id.isBlank()) return Stats()
        val all = loadAll(context).toMutableMap()
        val next = block(all[id] ?: Stats())
        all[id] = next
        saveAll(context, all)
        return next
    }

    fun recordPing(context: Context, id: String, ms: Long?) {
        if (ms == null) return
        update(context, id) { st ->
            st.copy(
                pingSum = st.pingSum + ms,
                pingCount = st.pingCount + 1,
                pings = (st.pings + ms).takeLast(20)
            )
        }
    }

    /** Batch ping recording: one load + one save for a whole ping-all run. */
    fun recordPings(context: Context, results: Map<String, Long?>) {
        val hits = results.filterValues { it != null }
        if (hits.isEmpty()) return
        val all = loadAll(context).toMutableMap()
        hits.forEach { (id, ms) ->
            if (id.isBlank() || ms == null) return@forEach
            val st = all[id] ?: Stats()
            all[id] = st.copy(
                pingSum = st.pingSum + ms,
                pingCount = st.pingCount + 1,
                pings = (st.pings + ms).takeLast(20)
            )
        }
        saveAll(context, all)
    }

    fun recordSuccess(context: Context, id: String) =
        update(context, id) { it.copy(success = it.success + 1) }

    /** Explicit user rating after a session: worth two automatic events. */
    fun recordRating(context: Context, id: String, positive: Boolean) =
        update(context, id) {
            if (positive) it.copy(success = it.success + 2) else it.copy(failure = it.failure + 2)
        }

    fun recordFailure(context: Context, id: String) =
        update(context, id) { it.copy(failure = it.failure + 1) }

    /** Lower is better. [freshPingMs] overrides the rolling average when known. */
    fun score(stats: Stats?, freshPingMs: Long? = null): Double {
        val base = freshPingMs?.toDouble() ?: stats?.avgPing ?: 500.0
        val failureRate = stats?.failureRate ?: 0.25
        var s = base * (1.0 + 2.0 * failureRate)
        if ((stats?.success ?: 0) > 0) s *= 0.9
        return s
    }
}
