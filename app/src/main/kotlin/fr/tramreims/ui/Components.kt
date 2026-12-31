package fr.tramreims.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.toSize
import fr.tramreims.R
import fr.tramreims.engine.spokenLine
import fr.tramreims.model.Line
import fr.tramreims.widget.icon
import kotlinx.coroutines.launch

/** Largeur au-delà de laquelle une ligne de texte se lit mal : tablette, téléphone déplié ou couché. */
private val MAX_WIDTH = 640.dp

/** Marge de part et d'autre du contenu. */
val PAGE_MARGIN = 16.dp

val HEADER_RADIUS = 28.dp

/** Espace entre deux cartes. */
val CARD_GAP = 8.dp

/** Fond des pastilles de choix dans un bandeau, où la couleur des cartes ne conviendrait pas. */
private val LocalChip = staticCompositionLocalOf<Color?> { null }

/**
 * Bas du bandeau d'un écran, tel qu'il est en ce moment. [MainScreen] s'en sert pour fondre un bandeau dans
 * celui de l'écran suivant au lieu de les faire clignoter.
 */
class Band {
    /** Haut et hauteur du bandeau, puis de combien il a défilé. */
    var top = 0f
    var height = 0
    var scrolled: () -> Int = { 0 }

    /** Vrai pendant qu'un écran en remplace un autre : le bandeau est alors dessiné sous les deux. */
    var shared: () -> Boolean = { false }

    fun bottom(): Float = top + height - scrolled()
}

val LocalBand = staticCompositionLocalOf<Band?> { null }

/** Fond d'un bandeau, laissé à [MainScreen] le temps d'une transition. */
private fun Modifier.band(band: Band?, color: Color) = drawBehind { if (band?.shared() != true) drawRect(color) }

/** Onde qui part du bouton d'actualisation et traverse le bandeau, une fois par appui. */
@Stable
class Pulse {
    var count by mutableIntStateOf(0)
        private set
    val progress = Animatable(1f)
    var origin = Offset.Zero
        private set

    var header: LayoutCoordinates? = null
    var button: LayoutCoordinates? = null

    fun emit() {
        val (from, to) = (button ?: return) to (header ?: return)
        origin = to.localPositionOf(from, from.size.toSize().center)
        count++
    }
}

val LocalPulse = staticCompositionLocalOf<Pulse?> { null }

private const val PULSE = 800

/** Centre le contenu et limite sa largeur. */
@Composable
fun Modifier.pageWidth(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    .widthIn(max = MAX_WIDTH)
    .fillMaxWidth()
    .padding(horizontal = PAGE_MARGIN)

/** Écran défilant, en haut duquel [header] occupe un bandeau. */
@Composable
fun Page(header: (@Composable ColumnScope.() -> Unit)? = null, waves: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    val band = LocalBand.current
    Box(
        Modifier.fillMaxSize().onPlaced {
            if (header != null) {
                band?.top = it.positionInRoot().y
                band?.scrolled = scroll::value
            }
        },
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            if (header != null) Header(waves, header)
            Column(Modifier.pageWidth().padding(top = 14.dp, bottom = 32.dp), content = content)
        }
        // Le bandeau défile, mais l'heure et les symboles d'Android restent posés sur sa couleur.
        if (header != null && scrolled) {
            Box(Modifier.fillMaxWidth().background(Brand.header).windowInsetsPadding(WindowInsets.statusBars))
        }
    }
}

/**
 * Bandeau vert pétrole du haut des écrans, prolongé sous l'heure du téléphone. Des ondes s'y propagent depuis
 * son coin, où se trouve le bouton d'actualisation ; [waves] les retire sous une barre fixe, qui les couperait.
 */
@Composable
fun Header(waves: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val color = Brand.onHeader
    val band = LocalBand.current
    val pulse = remember { Pulse() }
    LaunchedEffect(pulse.count) {
        if (pulse.count == 0) return@LaunchedEffect
        pulse.progress.snapTo(0f)
        pulse.progress.animateTo(1f, tween(PULSE, easing = LinearOutSlowInEasing))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { band?.height = it.height }
            .onPlaced { pulse.header = it }
            .clip(RoundedCornerShape(bottomStart = HEADER_RADIUS, bottomEnd = HEADER_RADIUS))
            .band(band, Brand.header)
            .drawBehind { if (waves) drawWaves(color, pulse) }
            .windowInsetsPadding(WindowInsets.statusBars),
        contentAlignment = Alignment.TopCenter,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides Brand.onHeader,
            LocalChip provides Brand.onHeader.copy(alpha = 0.1f),
            LocalPulse provides pulse,
        ) {
            Column(Modifier.pageWidth().padding(horizontal = 4.dp).padding(top = 18.dp, bottom = 20.dp), content = content)
        }
    }
}

