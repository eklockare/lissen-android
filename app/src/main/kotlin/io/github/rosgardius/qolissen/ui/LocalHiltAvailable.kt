package io.github.rosgardius.qolissen.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * False where there is no Hilt to give the fork's view models: upstream's instrumented tests show its composables in a
 * plain activity, with the view models they know passed in. What the fork adds to them is left out there.
 */
val LocalHiltAvailable = staticCompositionLocalOf { true }
