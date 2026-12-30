package fr.tramreims.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import fr.tramreims.model.Display
import fr.tramreims.model.Favorite
import fr.tramreims.model.HiddenDestination
import fr.tramreims.model.Theme
import java.time.Instant
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Préférences de l'utilisateur. Elles survivent aux redémarrages et aux mises à jour de l'application. */
class Settings(context: Context) {
    private val preferences: SharedPreferences =
        context.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    init {
        // Les versions 1.0 proposaient deux favoris d'office, enregistrés seulement une fois modifiés :
        // une installation existante les garde, une nouvelle commence sans aucun arrêt.
        if (preferences.getInt("version", 1) < VERSION) {
            val inherited = preferences.all.isNotEmpty() && !preferences.contains("favoris")
            preferences.edit {
                if (inherited) putString("favoris", writeFavorites(FORMER_DEFAULTS))
                putInt("version", VERSION)
            }
        }
    }

    /** Dans l'ordre choisi à l'ajout ; vide à la première ouverture. */
    var favorites: List<Favorite>
        get() = preferences.getString("favoris", null)?.let(::readFavorites).orEmpty()
        set(value) = preferences.edit { putString("favoris", writeFavorites(value)) }

    /** Vrai : le favori le plus proche est choisi automatiquement. Faux : le favori est imposé. */
    var automatic: Boolean
        get() = preferences.getBoolean("automatique", true)
        set(value) = preferences.edit { putBoolean("automatique", value) }

    /** Favori retenu en dernier, par la position ou par l'utilisateur ; null si aucun ne l'a encore été. */
    var chosen: Favorite?
        get() = preferences.getString("favori_choisi", null)?.let { id -> favorites.find { it.stationId == id } }
        set(value) = preferences.edit { putString("favori_choisi", value?.stationId) }

    /** Favori affiché, conservé tel quel lorsque la localisation est indisponible. */
    val displayed: Favorite? get() = chosen ?: favorites.firstOrNull()

    var display: Display
        get() = Display(
            rows = preferences.getInt("lignes", 0).takeIf { it > 0 },
            second = preferences.getBoolean("deuxieme_passage", true),
            theme = Theme.entries.find { it.name == preferences.getString("theme", null) } ?: Theme.SYSTEM,
        )
        set(value) = preferences.edit {
            putInt("lignes", value.rows ?: 0)
            putBoolean("deuxieme_passage", value.second)
            putString("theme", value.theme.name)
        }

    /** Suivi en direct (notification permanente), désactivé par défaut. */
    var live: Boolean
        get() = preferences.getBoolean("suivi_en_direct", false)
        set(value) = preferences.edit { putBoolean("suivi_en_direct", value) }

    /** Dernière vérification réussie des horaires théoriques, avec les jetons HTTP associés. */
    var timetableCheckedAt: Instant?
        get() = preferences.getLong("horaires_verifies", 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        set(value) = preferences.edit { putLong("horaires_verifies", value?.toEpochMilli() ?: 0) }

    var timetableValidators: Validators?
        get() = Validators(
            preferences.getString("horaires_etag", null),
            preferences.getString("horaires_modifies", null),
        ).takeIf { !it.isEmpty }
        set(value) = preferences.edit {
            putString("horaires_etag", value?.etag)
            putString("horaires_modifies", value?.lastModified)
        }

    /** Vrai si l'invitation à ajouter le widget a été refusée : elle ne revient pas. */
    var widgetDeclined: Boolean
        get() = preferences.getBoolean("widget_refuse", false)
        set(value) = preferences.edit { putBoolean("widget_refuse", value) }

    /** Date d'installation de la version de l'application dont l'aperçu du widget a été publié. */
    var previewedVersion: Long
        get() = preferences.getLong("apercu_publie", 0)
        set(value) = preferences.edit { putLong("apercu_publie", value) }

    private fun writeFavorites(favorites: List<Favorite>): String = JSONArray(
        favorites.map { favorite ->
            JSONObject()
                .put("arret", favorite.stationId)
                .put("nom", favorite.stationName)
                .put("latitude", favorite.latitude)
                .put("longitude", favorite.longitude)
                .putOpt("nom_choisi", favorite.customName)
                .putOpt("lignes", favorite.lineIds?.let { JSONArray(it) })
                .put("masques", JSONArray(favorite.hidden.map { JSONArray(listOf(it.lineId, it.destination)) }))
        },
    ).toString()

    /** Null si le texte est illisible. */
    private fun readFavorites(text: String): List<Favorite>? = try {
        JSONArray(text).map { getJSONObject(it) }.map { json ->
            Favorite(
                stationId = json.getString("arret"),
                stationName = json.getString("nom"),
                latitude = json.getDouble("latitude"),
                longitude = json.getDouble("longitude"),
                customName = if (json.has("nom_choisi")) json.getString("nom_choisi") else null,
                lineIds = json.optJSONArray("lignes")?.map { getString(it) }?.toSet(),
                hidden = json.getJSONArray("masques").map { getJSONArray(it) }
                    .mapTo(HashSet()) { HiddenDestination(it.getString(0), it.getString(1)) },
            )
        }
    } catch (_: JSONException) {
        null
    }

    private inline fun <T> JSONArray.map(read: JSONArray.(Int) -> T): List<T> = List(length()) { read(it) }

    private companion object {
        /** Format des réglages : 2 depuis que l'application ne propose plus d'arrêt d'office. */
        const val VERSION = 2

        val FORMER_DEFAULTS = listOf(
            Favorite("208401", "Danton-Rauseo", 49.2709263, 4.0214951, lineIds = setOf("TRAM")),
            Favorite(
                "151784", "Gare de Champagne-Ardenne TGV", 49.2163152, 3.9963321,
                customName = "Gare Champagne TGV", lineIds = setOf("TRAM"),
            ),
        )
    }
}
