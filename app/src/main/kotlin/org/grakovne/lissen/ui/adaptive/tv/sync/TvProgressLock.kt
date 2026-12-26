package org.grakovne.lissen.ui.adaptive.tv.sync

import kotlinx.coroutines.sync.Mutex

/**
 * One TV-side progress change at a time: "replace with the server" and the long-press
 * progress actions take turns, so neither reads the server while the other writes.
 */
internal val tvProgressLock = Mutex()
