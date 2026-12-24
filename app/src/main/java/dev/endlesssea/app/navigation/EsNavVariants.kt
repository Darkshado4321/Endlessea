package dev.endlesssea.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import dev.endlesssea.app.ui.components.esTabSemantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import dev.endlesssea.app.ui.focus.rememberEsKeyboardActive
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * §tranche2 (ES-042/043) — rendus des nouvelles variantes de navigation :
 * `docked_m3`, `orb_pill`, `liquid_glass`, `top_bar`, `drawer`
 * (`rail` réutilise `EsNavigationRail`). Toutes naviguent vers les mêmes
 * routes/onglets configurés (validation en amont par [validatedNavTabs]),
 * honorent libellés/marge/échelle/flottant quand c'est pertinent, et ne
 * touchent ni au graphe ni aux branches.
 */

private fun Modifier.barScaleLayer(scale: Float, floating: Boolean): Modifier =
    graphicsLayer {
        val s = if (floating) scale.coerceIn(0.8f, 1.6f) else 1f
        scaleX = s
        scaleY = s
    }

/** Dockée M3 : barre Material 3 pleine largeur, indicateur d'onglet actif. */
@Composable
internal fun DockedM3NavBar(
    items: List<PillNavItem>,
    selectedRoute: String?,
    labelMode: String,
    barScale: Float,
    plate: Color,
    modifier: Modifier = Modifier,
) {
    val params = navBarRenderParams("docked_m3", labelMode, floating = false)
    NavigationBar(
        modifier = modifier.fillMaxWidth()
            .height((64f * barScale.coerceIn(0.8f, 1.4f)).dp)
            .testTag("nav_docked_m3"),
        containerColor = if (plate != Color.Transparent) {
            plate
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        // L'appelant applique déjà navigationBarsPadding.
        windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) {
        items.forEach { item ->
            val selected = item.route == selectedRoute
            NavigationBarItem(
                selected = selected,
                onClick = item.onClick,
                icon = { Icon(item.icon, contentDescription = item.label) },
                label = if (params.showLabel(selected)) {
                    {
                        Text(
                            item.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                } else {
                    null
                },
                alwaysShowLabel = labelMode == "all",
                modifier = Modifier.testTag("nav_tab_${item.route}"),
            )
        }
    }
}

/** Orbe + pilule : l'onglet actif est une orbe relevée au-dessus de la pilule. */
@Composable
internal fun OrbPillNavBar(
    items: List<PillNavItem>,
    selectedRoute: String?,
    labelMode: String,
    marginDp: Int,
    barScale: Float,
    barLift: Int,
    floating: Boolean,
    translucent: Boolean,
    modifier: Modifier = Modifier,
) {
    val params = navBarRenderParams("orb_pill", labelMode, floating = floating)
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth()
            .padding(
                horizontal = if (floating) marginDp.coerceIn(0, 64).dp else 0.dp,
                vertical = 6.dp,
            )
            .padding(bottom = if (floating) barLift.coerceAtLeast(0).dp else 0.dp)
            .barScaleLayer(barScale, floating)
            .testTag("nav_orb_pill"),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .fillMaxWidth(params.widthFraction)
                .shadow(if (floating) 10.dp else 0.dp, RoundedCornerShape(32.dp))
                .clip(RoundedCornerShape(32.dp))
                .background(
                    scheme.surfaceContainerHigh.copy(
                        alpha = if (translucent && floating) 0.88f else 0.98f,
                    ),
                )
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(32.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = item.route == selectedRoute
                Column(
                    Modifier.widthIn(min = 52.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .esTabSemantics(item.label, selected, item.onClick)
                        .clickable(onClick = item.onClick)
                        .padding(vertical = 2.dp)
                        .testTag("nav_tab_${item.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.offset(y = if (selected) (-8).dp else 0.dp)
                            .size(if (selected) 48.dp else 40.dp)
                            .shadow(if (selected) 8.dp else 0.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                if (selected) scheme.primary else Color.Transparent,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            item.icon, contentDescription = item.label,
                            tint = if (selected) {
                                scheme.onPrimary
                            } else {
                                scheme.onSurface.copy(alpha = 0.75f)
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (params.showLabel(selected)) {
                        Text(
                            item.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.primary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Liquide verre : pilule translucide à bordure dégradée et reflet supérieur.
 * Pas de blur plein écran permanent : la translucidité + le dégradé donnent
 * l'effet verre sans coût GPU continu.
 */
@Composable
internal fun LiquidGlassNavBar(
    items: List<PillNavItem>,
    selectedRoute: String?,
    labelMode: String,
    marginDp: Int,
    barScale: Float,
    barLift: Int,
    floating: Boolean,
    translucent: Boolean,
    modifier: Modifier = Modifier,
) {
    val params = navBarRenderParams("liquid_glass", labelMode, floating = floating)
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (floating) 30.dp else 0.dp)
    Row(
        modifier = modifier.fillMaxWidth()
            .padding(
                horizontal = if (floating) marginDp.coerceIn(0, 64).dp else 0.dp,
                vertical = 6.dp,
            )
            .padding(bottom = if (floating) barLift.coerceAtLeast(0).dp else 0.dp)
            .barScaleLayer(barScale, floating)
            .testTag("nav_liquid_glass"),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .fillMaxWidth(params.widthFraction)
                .shadow(if (floating) 14.dp else 0.dp, shape)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            scheme.surfaceContainerHigh.copy(
                                alpha = if (translucent) 0.62f else 0.94f,
                            ),
                            scheme.surfaceContainer.copy(
                                alpha = if (translucent) 0.78f else 0.98f,
                            ),
                        ),
                    ),
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.55f),
                            scheme.primary.copy(alpha = 0.35f),
                            Color.White.copy(alpha = 0.12f),
                        ),
                    ),
                    shape,
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { item ->
                    val selected = item.route == selectedRoute
                    Row(
                        Modifier.widthIn(min = if (selected) 72.dp else 52.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                if (selected) {
                                    Brush.horizontalGradient(
                                        listOf(
                                            scheme.primary.copy(alpha = 0.92f),
                                            scheme.secondary.copy(alpha = 0.85f),
                                        ),
                                    )
                                } else {
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, Color.Transparent),
                                    )
                                },
                            )
                            .esTabSemantics(item.label, selected, item.onClick)
                        .clickable(onClick = item.onClick)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("nav_tab_${item.route}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            item.icon, contentDescription = item.label,
                            tint = if (selected) {
                                scheme.onPrimary
                            } else {
                                scheme.onSurface.copy(alpha = 0.85f)
                            },
                            modifier = Modifier.size(22.dp),
                        )
                        if (params.showLabel(selected)) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                item.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) scheme.onPrimary else scheme.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Barre haute : pilule d'onglets sous la barre d'état, défilable si besoin. */
@Composable
internal fun TopNavBar(
    items: List<PillNavItem>,
    selectedRoute: String?,
    labelMode: String,
    marginDp: Int,
    barScale: Float,
    translucent: Boolean,
    modifier: Modifier = Modifier,
) {
    val params = navBarRenderParams("top_bar", labelMode)
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = marginDp.coerceIn(0, 64).dp, vertical = 6.dp)
            .barScaleLayer(barScale, floating = true)
            .testTag("nav_top_bar"),
        horizontalArrangement = Arrangement.Center,
    ) {
        Row(
            Modifier.shadow(8.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(
                    scheme.surfaceContainerHigh.copy(
                        alpha = if (translucent) 0.90f else 0.98f,
                    ),
                )
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(26.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = item.route == selectedRoute
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp))
                        .background(if (selected) scheme.primary else Color.Transparent)
                        .esTabSemantics(item.label, selected, item.onClick)
                        .clickable(onClick = item.onClick)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("nav_tab_${item.route}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        item.icon, contentDescription = item.label,
                        tint = if (selected) scheme.onPrimary else scheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                    if (params.showLabel(selected)) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            item.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) scheme.onPrimary else scheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tiroir : bouton flottant + panneau latéral listant les mêmes onglets
 * configurés. Navigation réelle (mêmes routes/branches), fermeture au choix
 * ou au toucher du voile. Le panneau est un overlay borné, pas un graphe
 * de navigation parallèle.
 */
@Composable
internal fun DrawerNav(
    items: List<PillNavItem>,
    selectedRoute: String?,
    labelMode: String,
    barLift: Int,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    // ES-160 : Retour ferme le tiroir ; à l'ouverture au D-pad, le focus
    // entre dans le panneau (onglet actif) au lieu de rester sur le bouton.
    androidx.activity.compose.BackHandler(enabled = open) { open = false }
    val keyboardActive = rememberEsKeyboardActive()
    val drawerFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(open, keyboardActive) {
        if (open && keyboardActive) {
            kotlinx.coroutines.delay(80)
            runCatching { drawerFocusRequester.requestFocus() }
        }
    }
    val params = navBarRenderParams("drawer", labelMode)
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().testTag("nav_drawer")) {
        if (open) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    // Voile tactile uniquement : jamais un piège de focus D-pad.
                    .focusProperties { canFocus = false }
                    .clickable { open = false },
            )
            Surface(
                modifier = Modifier.align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(288.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                color = scheme.surfaceContainerLow,
                contentColor = scheme.onSurface,
                shadowElevation = 16.dp,
            ) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Endless Sea",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Box(
                            Modifier.size(48.dp).clip(CircleShape)
                                .clearAndSetSemantics {
                                    contentDescription = "Fermer"
                                    role = Role.Button
                                    onClick { open = false; true }
                                }
                                .clickable { open = false },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    items.forEach { item ->
                        val selected = item.route == selectedRoute
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) {
                                        scheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .then(
                                    if (selected) {
                                        Modifier.focusRequester(drawerFocusRequester)
                                    } else {
                                        Modifier
                                    },
                                )
                                .esTabSemantics(item.label, selected) {
                                    open = false
                                    item.onClick()
                                }
                                .clickable {
                                    open = false
                                    item.onClick()
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp)
                                .testTag("nav_drawer_${item.route}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                item.icon, contentDescription = item.label,
                                tint = if (selected) {
                                    scheme.onPrimaryContainer
                                } else {
                                    scheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(22.dp),
                            )
                            if (params.showLabel(selected)) {
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    item.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Medium
                                    },
                                    color = if (selected) {
                                        scheme.onPrimaryContainer
                                    } else {
                                        scheme.onSurface
                                    },
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        // Bouton d'ouverture, toujours accessible (pas de barre basse).
        Box(
            Modifier.align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, bottom = (16 + barLift.coerceAtLeast(0)).dp)
                .size(56.dp)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(scheme.primary)
                .clearAndSetSemantics {
                    contentDescription = "Menu de navigation"
                    role = Role.Button
                    onClick { open = !open; true }
                }
                .clickable { open = !open }
                .testTag("nav_drawer_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (open) Icons.Filled.Close else Icons.Filled.Menu,
                contentDescription = null,
                tint = scheme.onPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
