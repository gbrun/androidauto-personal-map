package dev.gbrun.leisecarj

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepoTest {
    private val dados = Repo.parse(Apoio.FEED)
    private fun ativasEm(iso: String) = Repo.ativas(dados, Apoio.em(iso))

    @After fun limpa() { Repo.relogio = { java.time.ZonedDateTime.now(Apoio.SP) } }

    @Test fun `ignora canceladas e aceita coordenada nula`() {
        val ops = dados.dias["2026-12-17"]!!
        assertEquals(listOf(1, 2, 3), ops.map { it.n })
        assertNull(ops[2].lat)
        assertTrue(ops[1].aproximada)
        assertEquals("São João de Meriti", ops[1].titulo) // sem bairro, o título é a cidade
    }

    @Test fun `noite de 17 às 21h mostra as operações de 17`() =
        assertEquals(listOf("2026-12-17"), ativasEm("2026-12-17T21:00").map { it.dia }.distinct())

    @Test fun `madrugada de 18 às 2h ainda mostra a noite de 17`() =
        assertEquals(3, ativasEm("2026-12-18T02:00").size)

    @Test fun `5h59 ainda é noite, 6h00 já não`() {
        assertEquals(3, ativasEm("2026-12-18T05:59").size)
        assertEquals(0, ativasEm("2026-12-18T06:00").size)
    }

    @Test fun `de dia, sem operações de hoje, a tela fica vazia e ontem vai para o histórico`() {
        assertEquals(0, ativasEm("2026-12-18T14:00").size)
        assertEquals(listOf("2026-12-17", "2026-12-16", "2026-12-15"), Repo.historico(dados, Apoio.em("2026-12-18T14:00")).map { it.first })
    }

    @Test fun `antes das 18h de 17, o histórico não inclui 17`() =
        assertEquals(listOf("2026-12-16", "2026-12-15"), Repo.historico(dados, Apoio.em("2026-12-17T21:00")).map { it.first })

    @Test fun `hora do feed em horário de Brasília`() {
        assertEquals("21:49", Repo.horaDoFeed(dados))
        assertNull(Repo.horaDoFeed(null))
    }

    @Test fun `o relógio injetado vale como padrão`() {
        Apoio.relogio("2026-12-18T02:00")
        assertEquals(3, Repo.ativas(dados).size)
    }
}
