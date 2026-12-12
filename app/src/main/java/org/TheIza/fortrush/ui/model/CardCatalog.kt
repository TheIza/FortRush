package org.TheIza.fortrush.ui.model

import android.content.Context
import com.dokar.quickjs.ModuleContent
import com.dokar.quickjs.moduleLoader
import com.dokar.quickjs.quickJs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.TheIza.fortrush.R
import org.TheIza.fortrush.data.matchmaking.MatchTowerCard
import org.TheIza.fortrush.data.matchmaking.MatchTroopCard
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

data class CardCatalogItem(
    val id: String,
    val name: String,
    val coinCost: Int,
    val imageResource: Int,
    val category: String,
    val summary: String,
    val strength: String
)

val fortRushCardCatalog = listOf(
    CardCatalogItem(
        MatchTroopCard.ESCUDERO.wireId, MatchTroopCard.ESCUDERO.displayName, MatchTroopCard.ESCUDERO.cost,
        R.drawable.escudero_muestra, "TROPA", "Protege el avance",
        "Torres de flechas. Envíalo delante de los espadachines para absorber disparos."
    ),
    CardCatalogItem(
        MatchTroopCard.ESPADACHIN.wireId, MatchTroopCard.ESPADACHIN.displayName, MatchTroopCard.ESPADACHIN.cost,
        R.drawable.espadachin_muestra, "TROPA", "Combate cuerpo a cuerpo",
        "Muros y castillos poco defendidos. Su grupo hace más daño si llega completo."
    ),
    CardCatalogItem(
        MatchTowerCard.ARROW_TOWER.wireId, MatchTowerCard.ARROW_TOWER.displayName, MatchTowerCard.ARROW_TOWER.cost,
        R.drawable.carta_torre_flechas, "TORRE", "Ataque a distancia",
        "Tropas separadas y sin escudo. Dispara rápido y cubre más camino que el cañón."
    ),
    CardCatalogItem(
        MatchTowerCard.CANNON_TOWER.wireId, MatchTowerCard.CANNON_TOWER.displayName, MatchTowerCard.CANNON_TOWER.cost,
        R.drawable.carta_torre_canon, "TORRE", "Daño de área cercano",
        "Tropas agrupadas, incluso escuderos. La explosión les hace daño completo."
    ),
    CardCatalogItem("ariete", "Ariete", MatchTroopCard.ARIETE.cost, R.drawable.carta_ariete,
        "TROPA", "Asedio a estructuras", "Muros y castillos. Envíalo escoltado porque apenas daña a otras tropas."),
    CardCatalogItem("exploradores", "Exploradores", MatchTroopCard.EXPLORADORES.cost, R.drawable.carta_exploradores,
        "TROPA", "Presión rápida", "Rivales con poca defensa. Aprovechan las aperturas, pero tienen poca vida."),
    CardCatalogItem("frost_tower", "Torre de escarcha", MatchTowerCard.FROST_TOWER.cost, R.drawable.carta_torre_escarcha,
        "TORRE", "Ralentiza a un objetivo", "Tropas rápidas. Da más tiempo a otras torres para disparar."),
    CardCatalogItem("ballista_tower", "Balista", MatchTowerCard.BALLISTA_TOWER.cost, R.drawable.carta_balista,
        "TORRE", "Disparo pesado", "Arietes y objetivos resistentes aislados.")
)

internal fun battleCardImage(id: String): Int = when (id) {
    "espadachin" -> R.drawable.carta_espadachines
    "escudero" -> R.drawable.carta_escuderos
    else -> fortRushCardCatalog.first { it.id == id }.imageResource
}

internal suspend fun loadCatalogBalance(context: Context): JSONObject = withContext(Dispatchers.IO) {
    val source = context.assets.open("lan/match-balance.mjs").bufferedReader().use { it.readText() }
    val loader = moduleLoader { load { ModuleContent.Source(source) } }
    quickJs(moduleLoader = loader) {
        evaluate<Any?>(
            "import { MATCH_BALANCE } from './match-balance.mjs'; globalThis.catalogCards = MATCH_BALANCE.cards; void 0;",
            filename = "catalog.mjs", asModule = true
        )
        JSONObject(evaluate<String>("JSON.stringify(catalogCards)"))
    }
}