/** Trois ondes fixes et, le temps d'une actualisation demandée, une quatrième qui les parcourt en s'effaçant. */
private fun DrawScope.drawWaves(color: Color, pulse: Pulse) {
    val center = Offset(size.width - 42.dp.toPx(), 78.dp.toPx())
    val width = 16.dp.toPx()
    for (radius in listOf(62, 104, 146)) drawCircle(color.copy(alpha = 0.055f), radius.dp.toPx(), center, style = Stroke(width))
    val progress = pulse.progress.value
    if (progress < 1f) {
        drawCircle(color.copy(alpha = 0.2f * (1f - progress)), lerp(18.dp, 260.dp, progress).toPx(), pulse.origin, style = Stroke(width))
    }
}

/** Titre d'un onglet, dans son bandeau. */
@Composable
fun HeaderTitle(text: String) =
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)

/** Écran secondaire : une barre fixe, puis son contenu. [joined] prolonge la barre par le bandeau de celui-ci. */
@Composable
fun SubScreen(
    onBack: () -> Unit,
    title: String? = null,
    joined: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) = Column {
    TopBar(onBack, title, if (joined) 0.dp else HEADER_RADIUS, actions)
    Box(Modifier.consumeWindowInsets(WindowInsets.statusBars).imePadding()) { content() }
}

/** Carte posée sur le fond de l'écran. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(modifier.fillMaxWidth(), Brand.cardShape, Brand.card, Brand.text, content = content)

/** Partie [index] d'une carte qui en compte [count], séparée de la précédente par un filet. */
@Composable
fun CardPart(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Quand un voisin arrive ou s'en va, l'élément qui devient le premier ou le dernier s'arrondit en douceur.
    val top by animateDpAsState(if (index == 0) Brand.cardRadius else 0.dp, Motion.value(), label = "haut")
    val bottom by animateDpAsState(if (index >= count - 1) Brand.cardRadius else 0.dp, Motion.value(), label = "bas")
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(top, top, bottom, bottom), Brand.card, Brand.text) {
        Box {
            content()
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Brand.line)
        }
    }
}

/** Éléments réunis sur une même carte. Ceux qui dépendent d'une condition s'y ouvrent et s'y referment sur place. */
@Composable
fun Group(title: String? = null, build: GroupScope.() -> Unit) {
    val items = GroupScope().apply(build).items
    Column {
        if (title != null) GroupTitle(title)
        LivingColumn(items, { it.key }) { item, index, count -> CardPart(index, count, content = item.content) }
    }
}

class GroupScope {
    class Part(val key: Any, val content: @Composable () -> Unit)

    val items = ArrayList<Part>()

    /** [key] reconnaît l'élément d'une fois sur l'autre ; à préciser pour tous si l'un d'eux peut manquer. */
    fun item(key: Any = items.size, content: @Composable () -> Unit) {
        items += Part(key, content)
    }
}

@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.titleLarge,
    modifier = modifier.padding(start = 8.dp, end = 8.dp, top = 26.dp, bottom = 10.dp).semantics { heading() },
)

/** Bouton principal : un seul par écran ou panneau. */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val interactions = rememberInteractions()
    Button(
        onClick = onClick,
        modifier = modifier.pressed(interactions, Press.BUTTON).heightIn(min = 54.dp),
        shape = Brand.plateShape,
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        interactionSource = interactions,
    ) { ButtonContent(text, icon) }
}

/** Bouton d'une action secondaire. */
@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val interactions = rememberInteractions()
    Button(
        onClick = onClick,
        modifier = modifier.pressed(interactions, Press.BUTTON).heightIn(min = 48.dp),
        shape = Brand.plateShape,
        colors = ButtonDefaults.buttonColors(Brand.soft, Brand.onSoft),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        interactionSource = interactions,
    ) { ButtonContent(text, icon) }
}

@Composable
fun ButtonContent(text: String, @DrawableRes icon: Int?) {
    if (icon != null) Icon(painterResource(icon), null, Modifier.padding(end = 10.dp).size(20.dp))
    Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}

/**
 * Rend touchable un élément posé sur une carte partagée : la surface touchée s'éclaire et son contenu cède un
 * peu sous le doigt, comme une carte entière.
 */
