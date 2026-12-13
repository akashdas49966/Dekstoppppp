package com.akash.desktopbrowser.viewmodel

import com.akash.desktopbrowser.model.BrowserTab

data class RendererTerminationMessages(
    val crashedMessage: String,
    val oomKilledMessage: String,
    val crashLoopMessage: String
)

object RendererRecoveryStateHelper {
    const val MAX_CONSECUTIVE_AUTO_CRASHES = 2

    fun onRendererTerminated(
        tab: BrowserTab,
        didCrash: Boolean,
        isActivityForeground: Boolean,
        messages: RendererTerminationMessages
    ): BrowserTab {
        val nextCrashCount = if (didCrash) {
            tab.consecutiveRendererCrashes + 1
        } else {
            tab.consecutiveRendererCrashes
        }
        val crashLoopReached = didCrash && nextCrashCount >= MAX_CONSECUTIVE_AUTO_CRASHES
        val msg = when {
            crashLoopReached -> messages.crashLoopMessage
            didCrash -> messages.crashedMessage
            else -> messages.oomKilledMessage
        }
        val deferRecovery = !isActivityForeground && !crashLoopReached
        return tab.copy(
            isLoading = false,
            progress = 0,
            isRendererUnresponsive = false,
            rendererTerminatedMessage = msg,
            consecutiveRendererCrashes = nextCrashCount,
            pendingRendererRecovery = deferRecovery
        )
    }

    fun onRendererResponsiveChanged(tab: BrowserTab, isUnresponsive: Boolean): BrowserTab {
        return tab.copy(isRendererUnresponsive = isUnresponsive)
    }

    fun onPageFinishedSuccessfully(tab: BrowserTab): BrowserTab {
        return tab.copy(
            isRendererUnresponsive = false,
            rendererTerminatedMessage = null,
            consecutiveRendererCrashes = 0,
            pendingRendererRecovery = false
        )
    }

    fun clearForManualReload(tab: BrowserTab): BrowserTab {
        return tab.copy(
            isLoading = true,
            progress = 10,
            errorMessage = null,
            sslErrorMessage = null,
            isRendererUnresponsive = false,
            rendererTerminatedMessage = null,
            pendingRendererRecovery = false,
            webViewGeneration = tab.webViewGeneration + 1
        )
    }
}
