package com.mrcuddle.novelai

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationPolicyTest {
    @Test
    fun novelAiNavigationStaysInWebView() {
        assertEquals(NavigationAction.ALLOW_IN_WEBVIEW,
            decideNavigation("https://novelai.net/stories", "https", true, false))
    }

    @Test
    fun embeddedHttpsDoesNotLaunchExternalBrowser() {
        assertEquals(NavigationAction.ALLOW_IN_WEBVIEW,
            decideNavigation("https://example.com/frame", "https", false, false))
        assertEquals(NavigationAction.ALLOW_IN_WEBVIEW,
            decideNavigation("https://example.com/frame", "https", false, true))
    }

    @Test
    fun externalTopLevelNavigationRequiresGesture() {
        assertEquals(NavigationAction.OPEN_EXTERNAL,
            decideNavigation("https://example.com", "https", true, true))
        assertEquals(NavigationAction.BLOCK,
            decideNavigation("https://example.com", "https", true, false))
    }

    @Test
    fun unsafeSchemesAndLookalikeHostsAreBlocked() {
        assertEquals(NavigationAction.BLOCK,
            decideNavigation("file:///etc/passwd", "file", false, true))
        assertEquals(NavigationAction.BLOCK,
            decideNavigation("https://novelai.net.example.com", "https", true, false))
        assertEquals(NavigationAction.BLOCK,
            decideNavigation("https://novelai.net@evil.example", "https", true, false))
    }
}
