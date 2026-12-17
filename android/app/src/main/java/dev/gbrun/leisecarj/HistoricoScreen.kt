package dev.gbrun.leisecarj

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template

private fun dm(iso: String) = iso.substring(8) + "/" + iso.substring(5, 7)

private fun limiteLista(c: CarContext): Int = try {
    c.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
} catch (e: Exception) {
    6
}

/** Dias anteriores; toque num dia para ver as operações dele. */
class HistoricoScreen(carContext: CarContext, private val dados: Dados) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val dias = Repo.historico(dados).filter { it.second.isNotEmpty() }
        val lista = ItemList.Builder()
        if (dias.isEmpty()) {
            lista.setNoItemsMessage("Sem dias anteriores.")
        } else {
            dias.take(limiteLista(carContext)).forEach { (data, ops) ->
                lista.addItem(
                    Row.Builder()
                        .setTitle(dm(data))
                        .addText(if (ops.size == 1) "1 operação" else "${ops.size} operações")
                        .setBrowsable(true)
                        .setOnClickListener { screenManager.push(DiaScreen(carContext, data, ops)) }
                        .build()
                )
            }
        }
        return ListTemplate.Builder().setTitle("Histórico").setHeaderAction(Action.BACK).setSingleList(lista.build()).build()
    }
}

/** Operações de um dia do histórico. */
class DiaScreen(carContext: CarContext, private val data: String, private val ops: List<Op>) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val lista = ItemList.Builder()
        ops.take(limiteLista(carContext)).forEachIndexed { i, o ->
            lista.addItem(
                Row.Builder()
                    .setTitle("${i + 1} · ${o.titulo}" + if (o.aproximada) " (aprox.)" else "")
                    .addText(o.texto.ifBlank { o.via })
                    .setOnClickListener { screenManager.push(DetalheScreen(carContext, o, i + 1)) }
                    .build()
            )
        }
        return ListTemplate.Builder().setTitle(dm(data)).setHeaderAction(Action.BACK).setSingleList(lista.build()).build()
    }
}
