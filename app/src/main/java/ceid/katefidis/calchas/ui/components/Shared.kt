package ceid.katefidis.calchas.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/** The scopes a shared element needs; null where there is no shared transition (two-pane layout, tests). */
class SharedScopes(val transition: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

/** Provided by the main screen while a shared element transition is possible. */
val LocalSharedScopes = compositionLocalOf<SharedScopes?> { null }

/** Marks an element that morphs between a list and the person details (container transform). */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedElement(key: String?): Modifier {
    val scopes = LocalSharedScopes.current
    if (scopes == null || key == null) return this
    return with(scopes.transition) {
        this@sharedElement.sharedElement(rememberSharedContentState(key), scopes.visibility)
    }
}

/** Like [sharedElement] for content that changes size, such as a name in a different text style. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedBounds(key: String?): Modifier {
    val scopes = LocalSharedScopes.current
    if (scopes == null || key == null) return this
    return with(scopes.transition) {
        this@sharedBounds.sharedBounds(
            rememberSharedContentState(key), scopes.visibility,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(),
        )
    }
}
