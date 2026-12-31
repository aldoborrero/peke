package dev.aldoborrero.peke.ui.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.tv.material3.Text
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The kid's pages follow what is known about the user after they were first drawn: right after setup the pages can
 * open before the kid's profile is read (spec 012)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KidPagesTest {
    @get:Rule
    val rule = createComposeRule()

    private var route by mutableStateOf(KidPagesRoute.WAIT)
    private var launchRules = 0

    private fun setContent() {
        val backStack = mutableStateListOf<Destination>(Destination.Home())
        rule.setContent {
            KidPages(
                backStack = backStack,
                onBack = {},
                route = route,
                contentKey = { it.toString() },
                onLaunchRule = { launchRules++ },
            ) { Text("home") }
        }
    }

    @Test
    fun `pages first drawn while waiting show once the user is known to be a kid`() {
        setContent()
        rule.onNodeWithText("home").assertDoesNotExist()

        route = KidPagesRoute.SHOW
        rule.onNodeWithText("home").assertExists()
    }

    @Test
    fun `pages first drawn while waiting go to the launch rule once the user is known not to be a kid`() {
        setContent()
        rule.waitForIdle()
        assertEquals(0, launchRules)

        route = KidPagesRoute.LAUNCH_RULE
        rule.waitForIdle()
        assertEquals(1, launchRules)
        rule.onNodeWithText("home").assertDoesNotExist()
    }

    @Test
    fun `a new page replaces the last one with a short fade, not Nav3's long one`() {
        val backStack = mutableStateListOf<Destination>(Destination.Home())
        val series = Destination.MediaItem(itemId = java.util.UUID.randomUUID(), type = BaseItemKind.SERIES)
        route = KidPagesRoute.SHOW
        rule.setContent {
            KidPages(
                backStack = backStack,
                onBack = { backStack.removeAt(backStack.lastIndex) },
                route = route,
                contentKey = { it.toString() },
                onLaunchRule = {},
            ) { Text(if (it is Destination.Home) "home" else "series") }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false

        rule.runOnIdle { backStack.add(series) }
        val pushed = framesUntilGone("home")
        assertTrue("the last page left after $pushed ms", pushed <= FADE_BOUND)
        rule.onNodeWithText("series").assertExists()

        rule.runOnIdle { backStack.removeAt(backStack.lastIndex) }
        val popped = framesUntilGone("series")
        assertTrue("the page left after $popped ms", popped <= FADE_BOUND)
        rule.onNodeWithText("home").assertExists()
    }

    private var allowed by mutableStateOf(false)
    private val stack = mutableStateListOf<Destination>(Destination.Home(), Destination.Search("query"))
    private var searchDrawn = false

    private fun showStack() {
        rule.setContent {
            KidPages(
                backStack = stack,
                onBack = { stack.removeAt(stack.lastIndex) },
                route = route,
                contentKey = { it.toString() },
                onLaunchRule = { launchRules++ },
                searchAllowed = allowed,
            ) {
                when (it) {
                    is Destination.Home -> {
                        Text("home")
                    }

                    is Destination.Search -> {
                        searchDrawn = true
                        Text("results")
                    }

                    else -> {
                        Text("detail")
                    }
                }
            }
        }
    }

    @Test
    fun `restored search waits for permission and never draws when denied`() {
        showStack()
        rule.waitForIdle()
        assertEquals(2, stack.size)
        route = KidPagesRoute.SHOW
        rule.onNodeWithText("home").assertExists()
        assertTrue(!searchDrawn)
        assertEquals(1, stack.size)
        assertEquals(0, launchRules)
    }

    @Test
    fun `a denied search restored on its own falls back to one home`() {
        stack.removeAt(0)
        route = KidPagesRoute.SHOW
        showStack()
        rule.onNodeWithText("home").assertExists()
        assertTrue(stack.single() is Destination.Home)
        assertTrue(!searchDrawn)
    }

    @Test
    fun `allowed search disappears on revocation and does not reopen on grant`() {
        showStack()
        rule.waitForIdle()
        rule.runOnIdle {
            allowed = true
            route = KidPagesRoute.SHOW
        }
        rule.onNodeWithText("results").assertExists()
        allowed = false
        rule.onNodeWithText("results").assertDoesNotExist()
        rule.onNodeWithText("home").assertExists()
        allowed = true
        rule.waitForIdle()
        assertTrue(stack.single() is Destination.Home)
    }

    @Test
    fun `revocation under a detail keeps it and Back skips search`() {
        allowed = true
        route = KidPagesRoute.SHOW
        stack.add(Destination.MediaItem(java.util.UUID.randomUUID(), BaseItemKind.MOVIE))
        showStack()
        rule.waitForIdle()
        allowed = false
        rule.onNodeWithText("detail").assertExists()
        rule.runOnIdle { stack.removeAt(stack.lastIndex) }
        rule.onNodeWithText("home").assertExists()
        assertTrue(!searchDrawn)
    }

    /** Milliseconds of frames until no node shows [text], up to a second */
    private fun framesUntilGone(text: String): Long {
        var elapsed = 0L
        while (elapsed < 1_000 && rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()) {
            rule.mainClock.advanceTimeByFrame()
            elapsed += 16
        }
        return elapsed
    }

    private companion object {
        /** The short fade and a few frames of slack, well short of Nav3's 700 ms */
        const val FADE_BOUND = KID_PAGES_FADE_MILLIS + 100L
    }
}
