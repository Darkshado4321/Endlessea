package dev.endlesssea.app.ui.focus

import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationInstance
import androidx.compose.foundation.focusRestorer
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.ripple
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.navigation.LocalEsFormFactor
import dev.endlesssea.app.ui.motion.LocalAppMotion
import dev.endlesssea.app.ui.motion.MotionPolicy
import kotlinx.coroutines.delay

/**
 * ES-160 / ES-163 / ES-164 / ES-233 — focus D-pad visible partout hors
 * lecteur, retour de focus, mouvement réduit respecté.
 *
 * Mécanisme central : une [Indication] globale (fournie via
 * `LocalIndication` à la racine de MainActivity) qui délègue au ripple
 * historique et dessine un anneau de focus contrasté par-dessus. Tous les
 * `clickable`/`combinedClickable` à indication par défaut (accueil, fiche,
 * bibliothèque, explore, recherche, réglages, téléchargements…) deviennent
 * donc visiblement focalisables au D-pad sans modifier chaque écran. Les
 * composants Material 3 gardent leur propre couche d'état de focus.
 * Les cartes (indication `null` historique) utilisent [esFocusRing]:
 * anneau + léger zoom, coupé si mouvement réduit.
 *
 * L'anneau ne s'affiche qu'en entrée directionnelle (TV, clavier, D-pad
 * effectivement utilisé) : au tactile, aucun changement visuel.
 */

/** Classification pure des touches qui activent le mode directionnel. */
object EsInputLogic {
    private val DIRECTIONAL_KEYS = setOf(
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_TAB,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_PAGE_UP,
        KeyEvent.KEYCODE_PAGE_DOWN,
        KeyEvent.KEYCODE_MOVE_HOME,
        KeyEvent.KEYCODE_MOVE_END,
        KeyEvent.KEYCODE_BACK,
        KeyEvent.KEYCODE_ESCAPE,
    )

    fun isDirectionalKey(keyCode: Int): Boolean = keyCode in DIRECTIONAL_KEYS

    /**
     * Mode directionnel effectif : toujours sur TV / sans tactile avec
     * D-pad, sinon seulement après une vraie touche directionnelle, et
     * désactivé dès qu'un toucher survient sur un écran tactile.
     */
    fun keyboardActive(
        isTelevision: Boolean,
        hasTouchscreen: Boolean,
        hasDirectionalInput: Boolean,
        directionalKeySeen: Boolean,
    ): Boolean = isTelevision ||
        (hasDirectionalInput && !hasTouchscreen) ||
        directionalKeySeen
}

/** Dernier type d'entrée observé par l'activité (touche directionnelle vs toucher). */
object EsInputMode {
    var directionalKeySeen by mutableStateOf(false)
        private set

    fun onKeyEvent(keyCode: Int) {
        if (EsInputLogic.isDirectionalKey(keyCode)) directionalKeySeen = true
    }

    fun onTouchDown() {
        directionalKeySeen = false
    }
}

@Composable
fun rememberEsKeyboardActive(): Boolean {
    val formFactor = LocalEsFormFactor.current
    return EsInputLogic.keyboardActive(
        isTelevision = formFactor.isTelevision,
        hasTouchscreen = formFactor.hasTouchscreen,
        hasDirectionalInput = formFactor.hasDirectionalInput,
        directionalKeySeen = EsInputMode.directionalKeySeen,
    )
}

/**
 * Indication globale : ripple historique + anneau de focus. L'anneau est
 * dessiné en retrait (inset) pour ne jamais être rogné par un `clip`
 * parent, avec un voile léger pour rester lisible sur affiche claire
 * comme sombre.
 */
class EsFocusIndication(
    private val ringColor: Color,
    private val ringEnabled: Boolean,
    private val reducedMotion: Boolean,
) : Indication {

    @Composable
    override fun rememberUpdatedInstance(interactionSource: InteractionSource): IndicationInstance {
        val base = ripple().rememberUpdatedInstance(interactionSource)
        val instance = remember { EsFocusIndicationInstance(base) }
        instance.ringColor = ringColor
        instance.ringEnabled = ringEnabled
        instance.reducedMotion = reducedMotion
        LaunchedEffect(interactionSource) {
            interactionSource.interactions.collect { instance.onInteraction(it) }
        }
        return instance
    }

    private class EsFocusIndicationInstance(
        base: IndicationInstance,
    ) : DelegatingNode(), IndicationInstance, DrawModifierNode {

        // Délégation : le nœud ripple doit rester attaché (densité, etc.).
        private val baseNode = delegate(base)

        var ringColor: Color = Color.Unspecified
        var ringEnabled: Boolean = true
        var reducedMotion: Boolean = false
        private var focused by mutableStateOf(false)

        fun onInteraction(interaction: Interaction) {
            when (interaction) {
                is FocusInteraction.Focus -> focused = true
                is FocusInteraction.Unfocus -> focused = false
            }
        }

        override fun ContentDrawScope.draw() {
            with(baseNode) { draw() }
            if (!focused || !ringEnabled || ringColor == Color.Unspecified) return
            val stroke = (if (reducedMotion) 4.dp else 3.dp).toPx()
            val inset = stroke / 2f + 1.dp.toPx()
            val w = (size.width - inset * 2).coerceAtLeast(0f)
            val h = (size.height - inset * 2).coerceAtLeast(0f)
            if (w <= 0f || h <= 0f) return
            val corner = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            // Chantier F : halo sombre extérieur — l'anneau primaire
            // seul disparaissait sur affiche de même teinte/claire.
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.55f),
                topLeft = Offset(inset - stroke, inset - stroke),
                size = Size(w + stroke * 2, h + stroke * 2),
                cornerRadius = corner,
                style = Stroke(width = stroke),
            )
            drawRoundRect(
                color = ringColor.copy(alpha = 0.10f),
                topLeft = Offset(inset, inset),
                size = Size(w, h),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = ringColor,
                topLeft = Offset(inset, inset),
                size = Size(w, h),
                cornerRadius = corner,
                style = Stroke(width = stroke),
            )
        }
    }
}

