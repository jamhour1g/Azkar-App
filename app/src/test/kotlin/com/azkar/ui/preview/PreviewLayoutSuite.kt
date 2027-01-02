package com.azkar.ui.preview

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import com.azkar.ui.theme.AZKAR_PREVIEW_CAPTURE_TAG
import com.github.takahirom.roborazzi.DefaultDesktopComposePreviewTester
import com.github.takahirom.roborazzi.DesktopComposePreviewTester
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.advanceMainClockFor
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat

/** Check one layout per preview function without recording or comparing images. */
@OptIn(ExperimentalRoborazziApi::class)
val PreviewLayoutSuite by testSuite("Desktop preview layouts") {
    val tester =
        DefaultDesktopComposePreviewTester(
            options =
                DesktopComposePreviewTester.Options(
                    scanOptions =
                        DesktopComposePreviewTester.Options.ScanOptions(
                            packages = listOf("com.azkar.ui"),
                            includePrivatePreviews = true,
                        ),
                ),
            capturer =
                DefaultDesktopComposePreviewTester.Capturer { parameter ->
                    setContent(parameter.content)
                    advanceMainClockFor(parameter)
                    onNodeWithTag(AZKAR_PREVIEW_CAPTURE_TAG, useUnmergedTree = true).assertIsDisplayed()
                },
        )
    val layouts = tester.testParameters().distinctBy { it.preview.declaringClass to it.preview.methodName }
    test("the scanner discovers desktop layouts") {
        assertThat(layouts).isNotEmpty()
    }
    for (layout in layouts) {
        test("${layout.preview.declaringClass}.${layout.preview.methodName}") {
            tester.test(layout)
        }
    }
}
