package com.azkar.ui.notifications

import com.azkar.domain.notifications.PrayerCalculationMethod
import com.azkar.domain.notifications.PrayerLocationSettings
import de.infix.testBalloon.framework.core.testSuite
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals

val LocationDetectorSuite by testSuite("IP location detection") {
    test("a coordinate-only response uses a readable label and UTC") {
        runTest {
            val engine = jsonEngine("""{"latitude":31.5,"longitude":35.1,"timezone":" "}""")
            engine.use {
                LocationDetector(testHttpClient(engine)).use { detector ->
                    assertEquals(
                        PrayerLocationSettings(
                            latitude = 31.5,
                            longitude = 35.1,
                            city = "Detected location",
                            zoneId = "UTC",
                            method = PrayerCalculationMethod.MUSLIM_WORLD_LEAGUE,
                            autoDetect = true,
                        ),
                        detector.detect(),
                    )
                    val request = engine.requestHistory.single()
                    assertEquals("https://ipapi.co/json/", request.url.toString())
                    assertEquals("Azkar-Desktop", request.headers[HttpHeaders.UserAgent])
                }
            }
        }
    }

    test("a provider refusal preserves the HTTP status in the failure") {
        runTest {
            jsonEngine("""{"error":true}""", HttpStatusCode.TooManyRequests).use { engine ->
                LocationDetector(testHttpClient(engine)).use { detector ->
                    val failure = runCatching { detector.detect() }.exceptionOrNull()
                    assertEquals(IllegalArgumentException::class.java, failure?.javaClass)
                    assertEquals("Location lookup failed (429)", failure?.message)
                }
            }
        }
    }
}