/** Indication à fournir à la racine (couleur primaire du thème). */
@Composable
fun rememberEsFocusIndication(): Indication {
    val ringColor = MaterialTheme.colorScheme.primary
    val keyboardActive = rememberEsKeyboardActive()
    val reducedMotion = !LocalAppMotion.current.enabled
    return remember(ringColor, keyboardActive, reducedMotion) {
        EsFocusIndication(ringColor, keyboardActive, reducedMotion)
    }
}

/**
 * Anneau + zoom de focus pour les surfaces à indication `null` (cartes).
 * Mouvement réduit : aucun zoom, anneau plus épais, aucun délai.
 * À placer avant le `clickable`/`combinedClickable` dans la chaîne.
 */
fun Modifier.esFocusRing(cornerDp: Float = 18f): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val keyboardActive = rememberEsKeyboardActive()
    val formFactor = LocalEsFormFactor.current
    val motion = LocalAppMotion.current
    val show = focused && keyboardActive
    val scale by animateFloatAsState(
        targetValue = if (show) formFactor.focusScale(motion.enabled) else 1f,
        animationSpec = tween(motion.duration(MotionPolicy.PRESS)),
        label = "esFocusScale",
    )
    val ringColor = MaterialTheme.colorScheme.primary
    val reducedMotion = !motion.enabled
    Modifier
        .onFocusChanged { focused = it.hasFocus }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            if (!show) return@drawWithContent
            val stroke = (if (reducedMotion) 4.dp else 3.dp).toPx()
            val inset = stroke / 2f + 1.dp.toPx()
            val w = (size.width - inset * 2).coerceAtLeast(0f)
            val h = (size.height - inset * 2).coerceAtLeast(0f)
            if (w <= 0f || h <= 0f) return@drawWithContent
            val corner = CornerRadius(cornerDp.dp.toPx(), cornerDp.dp.toPx())
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.55f),
                topLeft = Offset(inset - stroke, inset - stroke),
                size = Size(w + stroke * 2, h + stroke * 2),
                cornerRadius = corner,
                style = Stroke(width = stroke),
            )
            drawRoundRect(
                color = ringColor.copy(alpha = 0.08f),
                topLeft = Offset(inset, inset),
                size = Size(w, h),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = ringColor,
                topLeft = Offset(inset, inset),
                size = Size(w, h),
                cornerRadius = corner,
                style = Stroke(width = stroke),
            )
        }
}

/**
 * Restauration de focus intra-écran (ES-233) : quand le focus quitte un
 * groupe (rangée/grille) vers le rail puis y revient, il retombe sur le
 * dernier élément focalisé du groupe plutôt qu'au début.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.esFocusRestorer(): Modifier = this.focusRestorer()

/**
 * Mémoire de focus inter-écrans (ES-233), logique pure bornée :
 * dernier élément focalisé par portée (destination), transformé en
 * restauration en attente quand la portée quitte la composition
 * (ouverture d'une fiche, changement d'onglet), consommé une seule fois
 * au retour. Aucune persistance, aucune donnée utilisateur.
 */
class EsFocusMemoryStore(private val capacity: Int = 32) {
    private val lastFocused = LinkedHashMap<String, String>()
    private val pendingRestore = LinkedHashMap<String, String>()

    @Synchronized
    fun recordFocus(scope: String, itemKey: String) {
        if (scope.isBlank() || itemKey.isBlank()) return
        lastFocused.remove(scope)
        lastFocused[scope] = itemKey
        trim(lastFocused)
    }

    @Synchronized
    fun onScopeDisposed(scope: String) {
        val item = lastFocused[scope] ?: return
        pendingRestore.remove(scope)
        pendingRestore[scope] = item
        trim(pendingRestore)
    }

    @Synchronized
    fun pendingFor(scope: String): String? = pendingRestore[scope]

