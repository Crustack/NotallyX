package com.philkes.notallyx.desktop.screenshot

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.philkes.notallyx.Res
import com.philkes.notallyx.checkbox
import com.philkes.notallyx.core.preference.Theme
import com.philkes.notallyx.core.ui.components.DeviceFrame
import com.philkes.notallyx.core.ui.components.NoteCardDisplayConfig
import com.philkes.notallyx.core.ui.extensions.toAnnotatedString
import com.philkes.notallyx.core.ui.theme.NotallyXTheme
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Color as NoteColor
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.edit
import com.philkes.notallyx.feature.editor.screens.EditNoteScreen
import com.philkes.notallyx.feature.editor.screens.EditNoteState
import com.philkes.notallyx.feature.main.routes.notes.NotesScreen
import com.philkes.notallyx.feature.main.routes.notes.NotesUiState
import com.philkes.notallyx.feature.sync.ConnectionTestState
import com.philkes.notallyx.feature.sync.SyncBackendType
import com.philkes.notallyx.feature.sync.SyncSettingsScreen
import com.philkes.notallyx.feature.sync.SyncSettingsUiState
import com.philkes.notallyx.feature.sync.SyncStatus
import java.io.File
import java.nio.file.Files
import java.util.Date
import org.assertj.core.api.Assertions.assertThat
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test

