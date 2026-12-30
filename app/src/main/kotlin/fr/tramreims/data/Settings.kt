package fr.tramreims.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import fr.tramreims.model.TramStop
import java.time.Instant

/** Réglages de l'utilisateur et dernier arrêt retenu. */
class Settings(context: Context) {
    private val preferences: SharedPreferences =
        context.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    /** Vrai : l'arrêt le plus proche est choisi automatiquement. Faux : l'arrêt est imposé. */
    var automatic: Boolean
        get() = preferences.getBoolean("automatique", true)
        set(value) = preferences.edit { putBoolean("automatique", value) }

    /** Arrêt affiché, conservé tel quel lorsque la localisation est indisponible. */
    var stop: TramStop
        get() = storedStop ?: TramStop.DANTON_RAUSEO
        set(value) = preferences.edit { putString("arret", value.name) }

    /** Null tant qu'aucun arrêt n'a été choisi, ni par la position ni par l'utilisateur. */
    val storedStop: TramStop?
        get() = preferences.getString("arret", null)?.let { name -> TramStop.entries.find { it.name == name } }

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
        ).takeIf { it.etag != null || it.lastModified != null }
        set(value) = preferences.edit {
            putString("horaires_etag", value?.etag)
            putString("horaires_modifies", value?.lastModified)
        }
}
