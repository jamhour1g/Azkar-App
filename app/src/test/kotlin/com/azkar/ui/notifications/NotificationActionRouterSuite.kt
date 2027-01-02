package com.azkar.ui.notifications

import de.infix.testBalloon.framework.core.testSuite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

val NotificationActionRouterSuite by testSuite("Notification action routing") {
    test("the window is shown before a live navigation action") {
        val router = NotificationActionRouter()
        val calls = mutableListOf<Pair<String, NotificationAction>>()
        router.setBeforeNavigate { calls += "show" to it }

        router.dispatch(NotificationAction.OpenApp)
        router.setNavigator { calls += "navigate" to it }
        router.dispatch(NotificationAction.PrayerTimes)

        assertEquals(
            listOf(
                "show" to NotificationAction.OpenApp,
                "show" to NotificationAction.PrayerTimes,
                "navigate" to NotificationAction.PrayerTimes,
            ),
            calls,
        )
    }

    test("a passage from the launcher is consumed once when navigation is available") {
        val router = NotificationActionRouter()
        val actions = mutableListOf<NotificationAction>()
        router.initialPassage = 42L
        router.setBeforeNavigate { error("The launcher has already opened the window") }

        router.setNavigator { actions += it }
        router.setNavigator { actions += it }

        assertEquals(listOf(NotificationAction.Remembrance(42L)), actions)
        assertNull(router.initialPassage)
    }

    test("favoriting a passage informs the library without moving the window or navigation") {
        val router = NotificationActionRouter()
        val favorites = mutableListOf<Pair<Long, Boolean>>()
        router.setBeforeNavigate { error("Favoriting must not move the window") }
        router.setNavigator { error("Favoriting must not navigate") }
        router.setFavoriteListener { id, favorite -> favorites += id to favorite }

        router.dispatchFavoriteChanged(42L, true)
        router.dispatchFavoriteChanged(42L, false)

        assertEquals(listOf(42L to true, 42L to false), favorites)
    }
}
