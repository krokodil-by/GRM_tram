package fr.tramreims.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.tramreims.R
import fr.tramreims.engine.Wording
import fr.tramreims.model.Passage
import fr.tramreims.model.PassageStatus

/** Tailles d'une plaque : arrêt courant, pôle d'échanges aux nombreuses lignes, et résumé d'un autre favori. */
enum class PlateSize(val wait: TextUnit, val clock: TextUnit, val unit: TextUnit, val mark: Dp, val width: Dp, val height: Dp) {
    LARGE(wait = 50.sp, clock = 30.sp, unit = 17.sp, mark = 14.dp, width = 118.dp, height = 80.dp),
    MEDIUM(wait = 38.sp, clock = 25.sp, unit = 15.sp, mark = 13.dp, width = 102.dp, height = 60.dp),
    SMALL(wait = 20.sp, clock = 17.sp, unit = 13.sp, mark = 10.dp, width = 78.dp, height = 34.dp),
    ;

    /** Largeur commune des plaques, pour deux chiffres ou une heure, selon la taille des caractères du téléphone. */
    fun textWidth(density: Density): Dp = with(density) { maxOf(width, wait.toDp() * 1.2f + unit.toDp() * 1.9f + 23.dp) }
}

/**
 * Attente avant un passage, l'information principale de l'application. Pleine et marquée d'ondes, la plaque
 * annonce un temps réel ; réduite à son contour et marquée d'une horloge, un horaire théorique. La forme, le
 * symbole et la graisse suffisent à les distinguer, sans les couleurs.
 */
@Composable
fun WaitPlate(passage: Passage, wording: Wording, size: PlateSize, modifier: Modifier = Modifier) {
    val live = passage.status == PassageStatus.REALTIME
    val color = if (live) Brand.onLive else Brand.text
    val shape = if (size == PlateSize.SMALL) RoundedCornerShape(10.dp) else Brand.plateShape
    val wait = wording.wait(passage)
    val spoken = "$wait, ${stringResource(if (live) R.string.realtime else R.string.theoretical_long)}"
    Row(
        modifier = modifier
            .defaultMinSize(size.textWidth(LocalDensity.current), size.height)
            .then(
                if (live) {
                    Modifier.background(Brand.live, shape)
                } else {
                    Modifier.border(dimensionResource(R.dimen.plate_outline), Brand.scheduled, shape)
                },
            )
            .padding(horizontal = 9.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (size == PlateSize.SMALL) PassageMark(live, size.mark, color)
        // Les chiffres et leur unité partagent la même ligne, au milieu de la plaque.
        Row(horizontalArrangement = Arrangement.spacedBy(if (size == PlateSize.SMALL) 3.dp else 5.dp)) {
            Text(
                text = wait.value,
                style = waitStyle(if (wait.unit == null) size.clock else size.wait, live),
                color = color,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.alignBy(LastBaseline),
            )
            if (wait.unit != null) {
                Column(Modifier.alignBy(LastBaseline), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (size != PlateSize.SMALL) PassageMark(live, size.mark, color)
                    Text(
                        text = wait.unit,
                        style = waitStyle(size.unit, live = true),
                        color = color,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        if (size != PlateSize.SMALL && wait.unit == null) PassageMark(live, size.mark, color)
    }
}

/** Ondes d'un temps réel ou horloge d'un horaire théorique. */
@Composable
fun PassageMark(live: Boolean, size: Dp, color: Color, modifier: Modifier = Modifier) = Icon(
    painter = painterResource(if (live) R.drawable.ic_realtime else R.drawable.ic_schedule),
    contentDescription = null,
    // L'horloge a une marge que les ondes n'ont pas.
    modifier = modifier.size(if (live) size else size * 1.2f),
    tint = color,
)