    /** Vrai (une seule fois) si [itemKey] est la restauration attendue de [scope]. */
    @Synchronized
    fun consumeRestore(scope: String, itemKey: String): Boolean {
        if (pendingRestore[scope] != itemKey) return false
        pendingRestore.remove(scope)
        return true
    }

    @Synchronized
    fun hasAnyPending(): Boolean = pendingRestore.isNotEmpty()

    @Synchronized
    fun clearPending(scope: String) {
        pendingRestore.remove(scope)
    }

    @Synchronized
    fun lastFocusedFor(scope: String): String? = lastFocused[scope]

    private fun trim(map: LinkedHashMap<String, String>) {
        while (map.size > capacity.coerceAtLeast(1)) {
            map.remove(map.keys.first())
        }
    }
}

object EsFocusMemory {
    val store = EsFocusMemoryStore()
}

val LocalEsFocusScope = compositionLocalOf<String?> { null }

/**
 * Portée de focus d'une destination (identifiant stable de l'entrée de
 * pile de navigation, fourni par NavGraph). À la sortie de composition,
 * le dernier élément focalisé devient la restauration en attente ; elle
 * expire vite pour ne jamais voler le focus longtemps après le retour
 * (élément hors écran composé plus tard).
 */
@Composable
fun EsFocusScope(scopeId: String, content: @Composable () -> Unit) {
    DisposableEffect(scopeId) {
        onDispose { EsFocusMemory.store.onScopeDisposed(scopeId) }
    }
    LaunchedEffect(scopeId) {
        if (EsFocusMemory.store.pendingFor(scopeId) != null) {
            delay(2_500)
            EsFocusMemory.store.clearPending(scopeId)
        }
    }
    CompositionLocalProvider(LocalEsFocusScope provides scopeId, content = content)
}

/**
 * Élément mémorisable (carte, ligne) : enregistre le focus et le reprend
 * au retour dans la portée, uniquement en entrée directionnelle.
 * À placer avant le `clickable` dans la chaîne de modificateurs.
 */
fun Modifier.esFocusMemoryItem(itemKey: String?): Modifier = composed {
    val scope = LocalEsFocusScope.current
    if (scope == null || itemKey.isNullOrBlank()) return@composed Modifier
    val keyboardActive = rememberEsKeyboardActive()
    val requester = remember(scope, itemKey) { FocusRequester() }
    LaunchedEffect(scope, itemKey, keyboardActive) {
        if (!keyboardActive) return@LaunchedEffect
        if (EsFocusMemory.store.pendingFor(scope) != itemKey) return@LaunchedEffect
        // Laisser la grille/rangée restaurer son défilement et placer
        // l'élément avant de demander le focus.
        delay(80)
        if (EsFocusMemory.store.consumeRestore(scope, itemKey)) {
            runCatching { requester.requestFocus() }
        }
    }
    Modifier
        .focusRequester(requester)
        .onFocusChanged { state ->
            if (state.hasFocus) EsFocusMemory.store.recordFocus(scope, itemKey)
        }
}

/**
 * ES-160 : la touche Menu de la télécommande (ou du clavier) déclenche
 * l'appui long de l'élément focalisé — menus de cartes et de
 * téléchargements accessibles sans tactile. Sans effet si [onLongPress]
 * est null.
 */
fun Modifier.esMenuKeyLongPress(onLongPress: (() -> Unit)?): Modifier =
    if (onLongPress == null) {
        this
    } else {
        this.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.Menu) {
                onLongPress()
                true
            } else {
                false
            }
        }
    }

/**
 * Chantier F : appui long sur OK/Centre (télécommandes sans touche
 * Menu) = menu contextuel de l'élément focalisé. Le clic court reste
 * géré par le clickable ; le relâchement après appui long est consommé
 * pour ne pas valider en plus. Annulé par tout déplacement D-pad.
 */
fun Modifier.esCenterLongPress(onLongPress: (() -> Unit)?): Modifier =
    if (onLongPress == null) {
        this
    } else {
        this.composed {
            val machine = remember {
                dev.endlesssea.app.max13f.TvRemoteLogic.CenterLongPress()
            }
            Modifier.onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                val isCenter = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                    code == KeyEvent.KEYCODE_ENTER ||
                    code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                    code == KeyEvent.KEYCODE_BUTTON_A
                when {
                    !isCenter -> {
                        if (event.type == KeyEventType.KeyDown) machine.onMove()
                        false
                    }
                    event.type == KeyEventType.KeyDown -> {
                        if (machine.onDown(
                                event.nativeKeyEvent.eventTime,
                                event.nativeKeyEvent.repeatCount,
                            )
                        ) {
                            onLongPress()
                        }
                        false // laisser le clickable voir l'appui court
                    }
                    event.type == KeyEventType.KeyUp ->
                        machine.onUp(event.nativeKeyEvent.eventTime)
                    else -> false
                }
            }
        }
    }
