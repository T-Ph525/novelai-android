package com.mrcuddle.novelai

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationPolicyTest {
    @Test fun trustedLoginAndReturnStayInWebView() {
        assertEquals(NavigationAction.ALLOW_IN_WEBVIEW, decideNavigation("https://novelai.net/stories", "https", true, false))
        assertEquals(NavigationAction.ALLOW_IN_WEBVIEW, decideNavigation("https://account.novelai.net/", "https", true, false))
    }

    @Test fun externalRedirectOffersHelpButDoesNotOpenItsUrl() {
        assertEquals(NavigationAction.SHOW_SIGN_IN_HELP, decideNavigation("https://example.org/login", "https", true, false))
        assertEquals(NavigationAction.SHOW_SIGN_IN_HELP, decideNavigation("https://novelai.net.example.org/", "https", true, false))
        assertEquals(NavigationAction.SHOW_SIGN_IN_HELP, decideNavigation("https://user@novelai.net/", "https", true, false))
        assertEquals(NavigationAction.SHOW_SIGN_IN_HELP, decideNavigation("https://novelai.net:444/", "https", true, false))
    }

    @Test fun intentionallyTappedExternalLinksStillOpen() {
        assertEquals(NavigationAction.OPEN_EXTERNAL, decideNavigation("https://example.org/", "https", true, true))
        assertEquals(NavigationAction.OPEN_EXTERNAL, decideNavigation("mailto:help@example.org", "mailto", true, true))
    }

    @Test fun subframesNeverLaunchExternalAppsOrSignInHelp() {
        assertEquals(NavigationAction.ALLOW_IN_WEBVIEW, decideNavigation("https://example.org/", "https", false, false))
        assertEquals(NavigationAction.BLOCK, decideNavigation("http://example.org/", "http", false, true))
    }

    @Test fun unsafeSchemesAreNotPassedToAnotherApp() {
        assertEquals(NavigationAction.BLOCK, decideNavigation("intent://example.org/", "intent", true, false))
        assertEquals(NavigationAction.BLOCK, decideNavigation("file:///etc/hosts", "file", true, true))
    }
}