@Composable
fun Modifier.touchable(role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val interactions = rememberInteractions()
    return clickable(interactions, LocalIndication.current, role = role, onClick = onClick).pressed(interactions, Press.CARD)
}

/** Élément de groupe : icône, titre, précision et, à droite, commande ou état. */
@Composable
fun Item(
    title: String,
    text: String? = null,
    @DrawableRes icon: Int? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) = ItemRow(
    modifier = if (onClick != null) Modifier.touchable(onClick = onClick) else Modifier,
    title = title,
    text = text,
    icon = icon,
    trailing = trailing,
)

/** Élément de groupe qui active ou désactive une fonction. */
@Composable
fun SwitchItem(title: String, text: String?, @DrawableRes icon: Int?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val interactions = rememberInteractions()
    val haptics = LocalHapticFeedback.current
    ItemRow(
        modifier = Modifier.toggleable(checked, interactions, LocalIndication.current, role = Role.Switch) {
            haptics.toggled(it)
            onChange(it)
        },
        title = title,
        text = text,
        icon = icon,
        // Où qu'on touche la ligne, le curseur de l'interrupteur réagit sous le doigt.
        trailing = { Switch(checked, onCheckedChange = null, interactionSource = interactions) },
    )
}

@Composable
private fun ItemRow(modifier: Modifier, title: String, text: String?, icon: Int?, trailing: @Composable (() -> Unit)?) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) IconTile(icon)
        Column(Modifier.weight(1f)) {
            FadingText(title, style = MaterialTheme.typography.titleMedium)
            if (text != null) {
                FadingText(
                    text = text,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Brand.textSecondary,
                )
            }
        }
        trailing?.invoke()
    }
}

/** Le même emplacement montre une roue tant que [busy] est vrai, et [idle] le reste du temps. */
@Composable
fun BusyMark(busy: Boolean, idle: @Composable () -> Unit = {}) =
    AnimatedContent(busy, transitionSpec = { Motion.swap() }, contentAlignment = Alignment.Center, label = "activité") {
        if (it) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp) else idle()
    }

/** Symbole posé sur une pastille de couleur. */
@Composable
fun IconTile(@DrawableRes icon: Int) = Tile { Icon(painterResource(icon), null, Modifier.size(22.dp)) }

@Composable
fun Tile(content: @Composable () -> Unit) = Surface(shape = Brand.tileShape, color = Brand.soft, contentColor = Brand.onSoft) {
    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { content() }
}

/** Choix en cours, que l'on touche pour en changer ; [description] dit ce que l'on choisit. */
@Composable
fun Chooser(@DrawableRes icon: Int, text: String, description: String, onClick: () -> Unit) {
    val interactions = rememberInteractions()
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .pressed(interactions, Press.BUTTON)
            .clip(Brand.tileShape)
            .background(LocalChip.current ?: Brand.soft)
            .clickable(interactions, LocalIndication.current, role = Role.DropdownList, onClick = onClick)
            .heightIn(min = 42.dp)
            .padding(start = 9.dp, end = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(icon, transitionSpec = { Motion.swap() }, label = "choix") { Icon(painterResource(it), null, Modifier.size(18.dp)) }
        FadingText(text, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall)
        Icon(painterResource(R.drawable.ic_expand), description, Modifier.size(18.dp))
    }
}

