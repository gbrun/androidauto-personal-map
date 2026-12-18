package dev.gbrun.leisecarj

import android.content.Context
import java.time.ZoneId
import java.time.ZonedDateTime

object Apoio {
    val SP: ZoneId = ZoneId.of("America/Sao_Paulo")
    val FEED: String = Apoio::class.java.getResource("/feed.json")!!.readText()

    fun em(iso: String): ZonedDateTime = ZonedDateTime.of(java.time.LocalDateTime.parse(iso), SP)

    /** Fixa o relógio do app num horário de Brasília. */
    fun relogio(iso: String) { val t = em(iso); Repo.relogio = { t } }

    /** Coloca o feed no cache local, como se tivesse sido baixado antes (as telas leem dele ao abrir). */
    fun cachear(ctx: Context, json: String? = FEED) {
        ctx.getSharedPreferences("cache", Context.MODE_PRIVATE).edit().apply {
            if (json == null) remove("json") else putString("json", json)
        }.commit()
    }
}