/**
 * Generates deterministic promotional Desktop screenshots for the VitePress documentation site.
 *
 * When invoked via `:desktopApp:copyDesktopScreenshotsToDocumentation`, outputs directly to
 * `documentation/public/generated/screenshots/desktop`. During regular `:desktopApp:desktopTest`
 * runs, renders into a temporary directory and asserts non-empty valid PNG output.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
class DesktopDocsScreenshotGeneratorTest {

    @Test
    fun generatePromotionalDesktopScreenshots() {
        val outputDir =
            System.getProperty("notallyx.desktop.screenshots.outputDir")
                ?.takeIf { it.isNotBlank() }
                ?.let { File(it) }
                ?: Files.createTempDirectory("notallyx-desktop-docs-screenshots").toFile()

        val androidHeroOutputDir =
            System.getProperty("notallyx.android.hero.screenshots.outputDir")
                ?.takeIf { it.isNotBlank() }
                ?.let { File(it) } ?: outputDir

        outputDir.mkdirs()
        androidHeroOutputDir.mkdirs()

        renderPng(File(outputDir, "DesktopNotesOverviewLight.png"), width = 1280, height = 760) {
            NotallyXTheme(theme = Theme.LIGHT) { DesktopOverviewShowcase() }
        }
        renderPng(File(outputDir, "DesktopNotesOverviewDark.png"), width = 1280, height = 760) {
            NotallyXTheme(theme = Theme.DARK) { DesktopOverviewShowcase() }
        }
        renderPng(File(outputDir, "DesktopSyncLight.png"), width = 1100, height = 760) {
            NotallyXTheme(theme = Theme.LIGHT) { DesktopSyncShowcase() }
        }
        renderPng(File(outputDir, "DesktopSyncDark.png"), width = 1100, height = 760) {
            NotallyXTheme(theme = Theme.DARK) { DesktopSyncShowcase() }
        }

        val heroModifier =
            Modifier.fillMaxSize().padding(start = 6.dp, top = 6.dp, end = 10.dp, bottom = 6.dp)
        renderPng(
            File(androidHeroOutputDir, "Hero_01_GridOverviewLight.png"),
            width = 880,
            height = 1720,
            density = 2f,
        ) {
            NotallyXTheme(theme = Theme.LIGHT) {
                DeviceFrame(modifier = heroModifier, shadowElevation = 0.dp) {
                    AndroidGridOverviewShowcase()
                }
            }
        }
        renderPng(
            File(androidHeroOutputDir, "Hero_01_GridOverviewDark.png"),
            width = 880,
            height = 1720,
            density = 2f,
        ) {
            NotallyXTheme(theme = Theme.SUPER_DARK) {
                DeviceFrame(
                    modifier = heroModifier,
                    statusBarColor = Color.Black,
                    statusBarContentColor = Color.White,
                    shadowElevation = 0.dp,
                ) {
                    AndroidGridOverviewShowcase()
                }
            }
        }
        renderPng(
            File(androidHeroOutputDir, "Hero_02_RichTextLight.png"),
            width = 880,
            height = 1720,
            density = 2f,
        ) {
            NotallyXTheme(theme = Theme.LIGHT) {
                DeviceFrame(modifier = heroModifier, shadowElevation = 0.dp) {
                    AndroidRichTextEditorShowcase()
                }
            }
        }
        renderPng(
            File(androidHeroOutputDir, "Hero_02_RichTextDark.png"),
            width = 880,
            height = 1720,
            density = 2f,
        ) {
            NotallyXTheme(theme = Theme.SUPER_DARK) {
                DeviceFrame(
                    modifier = heroModifier,
                    statusBarColor = Color.Black,
                    statusBarContentColor = Color.White,
                    shadowElevation = 0.dp,
                ) {
                    AndroidRichTextEditorShowcase()
                }
            }
        }

        val expectedDesktopFiles =
            listOf(
                "DesktopNotesOverviewLight.png",
                "DesktopNotesOverviewDark.png",
                "DesktopSyncLight.png",
                "DesktopSyncDark.png",
            )
        expectedDesktopFiles.forEach { fileName ->
            val file = File(outputDir, fileName)
            assertThat(file).exists()
            assertThat(file.length()).isGreaterThan(10_000L)
        }
        val expectedHeroFiles =
            listOf(
                "Hero_01_GridOverviewLight.png",
                "Hero_01_GridOverviewDark.png",
                "Hero_02_RichTextLight.png",
                "Hero_02_RichTextDark.png",
            )
        expectedHeroFiles.forEach { fileName ->
            val file = File(androidHeroOutputDir, fileName)
            assertThat(file).exists()
            assertThat(file.length()).isGreaterThan(10_000L)
        }
    }

    private fun renderPng(
        targetFile: File,
        width: Int,
        height: Int,
        density: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        val scene = ImageComposeScene(width = width, height = height, density = Density(density))
        try {
            scene.setContent(content)
            // Render two frames so layout and initial animations settle cleanly.
            scene.render(0L)
            val image = scene.render(100_000_000L)
            val pngData =
                requireNotNull(image.encodeToData(EncodedImageFormat.PNG)) {
                    "Failed to encode PNG for ${targetFile.name}"
                }
            targetFile.writeBytes(pngData.bytes)
        } finally {
            scene.close()
        }
    }

    @Composable
    private fun DesktopOverviewShowcase() {
        val sampleNotes = buildShowcaseNotes()
        val activeNote = sampleNotes.first()

        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Row(modifier = Modifier.fillMaxSize()) {
                // Navigation sidebar
                Surface(
                    modifier = Modifier.width(220.dp).fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "NotallyX",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text("Notes") },
                            icon = { Icon(Icons.Filled.Description, contentDescription = null) },
                            selected = true,
                            onClick = {},
                        )
                        NavigationDrawerItem(
                            label = { Text("Reminders") },
                            icon = { Icon(Icons.Filled.Notifications, contentDescription = null) },
                            selected = false,
                            onClick = {},
                        )
                        NavigationDrawerItem(
                            label = { Text("Labels") },
                            icon = {
                                Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null)
                            },
                            selected = false,
                            onClick = {},
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        NavigationDrawerItem(
                            label = { Text("Work") },
                            icon = {
                                Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null)
                            },
                            selected = false,
                            onClick = {},
                        )
                        NavigationDrawerItem(
                            label = { Text("Personal") },
                            icon = {
                                Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null)
                            },
                            selected = false,
                            onClick = {},
                        )
                        NavigationDrawerItem(
                            label = { Text("Projects") },
                            icon = {
                                Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null)
                            },
                            selected = false,
                            onClick = {},
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        NavigationDrawerItem(
                            label = { Text("Archived") },
                            icon = { Icon(Icons.Filled.Archive, contentDescription = null) },
                            selected = false,
                            onClick = {},
                        )
                        NavigationDrawerItem(
                            label = { Text("Deleted") },
                            icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            selected = false,
                            onClick = {},
                        )
                        NavigationDrawerItem(
                            label = { Text("Settings") },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                            selected = false,
                            onClick = {},
                        )
                    }
                }

                VerticalDivider()

                // Middle pane: Notes Grid
                Scaffold(
                    modifier = Modifier.weight(0.52f).fillMaxHeight(),
                    topBar = {
                        TopAppBar(
                            title = { Text("Notes") },
                            actions = {
                                IconButton(onClick = {}) {
                                    Icon(Icons.Filled.Search, contentDescription = "Search")
                                }
                            },
                            colors =
                                TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.background
                                ),
                        )
                    },
                ) { padding ->
                    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        NotesScreen(
                            state =
                                NotesUiState(
                                    items = sampleNotes,
                                    isGrid = true,
                                    displayConfig = NoteCardDisplayConfig(maxLines = 6),
                                ),
                            onAction = {},
                        )
                    }
                }

                VerticalDivider()

                // Right pane: Rich Text Note Editor
                Box(modifier = Modifier.weight(0.48f).fillMaxHeight()) {
                    EditNoteScreen(
                        noteState =
                            EditNoteState(
                                title = activeNote.title,
                                bodyValue =
                                    TextFieldValue(
                                        activeNote.body.toAnnotatedString(activeNote.spans)
                                    ),
                                createdTimestamp = activeNote.timestamp,
                                modifiedTimestamp = activeNote.modifiedTimestamp,
                                labels = activeNote.labels,
                                reminders = activeNote.reminders,
                                pinned = activeNote.pinned,
                            ),
                        isFormattingMenuVisible = true,
                    )
                }
            }
        }
    }

    @Composable
    private fun AndroidGridOverviewShowcase() {
        val sampleNotes = buildShowcaseNotes()
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("Notes") },
                    navigationIcon = {
                        IconButton(onClick = {}) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menu")
                        }
                    },
                    actions = {
                        IconButton(onClick = {}) {
                            Icon(Icons.Filled.Search, contentDescription = "Search")
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                )
            },
            floatingActionButton = {
                Column(horizontalAlignment = Alignment.End) {
                    FloatingActionButton(
                        onClick = {},
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(bottom = 14.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.checkbox),
                            contentDescription = "Make list",
                        )
                    }
                    FloatingActionButton(
                        onClick = {},
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.edit),
                            contentDescription = "Take note",
                        )
                    }
                }
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                NotesScreen(
                    state =
                        NotesUiState(
                            items = sampleNotes,
                            isGrid = true,
                            displayConfig = NoteCardDisplayConfig(maxLines = 6, maxItems = 4),
                        ),
                    onAction = {},
                )
            }
        }
    }

    @Composable
    private fun AndroidRichTextEditorShowcase() {
        val baseTs = 1_767_355_200_000L
        val richBody =
            "Rich text keeps your thoughts clear and structured.\n\n" +
                "Highlights:\n" +
                "• Bold emphasis for key decisions\n" +
                "• Italic notes for book titles or quotes\n" +
                "• Strikethrough for retired ideas\n" +
                "• Inline monospace like ./gradlew test\n\n" +
                "Reference docs:\n" +
                "https://crustack.github.io/NotallyX\n\n" +
                "Next actions:\n" +
                "Review WebDAV sync configuration and export an encrypted backup before traveling."
        val spans =
            listOf(
                spanOf(richBody, "Rich text", bold = true),
                spanOf(richBody, "Highlights:", bold = true),
                spanOf(richBody, "Bold emphasis", bold = true),
                spanOf(richBody, "Italic notes", italic = true),
                spanOf(richBody, "Strikethrough", strikethrough = true),
                spanOf(richBody, "./gradlew test", monospace = true),
                spanOf(richBody, "https://crustack.github.io/NotallyX", link = true),
                spanOf(richBody, "Next actions:", bold = true),
            )
        val upcomingReminderTs = System.currentTimeMillis() + 7L * 86_400_000L

        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            EditNoteScreen(
                noteState =
                    EditNoteState(
                        title = "Project Kickoff Notes",
                        bodyValue = TextFieldValue(richBody.toAnnotatedString(spans)),
                        createdTimestamp = baseTs,
                        modifiedTimestamp = baseTs + 900_000L,
                        labels = listOf("Work", "Projects"),
                        reminders =
                            listOf(
                                Reminder(
                                    id = 1L,
                                    dateTime = Date(upcomingReminderTs),
                                    repetition = null,
                                )
                            ),
                        pinned = true,
                    ),
                isFormattingMenuVisible = true,
            )
        }
    }

    private fun spanOf(
        text: String,
        target: String,
        bold: Boolean = false,
        italic: Boolean = false,
        strikethrough: Boolean = false,
        monospace: Boolean = false,
        link: Boolean = false,
    ): SpanRepresentation {
        val start = text.indexOf(target)
        require(start >= 0) { "Target '$target' not found in sample text" }
        return SpanRepresentation(
            start = start,
            end = start + target.length,
            bold = bold,
            italic = italic,
            strikethrough = strikethrough,
            monospace = monospace,
            link = link,
        )
    }

    @Composable
    private fun DesktopSyncShowcase() {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            SyncSettingsScreen(
                state =
                    SyncSettingsUiState(
                        backendType = SyncBackendType.WEBDAV,
                        serverUrl = "https://cloud.example.com/remote.php/dav/files/alex/",
                        remoteBasePath = "/NotallyX",
                        username = "alex",
                        hasStoredPassword = true,
                        encryptionEnabled = true,
                        hasStoredPassphrase = true,
                        enabled = true,
                        autoSyncEnabled = true,
                        syncIntervalMinutes = 15,
                        syncStatus =
                            SyncStatus.Idle(
                                lastSyncTimestamp = 1_767_355_200_000L,
                                lastConflictCount = 0,
                            ),
                        connectionTest = ConnectionTestState.Success,
                    ),
                onAction = {},
            )
        }
    }

    private fun buildShowcaseNotes(): List<BaseNote> {
        val baseTs = 1_767_355_200_000L
        val upcomingReminderTs = System.currentTimeMillis() + 7L * 86_400_000L
        val launchBody =
            "Key milestones for the cross-platform release:\n\n" +
                "• Offline-first WebDAV & Syncthing folder sync across Android and Desktop\n" +
                "• Rich text notes with bold, italic, strikethrough, and monospace spans\n" +
                "• Encrypted AES-256 ZIP backups and one-click restore\n\n" +
                "Docs: https://crustack.github.io/NotallyX"
        return listOf(
            BaseNote(
                id = 1L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = NoteColor.DUSK.toColorString(),
                title = "Q4 Product Launch Notes",
                pinned = true,
                timestamp = baseTs,
                modifiedTimestamp = baseTs + 600_000L,
                labels = listOf("Work", "Projects"),
                body = launchBody,
                spans =
                    listOf(
                        spanOf(launchBody, "Key milestones", bold = true),
                        spanOf(launchBody, "Offline-first", italic = true),
                        spanOf(launchBody, "https://crustack.github.io/NotallyX", link = true),
                    ),
                items = emptyList(),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders =
                    listOf(
                        Reminder(id = 1L, dateTime = Date(upcomingReminderTs), repetition = null)
                    ),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            ),
            BaseNote(
                id = 2L,
                type = Type.LIST,
                folder = Folder.NOTES,
                color = NoteColor.SAGE.toColorString(),
                title = "Weekend Packing Checklist",
                pinned = true,
                timestamp = baseTs - 3_600_000L,
                modifiedTimestamp = baseTs - 1_800_000L,
                labels = listOf("Personal"),
                body = "",
                spans = emptyList(),
                items =
                    listOf(
                        ListItem(
                            "Laptop & USB-C charger",
                            checked = false,
                            isChild = false,
                            order = 0,
                            children = mutableListOf(),
                        ),
                        ListItem(
                            "Backup drive",
                            checked = false,
                            isChild = true,
                            order = 1,
                            children = mutableListOf(),
                        ),
                        ListItem(
                            "Hiking boots",
                            checked = false,
                            isChild = false,
                            order = 2,
                            children = mutableListOf(),
                        ),
                        ListItem(
                            "Rain jacket",
                            checked = true,
                            isChild = false,
                            order = 3,
                            children = mutableListOf(),
                        ),
                    ),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            ),
            BaseNote(
                id = 3L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = NoteColor.ORANGE.toColorString(),
                title = "Reading List",
                pinned = false,
                timestamp = baseTs - 86_400_000L,
                modifiedTimestamp = baseTs - 82_000_000L,
                labels = listOf("Personal"),
                body =
                    "1. Designing Data-Intensive Applications\n2. A Philosophy of Software Design\n3. The Art of Doing Science and Engineering",
                spans = emptyList(),
                items = emptyList(),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            ),
            BaseNote(
                id = 4L,
                type = Type.LIST,
                folder = Folder.NOTES,
                color = NoteColor.STORM.toColorString(),
                title = "Groceries",
                pinned = false,
                timestamp = baseTs - 172_800_000L,
                modifiedTimestamp = baseTs - 170_000_000L,
                labels = listOf("Personal"),
                body = "",
                spans = emptyList(),
                items =
                    listOf(
                        ListItem(
                            "Fresh sourdough bread",
                            checked = false,
                            isChild = false,
                            order = 0,
                            children = mutableListOf(),
                        ),
                        ListItem(
                            "Oat milk",
                            checked = false,
                            isChild = false,
                            order = 1,
                            children = mutableListOf(),
                        ),
                        ListItem(
                            "Espresso beans",
                            checked = true,
                            isChild = false,
                            order = 2,
                            children = mutableListOf(),
                        ),
                    ),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            ),
            BaseNote(
                id = 5L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = NoteColor.DEFAULT.toColorString(),
                title = "WebDAV Sync Setup",
                pinned = false,
                timestamp = baseTs - 259_200_000L,
                modifiedTimestamp = baseTs - 255_000_000L,
                labels = listOf("Work"),
                body =
                    "Nextcloud app password configured on both phone and Linux workstation. Automatic conflict copies keep concurrent edits safe.",
                spans = emptyList(),
                items = emptyList(),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders = emptyList(),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            ),
        )
    }
}