/** Choix exclusif entre quelques valeurs courtes : le repère glisse jusqu'à celle qu'on touche. */
@Composable
fun <T> Choices(choices: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    val mark = remember { SlidingMark() }
    val haptics = LocalHapticFeedback.current
    val current = choices.indexOf(selected)
    Row(
        Modifier.fillMaxWidth().background(Brand.page, Brand.plateShape).padding(4.dp)
            .slidingMark(mark, current, Brand.live, Brand.tileShape),
    ) {
        choices.forEachIndexed { index, choice ->
            val text = label(choice)
            val chosen = index == current
            val interactions = rememberInteractions()
            Box(
                modifier = Modifier
                    // Un mot prend deux fois la place d'un chiffre.
                    .weight(if (text.length > 1) 2f else 1f)
                    .markTarget(mark, index)
                    .clip(Brand.tileShape)
                    .toggleable(chosen, interactions, LocalIndication.current, role = Role.RadioButton) {
                        if (!chosen) haptics.picked()
                        onSelect(choice)
                    }
                    .pressed(interactions, Press.BUTTON)
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    modifier = Modifier.markInk(mark, current, index, Brand.onLive),
                    style = MaterialTheme.typography.labelLarge,
                    color = Brand.text,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Barre d'un écran secondaire : retour, titre éventuel et actions. */
@Composable
private fun TopBar(onBack: () -> Unit, title: String?, radius: Dp, actions: @Composable RowScope.() -> Unit) {
    val band = LocalBand.current
    Surface(
        // Prolongée par un bandeau, c'est lui qui dit où elle s'arrête.
        modifier = Modifier.fillMaxWidth().then(if (radius > 0.dp) Modifier.onSizeChanged { band?.height = it.height } else Modifier),
        shape = RoundedCornerShape(bottomStart = radius, bottomEnd = radius),
        color = Color.Transparent,
        contentColor = Brand.onHeader,
    ) {
        Row(
            modifier = Modifier
                .band(band, Brand.header)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                .heightIn(min = 64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
            Text(
                text = title.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).then(
                    if (title != null) Modifier.semantics { heading() } else Modifier.clearAndSetSemantics {},
                ),
            )
            actions()
        }
    }
}

/**
 * Étoile qui ajoute l'arrêt aux favoris, ou l'en retire. Ajoutée, elle se remplit depuis son centre et envoie
 * une onde ; retirée, elle se vide sans insister. Seul un changement l'anime, pas l'affichage de la liste.
 */
@Composable
fun Star(favorite: Boolean, color: Color = Brand.accent, onChange: () -> Unit) {
    val interactions = rememberInteractions()
    val haptics = LocalHapticFeedback.current
    val filled = remember { Animatable(if (favorite) 1f else 0f) }
    val wave = remember { Animatable(1f) }
    LaunchedEffect(favorite) {
        if (filled.targetValue == if (favorite) 1f else 0f) return@LaunchedEffect
        if (favorite) {
            launch {
                wave.snapTo(0f)
                wave.animateTo(1f, tween(Motion.SCREEN + Motion.MICRO, easing = LinearOutSlowInEasing))
            }
            filled.animateTo(1f, Motion.pop())
        } else {
            filled.animateTo(0f, Motion.value())
        }
    }
    IconToggleButton(
        checked = favorite,
        onCheckedChange = {
            haptics.toggled(it)
            onChange()
        },
        modifier = Modifier.pressed(interactions, Press.ICON).drawBehind {
            if (wave.value < 1f) {
                val radius = lerp(8.dp, 25.dp, wave.value).toPx()
                drawCircle(color, radius, alpha = 0.7f * (1f - wave.value), style = Stroke(lerp(5.dp, 1.dp, wave.value).toPx()))
            }
        },
        interactionSource = interactions,
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = LocalContentColor.current,
            checkedContentColor = LocalContentColor.current,
        ),
    ) {
        Box {
            Icon(
                painterResource(R.drawable.ic_star),
                stringResource(R.string.favorite),
                Modifier.graphicsLayer { alpha = ((1f - filled.value) / 0.3f).coerceIn(0f, 1f) },
            )
            Icon(
                painter = painterResource(R.drawable.ic_star_on),
                contentDescription = null,
                modifier = Modifier.graphicsLayer {
                    scaleX = filled.value
                    scaleY = filled.value
                },
                tint = color,
            )
        }
    }
}

@Composable
fun IconAction(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    val interactions = rememberInteractions()
    IconButton(onClick, Modifier.pressed(interactions, Press.ICON), interactionSource = interactions) { Icon(painterResource(icon), label) }
}

/** Agrandissement des pastilles : au-delà, elles prendraient la place des textes. */
val badgeScale: Float
    @Composable get() = LocalDensity.current.fontScale.coerceIn(1f, 1.3f)

/** Grande pastille d'une ligne, comme dans le widget : mode de transport et nom, sur sa couleur officielle. */
@Composable
fun LineTile(line: Line) {
    val spoken = LocalResources.current.spokenLine(line)
    val scale = badgeScale
    Column(
        modifier = Modifier
            .size(width = 50.dp * scale, height = 46.dp * scale)
            .background(Color(line.color), Brand.tileShape)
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
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    lines.forEach { LineBadge(it) }
}

/** Encadré coloré : une invitation ou ce qui manque pour profiter d'une fonction. */
@Composable
fun Notice(@DrawableRes icon: Int, title: String, text: String, actions: @Composable RowScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), Brand.cardShape, Brand.soft, Brand.onSoft) {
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
    color = Brand.textSecondary,
    textAlign = align,
    modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp),
)
