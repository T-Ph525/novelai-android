package com.mrcuddle.novelai

internal enum class NavigationAction {
    ALLOW_IN_WEBVIEW, OPEN_EXTERNAL, SHOW_SIGN_IN_HELP, BLOCK
}

internal fun trusted(url: String): Boolean {
    val uri = try {
        java.net.URI(url)
    } catch (_: java.net.URISyntaxException) {
        return false
    }
    val host = uri.host?.lowercase() ?: return false
    return uri.scheme == "https" && uri.rawUserInfo == null &&
        (uri.port == -1 || uri.port == 443) &&
        (host == "novelai.net" || host.endsWith(".novelai.net"))
}

internal fun decideNavigation(
    url: String,
    scheme: String?,
    isMainFrame: Boolean,
    hasGesture: Boolean
): NavigationAction = when {
    trusted(url) -> NavigationAction.ALLOW_IN_WEBVIEW
    !isMainFrame -> if (scheme == "https") NavigationAction.ALLOW_IN_WEBVIEW else NavigationAction.BLOCK
    hasGesture && scheme in setOf("https", "http", "mailto", "tel") -> NavigationAction.OPEN_EXTERNAL
    !hasGesture && scheme in setOf("https", "http") -> NavigationAction.SHOW_SIGN_IN_HELP
    else -> NavigationAction.BLOCK
}
