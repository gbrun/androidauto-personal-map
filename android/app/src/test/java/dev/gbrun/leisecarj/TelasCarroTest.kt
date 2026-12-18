package dev.gbrun.leisecarj

import androidx.car.app.model.CarIcon
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.car.app.testing.TestCarContext
import androidx.core.graphics.drawable.IconCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Monta cada tela do Android Auto. Os construtores de template do Car App Library validam as regras
 * do carro (ex.: linhas "browsable", limites, tipos de conteúdo) e lançam exceção — foi assim que o app
 * travou no carro no primeiro teste. Aqui a mesma validação roda no CI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TelasCarroTest {
    private lateinit var car: TestCarContext

    @Before fun prepara() {
        car = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())
        Apoio.cachear(car)
        Apoio.relogio("2026-12-17T21:50")
    }

    @After fun limpa() { Repo.relogio = { java.time.ZonedDateTime.now(Apoio.SP) } }

    private fun titulos(t: ListTemplate) = t.singleList!!.items.map { (it as Row).title.toString() }

    @Test fun `lista da noite tem as operações, o aviso de horário e o histórico`() {
        val t = OperacoesScreen(car).onGetTemplate() as ListTemplate
        val ts = titulos(t)
        assertEquals("1 · Recreio dos Bandeirantes", ts[0])
        assertEquals("2 · São João de Meriti (aprox.)", ts[1])
        assertTrue(ts.contains("Atualizado entre 18:00 e 04:00"))
        assertEquals("Histórico (dias anteriores)", ts.last())
        assertEquals("Atualizado às 21:49", t.title.toString())
    }

    @Test fun `lista vazia de dia não quebra e ainda leva ao histórico`() {
        Apoio.relogio("2026-12-18T14:00")
        val ts = titulos(OperacoesScreen(car).onGetTemplate() as ListTemplate)
        assertEquals("Nenhuma operação divulgada ainda", ts[0])
        assertEquals("Histórico (dias anteriores)", ts.last())
    }

    @Test fun `sem cache e sem rede a lista mostra carregando`() {
        Apoio.cachear(car, null)
        assertTrue((OperacoesScreen(car).onGetTemplate() as ListTemplate).isLoading)
    }

    @Test fun `histórico lista só dias com operações e abre o dia`() {
        val d = Repo.parse(Apoio.FEED)
        val ts = titulos(HistoricoScreen(car, d).onGetTemplate() as ListTemplate)
        assertEquals(listOf("16/12"), ts) // 15/12 sem operações não aparece; 17/12 é a noite atual
        val dia = DiaScreen(car, "2026-12-16", d.dias["2026-12-16"]!!).onGetTemplate() as ListTemplate
        assertEquals("16/12", dia.title.toString())
        assertEquals(listOf("1 · Barra da Tijuca"), titulos(dia))
    }

    @Test fun `detalhe mostra o texto completo e avisa posição aproximada`() {
        val op = Repo.parse(Apoio.FEED).dias["2026-12-17"]!![1]
        val t = DetalheScreen(car, op, 2).onGetTemplate() as MessageTemplate
        assertTrue(t.message.toString().contains("Restaurante Bauru"))
        assertTrue(t.message.toString().contains("aproximada"))
    }

    @Test fun `tela do mapa monta, com uma linha só e quatro botões no mapa`() {
        val t = MapaScreen(car).onGetTemplate() as MapWithContentTemplate
        val conteudo = t.contentTemplate as ListTemplate
        assertEquals(listOf("Lista · 3 operações · 21:49"), titulos(conteudo))
        assertEquals(4, t.mapController!!.mapActionStrip!!.actions.size)
    }

    @Test fun `ícones do mapa vão como bitmap (evita o cache de ícone por ID do Android Auto)`() {
        val t = MapaScreen(car).onGetTemplate() as MapWithContentTemplate
        val icones = t.mapController!!.mapActionStrip!!.actions.mapNotNull { it.icon }
            .filter { it.type == CarIcon.TYPE_CUSTOM }
        assertEquals(3, icones.size)
        icones.forEach { assertEquals(IconCompat.TYPE_BITMAP, it.icon!!.type) }
    }

    @Test fun `as telas abrem em todos os horários do dia sem lançar exceção`() {
        for (h in 0..23) {
            Apoio.relogio("2026-12-18T%02d:30".format(h))
            OperacoesScreen(car).onGetTemplate()
            MapaScreen(car).onGetTemplate()
            HistoricoScreen(car, Repo.parse(Apoio.FEED)).onGetTemplate()
        }
    }
}
