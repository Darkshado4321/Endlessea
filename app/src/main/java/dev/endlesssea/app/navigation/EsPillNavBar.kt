package dev.endlesssea.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Barre de navigation en pilule, aux proportions de la référence principale.
 *
 * §barre-de-reference — valeurs relevées directement dans les sources, et non
 * estimées à l'œil :
 *  - largeur 85 % de l'écran, centrée, et non pleine largeur ;
 *  - rayon 36, bordure 0,8 dp à 12 % d'opacité, ombre portée floutée sur 24
 *    avec un décalage vertical de 6 ;
 *  - fond `surfaceContainer` à 95 % d'opacité, ou 30 % en mode translucide ;
 *  - rangée haute de 52 dp, marge intérieure 10 × 4 ;
 *  - l'onglet actif occupe 2,4 fois la largeur d'un onglet inactif ; la
 *    transition dure 450 ms avec une courbe qui dépasse légèrement sa cible
 *    (0,34 ; 1,56 ; 0,64 ; 1,0), d'où l'effet de rebond ;
 *  - icône 20 dp, libellé 12 sp en demi-gras, écart de 8 dp ;
 *  - l'onglet actif prend la couleur primaire pleine, les autres restent sur
 *    `onSurface` à 60 %.
 */

/** Courbe de la référence : dépasse la cible puis revient. */
private val OvershootEasing: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1.0f)

private const val SELECTED_FLEX = 2.4f
private const val UNSELECTED_FLEX = 1.0f
private val BAR_HEIGHT = 52.dp
private val BAR_RADIUS = 36.dp
private val ITEM_RADIUS = 30.dp
private const val ANIM_MS = 450

/** Un onglet tel que la barre le consomme. */
data class PillNavItem(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector = icon,
    val onClick: () -> Unit,
)

@Composable
fun EsPillNavBar(
    items: List<PillNavItem>,
    selectedRoute: String?,
    modifier: Modifier = Modifier,
    translucent: Boolean = false,
    widthFraction: Float = 0.85f,
    bottomLift: Dp = 0.dp,
) {
    if (items.isEmpty()) return
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    val totalFlex = SELECTED_FLEX + UNSELECTED_FLEX * (items.size - 1)
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(BAR_RADIUS)

    Box(modifier.fillMaxWidth().padding(bottom = bottomLift), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.fillMaxWidth(widthFraction)) {
            val innerWidth = maxWidth - 20.dp // marge intérieure 10 de chaque côté
            Row(
                Modifier
                    .fillMaxWidth()
                    .shadow(elevation = 24.dp, shape = shape, clip = false)
                    .clip(shape)
                    .background(
                        scheme.surfaceContainer.copy(alpha = if (translucent) 0.30f else 0.95f),
                    )
                    .border(0.8.dp, scheme.onSurface.copy(alpha = 0.12f), shape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .height(BAR_HEIGHT),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val flex = if (selected) SELECTED_FLEX else UNSELECTED_FLEX
                    val target = innerWidth * (flex / totalFlex)
                    val animatedWidth by animateDpAsState(
                        targetValue = target,
                        animationSpec = tween(ANIM_MS, easing = OvershootEasing),
                        label = "largeur_onglet",
                    )
                    PillNavEntry(
                        item = item,
                        selected = selected,
                        modifier = Modifier
                            .width(animatedWidth)
                            .testTag("pill_nav_${item.route}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun PillNavEntry(
    item: PillNavItem,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val fg = if (selected) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.6f)
    Row(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(ITEM_RADIUS))
            .background(if (selected) scheme.primary else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = item.onClick,
            )
            .padding(horizontal = if (selected) 18.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) item.selectedIcon else item.icon,
            contentDescription = item.label,
            tint = fg,
            modifier = Modifier.size(20.dp),
        )
        // Le libellé n'apparaît que sur l'onglet actif, en glissant depuis la
        // gauche plutôt qu'en apparaissant d'un coup.
        AnimatedVisibility(
            visible = selected,
            enter = expandHorizontally(tween(ANIM_MS, easing = OvershootEasing)) +
                fadeIn(tween(300)),
            exit = shrinkHorizontally(tween(ANIM_MS, easing = OvershootEasing)) +
                fadeOut(tween(150)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(8.dp))
                Text(
                    item.label,
                    color = scheme.onPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
