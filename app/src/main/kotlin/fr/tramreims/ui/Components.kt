package fr.tramreims.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.tramreims.R
import fr.tramreims.engine.spokenLine
import fr.tramreims.model.Line
import fr.tramreims.widget.icon

/** Largeur au-delà de laquelle une ligne de texte se lit mal : tablette, téléphone déplié ou couché. */
private val MAX_WIDTH = 640.dp

/** Marge de part et d'autre du contenu. */
val PAGE_MARGIN = 16.dp

/** Espace entre deux éléments d'un groupe. */
val GROUP_GAP = 3.dp

/** Centre le contenu et limite sa largeur. */
fun Modifier.pageWidth(): Modifier = widthIn(max = MAX_WIDTH).fillMaxWidth().padding(horizontal = PAGE_MARGIN)

/** Écran défilant. */
@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.pageWidth().padding(bottom = 32.dp), content = content)
    }
}

/** Coins d'un élément de groupe : arrondis vers l'extérieur, presque droits vers ses voisins. */
fun segment(index: Int, count: Int): Shape {
    val top = if (index == 0) 24.dp else 6.dp
    val bottom = if (index == count - 1) 24.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
}

/** Éléments réunis en un seul bloc, à la manière des Paramètres d'Android. */
@Composable
fun Group(title: String? = null, build: GroupScope.() -> Unit) {
    val items = GroupScope().apply(build).items
    Column(verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
        if (title != null) GroupTitle(title)
        items.forEachIndexed { index, item ->
            Surface(Modifier.fillMaxWidth(), segment(index, items.size), MaterialTheme.colorScheme.card, content = item)
        }
    }
}

class GroupScope {
    val items = ArrayList<@Composable () -> Unit>()

    fun item(content: @Composable () -> Unit) {
        items += content
    }
}

@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    modifier = modifier.padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 6.dp).semantics { heading() },
)

/** Élément de groupe : icône, titre, précision et, à droite, commande ou état. */
@Composable
fun Item(
    title: String,
    text: String? = null,
    @DrawableRes icon: Int? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) = ItemRow(
    modifier = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
    title = title,
    text = text,
    icon = icon,
    trailing = trailing,
)

/** Élément de groupe qui active ou désactive une fonction. */
@Composable
fun SwitchItem(title: String, text: String?, @DrawableRes icon: Int?, checked: Boolean, onChange: (Boolean) -> Unit) =
    ItemRow(
        modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
        title = title,
        text = text,
        icon = icon,
        trailing = { Switch(checked, onCheckedChange = null) },
    )

@Composable
private fun ItemRow(modifier: Modifier, title: String, text: String?, icon: Int?, trailing: @Composable (() -> Unit)?) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) IconDisc(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (text != null) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

/** Icône posée sur un disque de couleur. */
@Composable
fun IconDisc(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.size(40.dp).background(colors.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = colors.onSecondaryContainer)
    }
}

/** Choix en cours, que l'on touche pour en changer ; [description] dit ce que l'on choisit. */
@Composable
fun Chooser(@DrawableRes icon: Int, text: String, description: String, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.DropdownList, onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = color)
        Text(text, style = MaterialTheme.typography.titleSmall, color = color)
        Icon(painterResource(R.drawable.ic_expand), description, Modifier.size(20.dp), tint = color)
    }
}

/** Choix exclusif entre quelques valeurs courtes. */
@Composable
fun <T> Choices(choices: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        choices.forEachIndexed { index, choice ->
            val text = label(choice)
            ToggleButton(
                checked = choice == selected,
                onCheckedChange = { onSelect(choice) },
                // Un mot prend deux fois la place d'un chiffre.
                modifier = Modifier
                    .weight(if (text.length > 1) 2f else 1f)
                    .heightIn(min = 48.dp)
                    .semantics { role = Role.RadioButton },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    choices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                Text(text, maxLines = 1)
            }
        }
    }
}

/** Barre d'un écran secondaire : retour, titre éventuel et actions. */
@Composable
fun TopBar(onBack: () -> Unit, title: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(
            onClick = onBack,
            modifier = Modifier.padding(4.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
        }
        Text(
            text = title.orEmpty(),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).then(
                if (title != null) Modifier.semantics { heading() } else Modifier.clearAndSetSemantics {},
            ),
        )
        actions()
    }
}

/** Étoile qui ajoute l'arrêt aux favoris, ou l'en retire. */
@Composable
fun Star(favorite: Boolean, onChange: () -> Unit) {
    IconToggleButton(
        checked = favorite,
        onCheckedChange = { onChange() },
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContentColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        Icon(painterResource(if (favorite) R.drawable.ic_star_on else R.drawable.ic_star), stringResource(R.string.favorite))
    }
}

@Composable
fun IconAction(@DrawableRes icon: Int, label: String, onClick: () -> Unit) =
    IconButton(onClick) { Icon(painterResource(icon), label) }

/** Agrandissement des pastilles : au-delà, elles prendraient la place des textes. */
private val badgeScale: Float
    @Composable get() = LocalDensity.current.fontScale.coerceIn(1f, 1.3f)

/** Grande pastille d'une ligne, comme dans le widget : mode de transport et nom, sur sa couleur officielle. */
@Composable
fun LineTile(line: Line) {
    val spoken = LocalResources.current.spokenLine(line)
    val scale = badgeScale
    Column(
        modifier = Modifier
            .size(width = 50.dp * scale, height = 44.dp * scale)
            .background(Color(line.color), RoundedCornerShape(14.dp))
            .clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(line.mode.icon), null, Modifier.size(18.dp * scale), tint = Color(line.textColor))
        LineName(line, (if (line.name.length > 2) 13.dp else 16.dp) * scale)
    }
}

/** Petite pastille, pour énumérer les lignes d'un arrêt. */
@Composable
fun LineBadge(line: Line) {
    val spoken = LocalResources.current.spokenLine(line)
    val scale = badgeScale
    Row(
        modifier = Modifier
            .background(Color(line.color), RoundedCornerShape(8.dp))
            .widthIn(min = 40.dp * scale)
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(line.mode.icon), null, Modifier.size(14.dp * scale), tint = Color(line.textColor))
        LineName(line, 13.dp * scale)
    }
}

@Composable
private fun LineName(line: Line, size: Dp) = with(LocalDensity.current) {
    Text(
        text = line.name,
        style = MaterialTheme.typography.labelLarge,
        fontSize = size.toSp(),
        lineHeight = (size * 1.2f).toSp(),
        fontWeight = FontWeight.Bold,
        color = Color(line.textColor),
        maxLines = 1,
    )
}

@Composable
fun LineBadges(lines: List<Line>) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    lines.forEach { LineBadge(it) }
}

/** Encadré coloré : une invitation ou ce qui manque pour profiter d'une fonction. */
@Composable
fun Notice(@DrawableRes icon: Int, title: String, text: String, actions: @Composable RowScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 8.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 8.dp),
            ) {
                Icon(painterResource(icon), null, Modifier.size(22.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Text(text, Modifier.padding(top = 6.dp, end = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.bodyMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, content = { actions() })
        }
    }
}

/** Explication, en retrait sous un groupe. */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = align,
    modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp),
)
