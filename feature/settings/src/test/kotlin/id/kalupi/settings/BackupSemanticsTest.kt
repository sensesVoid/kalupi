package id.kalupi.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import id.kalupi.data.backup.BackupRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.design.KalupiTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupSemanticsTest {

    @get:Rule val compose = createComposeRule()

    private val clock = Clock.fixed(Instant.parse("2026-12-20T08:00:00Z"), ZoneOffset.UTC)
    private val scopes = mutableListOf<CoroutineScope>()
    private lateinit var db: KalupiDatabase
    private lateinit var viewModel: BackupViewModel

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        viewModel = BackupViewModel(
            backupRepository = BackupRepository(db, clock),
            contentResolver = RuntimeEnvironment.getApplication().contentResolver,
            clock = clock,
            scope = scope,
        )
    }

    @After fun tearDown() {
        scopes.forEach { it.cancel() }
        db.close()
    }

    @Test fun `backup fields are labelled and the restore confirmation gates the replace`() {
        var hostActivity: Activity? = null
        compose.setContent {
            hostActivity = androidx.compose.ui.platform.LocalContext.current as? Activity
            KalupiTheme { BackupScreen(viewModel) {} }
        }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Create a backup").fetchSemanticsNodes().isNotEmpty()
        }

        // One-time warning and its acknowledgement.
        compose.onNodeWithText("If you lose this passphrase, nobody can recover your backup", substring = true)
            .assertIsDisplayed()
        val warningHeading = compose.onNodeWithText("Keep your passphrase safe").fetchSemanticsNode()
        assertTrue(isHeading(warningHeading.config))

        // Passphrase fields carry labels; Create stays gated until acknowledged and filled.
        compose.onNodeWithText("Passphrase").assertIsDisplayed()
        // Second field sits below the test window's fold in the scroll column.
        assertTrue(compose.onAllNodesWithText("Confirm passphrase").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText("Create backup").assertIsNotEnabled()

        // Picking a backup file goes through the SAF launcher; deliver its result back
        // to the activity so the restore half of the screen appears.
        clickSemantics(compose.onNodeWithText("Choose backup file"))
        val activity = hostActivity!!
        val started = shadowOf(activity).peekNextStartedActivityForResult()
        assertTrue("expected a SAF picker request", started != null)
        val uri = Uri.parse("content://test/backup.kalupi")
        shadowOf(activity).receiveResult(started!!.intent, Activity.RESULT_OK, Intent().setData(uri))

        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Backup passphrase").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(compose.onAllNodesWithText("Backup passphrase").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText("Restore backup").assertIsNotEnabled()

        // Fields in layout order: export passphrase, its confirmation, restore passphrase.
        compose.onAllNodes(hasSetTextAction())[2].performTextInput("the passphrase")
        compose.onNodeWithText("Restore backup").assertIsEnabled()
        clickSemantics(compose.onNodeWithText("Restore backup"))

        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("This replaces everything on this device", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Restore this backup?").assertIsDisplayed()
        compose.onNodeWithText("This replaces everything on this device", substring = true).assertIsDisplayed()
        val restoreButton = compose.onNodeWithText("Restore")
        restoreButton.assertIsDisplayed().assertIsEnabled()
        assertEquals(Role.Button, runCatching { restoreButton.fetchSemanticsNode().config[SemanticsProperties.Role] }.getOrNull())
        compose.onNodeWithText("Cancel").assertIsDisplayed()
    }

    // Invoke a button's OnClick semantics action: the scroll column puts it below
    // the test window's fold, where injected touches would miss.
    private fun clickSemantics(node: androidx.compose.ui.test.SemanticsNodeInteraction) {
        node.fetchSemanticsNode().config[SemanticsActions.OnClick].action?.invoke()
    }

    private fun isHeading(config: androidx.compose.ui.semantics.SemanticsConfiguration): Boolean =
        runCatching { config[SemanticsProperties.Heading]; true }.getOrDefault(false)
}
