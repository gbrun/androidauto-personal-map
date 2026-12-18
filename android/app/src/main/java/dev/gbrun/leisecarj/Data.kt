package dev.gbrun.leisecarj

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZoneId
import java.time.ZonedDateTime

data class Op(
    val n: Int,
    val bairro: String,
    val cidade: String,
    val texto: String,
    val via: String,
    val lat: Double?,
    val lon: Double?,
    val aproximada: Boolean,
    val dia: String,
) {
    val titulo: String get() = bairro.ifBlank { cidade }
}

data class Dados(val geradoEm: String, val dias: Map<String, List<Op>>)

object Repo {
    private const val PREFS = "cache"
    private const val KEY = "json"
    private val SP: ZoneId = ZoneId.of("America/Sao_Paulo")

    /** Relógio usado pelas regras de dia/noite (trocável nos testes). */
    @JvmStatic var relogio: () -> ZonedDateTime = { ZonedDateTime.now(SP) }

    /** Baixa o JSON; se falhar, devolve null. Chamar fora da thread principal. */
    fun baixar(ctx: Context): Dados? = try {
        val c = URL(BuildConfig.DATA_URL + "?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.useCaches = false
        val txt = c.inputStream.bufferedReader().use { it.readText() }
        val d = parse(txt)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, txt).apply()
        d
    } catch (e: Exception) {
        null
    }

    /** Último JSON bom (útil em túneis e áreas sem sinal). */
    fun cache(ctx: Context): Dados? = try {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)?.let { parse(it) }
    } catch (e: Exception) {
        null
    }

    /** Hora (HH:mm, Brasília) em que o feed foi gerado. */
    fun horaDoFeed(d: Dados?): String? = try {
        d?.geradoEm?.let {
            java.time.Instant.parse(it).atZone(SP).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        }
    } catch (e: Exception) {
        null
    }

    fun parse(txt: String): Dados {
        val root = JSONObject(txt)
        val dias = LinkedHashMap<String, List<Op>>()
        val arr = root.getJSONArray("dias")
        for (i in 0 until arr.length()) {
            val d = arr.getJSONObject(i)
            val data = d.getString("data")
            val ops = d.getJSONArray("operacoes")
            val lista = ArrayList<Op>()
            for (j in 0 until ops.length()) {
                val o = ops.getJSONObject(j)
                if (o.optBoolean("cancelada", false)) continue
                lista.add(
                    Op(
                        n = o.optInt("n"),
                        bairro = o.optString("bairro", ""),
                        cidade = o.optString("cidade", ""),
                        texto = o.optString("texto", ""),
                        via = o.optString("via", ""),
                        lat = if (o.isNull("lat")) null else o.getDouble("lat"),
                        lon = if (o.isNull("lon")) null else o.getDouble("lon"),
                        aproximada = o.optString("precisao") != "via",
                        dia = data,
                    )
                )
            }
            dias[data] = lista
        }
        return Dados(root.optString("geradoEm"), dias)
    }

    /**
     * Mesma regra do site: a "noite em andamento" vai das 18h às 6h.
     * Antes das 6h, as operações de ontem continuam valendo (mais as de hoje, se houver).
     */
    fun chavesAtivas(agora: ZonedDateTime = relogio()): List<String> {
        val hoje = agora.toLocalDate()
        return if (agora.hour < 6) listOf(hoje.minusDays(1).toString(), hoje.toString()) else listOf(hoje.toString())
    }

    /** A partir das 6h só vale o dia de hoje (vazio se ainda não houver); os demais dias vão para o histórico. */
    fun ativas(d: Dados, agora: ZonedDateTime = relogio()): List<Op> =
        chavesAtivas(agora).flatMap { d.dias[it].orEmpty() }

    /** Dias fora da noite em andamento, do mais recente para o mais antigo. */
    fun historico(d: Dados, agora: ZonedDateTime = relogio()): List<Pair<String, List<Op>>> {
        val ativos = chavesAtivas(agora)
        return d.dias.entries.filter { it.key !in ativos }.map { it.key to it.value }
    }
}
