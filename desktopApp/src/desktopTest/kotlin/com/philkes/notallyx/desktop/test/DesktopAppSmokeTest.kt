package com.philkes.notallyx.desktop.test

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import com.philkes.notallyx.Res
import com.philkes.notallyx.core.ui.views.TestTags
import com.philkes.notallyx.empty_list
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopAppSmokeTest : DesktopComposeUiTestBase() {

    @Test
    fun launchApp_displaysEmptyNotes() = runDesktopAppTest {
        onNodeWithTag(TestTags.EMPTY_NOTES).assertIsDisplayed()
        onNodeWithContentDescriptionRes(Res.string.empty_list).assertIsDisplayed()
    }
}