internal fun catalogStats(card: CardCatalogItem, cards: JSONObject): List<Pair<String, String>> {
    val numbers = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-ES"))
        .apply { maximumFractionDigits = 2 }
    fun seconds(milliseconds: Int): String = numbers.format(milliseconds / 1000.0) + " s"
    fun percent(fraction: Double): String = (fraction * 100).roundToInt().toString() + " %"

    val troop = cards.getJSONObject("troops").optJSONObject(card.id)
    if (troop != null) {
        val arrowDefense = troop.optJSONObject("damageReduction")?.optJSONObject("againstArrow")
        val squadSize = troop.getInt("unitsPerDeployment")
        val power = if (arrowDefense != null && arrowDefense.getDouble("chance") == 1.0) {
            "Reduce un ${percent(1 - arrowDefense.getDouble("multiplier"))} el daño de cada flecha."
        } else if (card.id == "exploradores") {
            "$squadSize unidades rápidas. Recorren el camino en ${seconds(troop.getInt("pathTravelMs"))} sin oposición."
        } else {
            "$squadSize unidades por despliegue."
        }
        return listOf(
            "Coste" to "${troop.getInt("cost")} monedas",
            "Ataque" to "${troop.getInt("attackDamage")} por unidad cada ${seconds(troop.getInt("attackIntervalMs"))}",
            "Vida" to "${troop.getInt("health")} por unidad"
        ) + if (troop.has("wallDamage")) listOf(
            "Al muro" to troop.getInt("wallDamage").toString(),
            "Al castillo" to troop.getInt("castleDamage").toString()
        ) else listOf("Poder" to power)
    }

    val tower = cards.getJSONObject("towers").getJSONObject(card.id)
    val explosion = tower.optDouble("explosionRadiusAsOwnRange", 0.0)
    return listOf(
        "Coste" to "${tower.getInt("cost")} monedas",
        "Ataque" to "${tower.getInt("damage")} cada ${seconds(tower.getInt("attackIntervalMs"))}",
        "Vida" to "Sin puntos de vida",
        "Alcance" to "${percent(tower.getDouble("rangeAsBoardWidth"))} del ancho del tablero",
        "Poder" to if (explosion > 0) {
            "Daño de área. Radio del ${percent(explosion)} de su alcance."
        } else if (tower.has("slowMultiplier")) {
            "Ralentiza un ${percent(1 - tower.getDouble("slowMultiplier"))} durante ${seconds(tower.getInt("slowDurationMs"))}. El efecto no se acumula."
        } else if (tower.has("ramDamageMultiplier")) {
            "Hace un ${percent(tower.getDouble("ramDamageMultiplier") - 1)} más de daño al ariete."
        } else {
            "Disparo rápido a un solo objetivo."
        }
    )
}

internal fun catalogBonuses(card: CardCatalogItem, cards: JSONObject, level: Int): Map<String, Int> {
    if (level <= 1) return emptyMap()
    fun bonus(base: Int) = (base / 10).coerceAtLeast(1) * (level - 1)
    val troop = cards.getJSONObject("troops").optJSONObject(card.id)
    if (troop != null) {
        return buildMap {
            put("Ataque", bonus(troop.getInt("attackDamage")))
            put("Vida", bonus(troop.getInt("health")))
            if (troop.has("wallDamage")) {
                put("Al muro", bonus(troop.getInt("wallDamage")))
                put("Al castillo", bonus(troop.getInt("castleDamage")))
            }
        }
    }
    val tower = cards.getJSONObject("towers").getJSONObject(card.id)
    return mapOf("Ataque" to bonus(tower.getInt("damage")))
}
