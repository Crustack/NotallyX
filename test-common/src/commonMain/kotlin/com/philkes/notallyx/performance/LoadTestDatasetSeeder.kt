package com.philkes.notallyx.performance

import com.philkes.notallyx.core.database.NotallyDatabase
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.ListItem
import com.philkes.notallyx.data.model.NoteViewMode
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Repetition
import com.philkes.notallyx.data.model.RepetitionTimeUnit
import com.philkes.notallyx.data.model.SpanRepresentation
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.toColorString
import java.io.File
import java.util.Date
import kotlin.random.Random

/**
 * Shared deterministic ~1,000-note library seeder for Android and Desktop load benchmarks.
 *
 * Seeds Room (`BaseNoteDao` + `LabelDao`) alongside real JPEG images (encoded by the caller's
 * platform encoder) and real file attachments on disk so overview rendering, Coil image decoding,
 * editor loading, typing, search, and saving all run against identical data volumes across targets.
 */
class LoadTestDatasetSeeder(
    private val database: NotallyDatabase,
    private val imagesDir: File,
    private val filesDir: File,
    private val dbFile: File,
    private val generateJpegImage: (target: File, seed: Int) -> Unit,
) {
    private val createdFiles = mutableListOf<File>()

    data class SeedSummary(
        val totalNotes: Int,
        val activeNotes: Int,
        val archivedNotes: Int,
        val deletedNotes: Int,
        val textNotes: Int,
        val checklistNotes: Int,
        val shortTextNotes: Int,
        val mediumTextNotes: Int,
        val longTextNotes: Int,
        val notesWithImages: Int,
        val totalImageAttachments: Int,
        val notesWithFiles: Int,
        val totalFileAttachments: Int,
        val notesWithReminders: Int,
        val totalReminders: Int,
        val labelCount: Int,
        val dbSizeBytes: Long,
        val mediaDiskBytes: Long,
        val seedDurationMs: Long,
    )

    suspend fun seed(totalNotes: Int = LoadTestBenchmarkSpec.DEFAULT_NOTE_COUNT): SeedSummary {
        val startNanos = System.nanoTime()
        val rng = Random(SEED)
        val baseTime = System.currentTimeMillis()

        // 1. Seed 40 realistic labels
        val labels = buildLabelCatalog()
        database.getLabelDao().insert(labels)
        val labelNames = labels.map { it.value }

        // 2. Create real JPEG images and file attachments on disk
        val sharedImages = createImagePool(prefix = "lt_pool", count = SHARED_IMAGE_POOL_SIZE)
        val targetMediaImages = createImagePool(prefix = "lt_target", count = 6)
        val sharedFiles = createFileAttachmentPool()

        // 3. Build 4 pinned benchmark target notes at the very top of the overview
        val notes = ArrayList<BaseNote>(totalNotes)
        val pinnedTargets =
            buildBenchmarkTargetNotes(
                baseTime = baseTime,
                labelNames = labelNames,
                targetImages = targetMediaImages,
                sharedFiles = sharedFiles,
            )
        notes.addAll(pinnedTargets)

        // 4. Fill remaining notes with a realistic mix of lengths, types, media, labels, reminders
        val remaining = (totalNotes - pinnedTargets.size).coerceAtLeast(0)
        var shortCount = 1 // BENCH_SHORT_NOTE
        var mediumCount = 1 // BENCH_MEDIA_NOTE
        var longCount = 1 // BENCH_LONG_NOTE
        var nextReminderId = 100L

        for (i in 0 until remaining) {
            val timestamp = baseTime - ((i + 10).toLong() * 37L * 60L * 1000L)
            val folder =
                when {
                    i < (remaining * 92) / 100 -> Folder.NOTES
                    i < (remaining * 96) / 100 -> Folder.ARCHIVED
                    else -> Folder.DELETED
                }
            val pinned = folder == Folder.NOTES && i < 12 // 12 extra pinned notes (16 total)
            val color = Color.entries[rng.nextInt(Color.entries.size)].toColorString()

            val noteLabelCount =
                when (rng.nextInt(100)) {
                    in 0..14 -> 0
                    in 15..44 -> 1
                    in 45..74 -> 2
                    in 75..89 -> 3
                    in 90..96 -> 4
                    else -> 5
                }
            val noteLabels =
                if (noteLabelCount == 0) emptyList()
                else labelNames.shuffled(rng).take(noteLabelCount)

            val noteImages =
                if (i % 6 == 0) {
                    val imgCount = 1 + rng.nextInt(4)
                    (0 until imgCount).map { slot -> sharedImages[(i + slot) % sharedImages.size] }
                } else {
                    emptyList()
                }

            val noteFiles =
                if (i % 10 == 3) {
                    val fileCount = 1 + rng.nextInt(3)
                    (0 until fileCount).map { slot -> sharedFiles[(i + slot) % sharedFiles.size] }
                } else {
                    emptyList()
                }

            val noteReminders =
                if (i % 8 == 1) {
                    val remCount = if (i % 24 == 1) 2 else 1
                    (0 until remCount).map { rIdx ->
                        val offsetMillis =
                            if (i % 16 == 1) -((rIdx + 1) * 86_400_000L)
                            else ((i + rIdx + 1) * 3_600_000L)
                        val repetition =
                            when ((i + rIdx) % 4) {
                                0 -> null
                                1 -> Repetition(1, RepetitionTimeUnit.DAYS)
                                2 -> Repetition(1, RepetitionTimeUnit.WEEKS)
                                else -> Repetition(1, RepetitionTimeUnit.MONTHS)
                            }
                        Reminder(
                            id = nextReminderId++,
                            dateTime = Date(baseTime + offsetMillis),
                            repetition = repetition,
                        )
                    }
                } else {
                    emptyList()
                }

            val topic = TOPICS[i % TOPICS.size]
            val bucket = i % 100
            val note =
                when {
                    bucket < 30 -> {
                        val itemCount =
                            if (bucket < 22) 6 + rng.nextInt(10) else 35 + rng.nextInt(36)
                        val items = buildChecklistItems(itemCount, topic)
                        BaseNote(
                            id = 0L,
                            type = Type.LIST,
                            folder = folder,
                            color = color,
                            title = "$topic Checklist #${i + 1}",
                            pinned = pinned,
                            timestamp = timestamp,
                            modifiedTimestamp = timestamp + rng.nextLong(0L, 600_000L),
                            labels = noteLabels,
                            body = "",
                            spans = emptyList(),
                            items = items,
                            images = noteImages,
                            files = noteFiles,
                            audios = emptyList(),
                            reminders = noteReminders,
                            viewMode = NoteViewMode.EDIT,
                            isPinnedToStatus = false,
                        )
                    }
                    bucket < 40 -> {
                        longCount++
                        val paragraphs = 18 + rng.nextInt(28)
                        val (body, spans) = buildRichBody(paragraphs, topic, rng)
                        BaseNote(
                            id = 0L,
                            type = Type.NOTE,
                            folder = folder,
                            color = color,
                            title = "$topic Long Report #${i + 1}",
                            pinned = pinned,
                            timestamp = timestamp,
                            modifiedTimestamp = timestamp + rng.nextLong(0L, 600_000L),
                            labels = noteLabels,
                            body = body,
                            spans = spans,
                            items = emptyList(),
                            images = noteImages,
                            files = noteFiles,
                            audios = emptyList(),
                            reminders = noteReminders,
                            viewMode = NoteViewMode.EDIT,
                            isPinnedToStatus = false,
                        )
                    }
                    bucket < 65 -> {
                        mediumCount++
                        val paragraphs = 3 + rng.nextInt(4)
                        val (body, spans) = buildRichBody(paragraphs, topic, rng)
                        BaseNote(
                            id = 0L,
                            type = Type.NOTE,
                            folder = folder,
                            color = color,
                            title = "$topic Notes #${i + 1}",
                            pinned = pinned,
                            timestamp = timestamp,
                            modifiedTimestamp = timestamp + rng.nextLong(0L, 600_000L),
                            labels = noteLabels,
                            body = body,
                            spans = spans,
                            items = emptyList(),
                            images = noteImages,
                            files = noteFiles,
                            audios = emptyList(),
                            reminders = noteReminders,
                            viewMode = NoteViewMode.EDIT,
                            isPinnedToStatus = false,
                        )
                    }
                    else -> {
                        shortCount++
                        val body =
                            "Quick note on $topic (#${i + 1}): ${SNIPPETS[rng.nextInt(SNIPPETS.size)]}"
                        val spans =
                            if (i % 3 == 0 && body.length > 20) {
                                listOf(SpanRepresentation(start = 0, end = 13, bold = true))
                            } else {
                                emptyList()
                            }
                        BaseNote(
                            id = 0L,
                            type = Type.NOTE,
                            folder = folder,
                            color = color,
                            title = "$topic Quick Note #${i + 1}",
                            pinned = pinned,
                            timestamp = timestamp,
                            modifiedTimestamp = timestamp,
                            labels = noteLabels,
                            body = body,
                            spans = spans,
                            items = emptyList(),
                            images = noteImages,
                            files = noteFiles,
                            audios = emptyList(),
                            reminders = noteReminders,
                            viewMode = NoteViewMode.EDIT,
                            isPinnedToStatus = false,
                        )
                    }
                }
            notes.add(note)
        }

        // 5. Batch-insert into Room and checkpoint WAL
        val baseNoteDao = database.getBaseNoteDao()
        notes.chunked(200).forEach { batch -> baseNoteDao.insert(batch) }
        database.checkpoint()

        val dbSizeBytes = if (dbFile.exists()) dbFile.length() else 0L
        val mediaDiskBytes = createdFiles.sumOf { if (it.exists()) it.length() else 0L }
        val durationMs = (System.nanoTime() - startNanos) / 1_000_000L

        return SeedSummary(
            totalNotes = notes.size,
            activeNotes = notes.count { it.folder == Folder.NOTES },
            archivedNotes = notes.count { it.folder == Folder.ARCHIVED },
            deletedNotes = notes.count { it.folder == Folder.DELETED },
            textNotes = notes.count { it.type == Type.NOTE },
            checklistNotes = notes.count { it.type == Type.LIST },
            shortTextNotes = shortCount,
            mediumTextNotes = mediumCount,
            longTextNotes = longCount,
            notesWithImages = notes.count { it.images.isNotEmpty() },
            totalImageAttachments = notes.sumOf { it.images.size },
            notesWithFiles = notes.count { it.files.isNotEmpty() },
            totalFileAttachments = notes.sumOf { it.files.size },
            notesWithReminders = notes.count { it.reminders.isNotEmpty() },
            totalReminders = notes.sumOf { it.reminders.size },
            labelCount = labels.size,
            dbSizeBytes = dbSizeBytes,
            mediaDiskBytes = mediaDiskBytes,
            seedDurationMs = durationMs,
        )
    }

    fun cleanup() {
        createdFiles.forEach { file -> runCatching { if (file.exists()) file.delete() } }
        createdFiles.clear()
    }

    private fun buildBenchmarkTargetNotes(
        baseTime: Long,
        labelNames: List<String>,
        targetImages: List<FileAttachment>,
        sharedFiles: List<FileAttachment>,
    ): List<BaseNote> {
        val rng = Random(SEED + 1)

        val shortNote =
            BaseNote(
                id = 0L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = Color.CORAL.toColorString(),
                title = LoadTestBenchmarkSpec.TITLE_SHORT_NOTE,
                pinned = true,
                timestamp = baseTime,
                modifiedTimestamp = baseTime,
                labels = labelNames.take(2),
                body =
                    "Short benchmark note with concise text, two labels, and a scheduled reminder.",
                spans = listOf(SpanRepresentation(start = 0, end = 20, bold = true)),
                items = emptyList(),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders =
                    listOf(
                        Reminder(
                            id = 1L,
                            dateTime = Date(baseTime + 86_400_000L),
                            repetition = Repetition(1, RepetitionTimeUnit.DAYS),
                        )
                    ),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )

        val (longBody, longSpans) =
            buildRichBody(paragraphs = 52, topic = "Architecture", rng = rng)
        val longNote =
            BaseNote(
                id = 0L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = Color.FOG.toColorString(),
                title = LoadTestBenchmarkSpec.TITLE_LONG_NOTE,
                pinned = true,
                timestamp = baseTime - 1_000L,
                modifiedTimestamp = baseTime - 1_000L,
                labels = labelNames.subList(2, 6),
                body = longBody,
                spans = longSpans,
                items = emptyList(),
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders =
                    listOf(
                        Reminder(
                            id = 2L,
                            dateTime = Date(baseTime + 172_800_000L),
                            repetition = Repetition(1, RepetitionTimeUnit.WEEKS),
                        ),
                        Reminder(
                            id = 3L,
                            dateTime = Date(baseTime + 604_800_000L),
                            repetition = null,
                        ),
                    ),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )

        val (mediaBody, mediaSpans) =
            buildRichBody(paragraphs = 4, topic = "Field Photos", rng = rng)
        val mediaNote =
            BaseNote(
                id = 0L,
                type = Type.NOTE,
                folder = Folder.NOTES,
                color = Color.MINT.toColorString(),
                title = LoadTestBenchmarkSpec.TITLE_MEDIA_NOTE,
                pinned = true,
                timestamp = baseTime - 2_000L,
                modifiedTimestamp = baseTime - 2_000L,
                labels = labelNames.subList(6, 9),
                body = mediaBody,
                spans = mediaSpans,
                items = emptyList(),
                images = targetImages,
                files = sharedFiles.take(4),
                audios = emptyList(),
                reminders =
                    listOf(
                        Reminder(
                            id = 4L,
                            dateTime = Date(baseTime + 259_200_000L),
                            repetition = Repetition(1, RepetitionTimeUnit.MONTHS),
                        )
                    ),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )

        val largeListItems = buildChecklistItems(count = 80, topic = "Release")
        val largeList =
            BaseNote(
                id = 0L,
                type = Type.LIST,
                folder = Folder.NOTES,
                color = Color.SAND.toColorString(),
                title = LoadTestBenchmarkSpec.TITLE_LARGE_LIST,
                pinned = true,
                timestamp = baseTime - 3_000L,
                modifiedTimestamp = baseTime - 3_000L,
                labels = labelNames.subList(9, 12),
                body = "",
                spans = emptyList(),
                items = largeListItems,
                images = emptyList(),
                files = emptyList(),
                audios = emptyList(),
                reminders =
                    listOf(
                        Reminder(
                            id = 5L,
                            dateTime = Date(baseTime + 345_600_000L),
                            repetition = Repetition(1, RepetitionTimeUnit.DAYS),
                        )
                    ),
                viewMode = NoteViewMode.EDIT,
                isPinnedToStatus = false,
            )

        return listOf(shortNote, longNote, mediaNote, largeList)
    }

    private fun buildLabelCatalog(): List<Label> = LABELS.mapIndexed { idx, name ->
        Label(value = name, order = idx)
    }

    private fun buildRichBody(
        paragraphs: Int,
        topic: String,
        rng: Random,
    ): Pair<String, List<SpanRepresentation>> {
        val sb = StringBuilder(paragraphs * 380)
        val spans = mutableListOf<SpanRepresentation>()
        for (p in 0 until paragraphs) {
            if (p > 0) sb.append("\n\n")
            val headingStart = sb.length
            sb.append("Section ${p + 1} - $topic Review")
            if (spans.size < 80) {
                spans.add(SpanRepresentation(start = headingStart, end = sb.length, bold = true))
            }
            sb.append('\n')

            val sentenceCount = 3 + rng.nextInt(3)
            for (s in 0 until sentenceCount) {
                val sentenceStart = sb.length
                val snippet = SNIPPETS[(p * 7 + s + rng.nextInt(SNIPPETS.size)) % SNIPPETS.size]
                sb.append(snippet)
                if (spans.size < 80 && s == 1) {
                    val end = (sentenceStart + 28).coerceAtMost(sb.length)
                    when (p % 4) {
                        0 -> spans.add(SpanRepresentation(sentenceStart, end, italic = true))
                        1 -> spans.add(SpanRepresentation(sentenceStart, end, monospace = true))
                        2 -> spans.add(SpanRepresentation(sentenceStart, end, strikethrough = true))
                        else ->
                            spans.add(
                                SpanRepresentation(
                                    start = sentenceStart,
                                    end = end,
                                    link = true,
                                    linkData = "https://example.com/notallyx/$p",
                                )
                            )
                    }
                }
                if (s < sentenceCount - 1) sb.append(' ')
            }
        }
        return sb.toString() to spans
    }

    private fun buildChecklistItems(count: Int, topic: String): List<ListItem> {
        val items = ArrayList<ListItem>(count)
        for (idx in 0 until count) {
            val isChild = idx > 0 && idx % 4 in 1..2
            val checked = idx >= (count * 7) / 10
            items.add(
                ListItem(
                    body =
                        if (isChild) "Subtask ${idx + 1}: verify $topic detail"
                        else "Task ${idx + 1}: complete $topic milestone",
                    checked = checked,
                    isChild = isChild,
                    order = idx,
                    children = mutableListOf(),
                    id = idx,
                )
            )
        }
        return items
    }

    private fun createImagePool(prefix: String, count: Int): List<FileAttachment> {
        if (!imagesDir.exists()) imagesDir.mkdirs()
        val attachments = ArrayList<FileAttachment>(count)
        for (i in 0 until count) {
            val fileName = "${prefix}_img_${i + 1}.jpg"
            val file = File(imagesDir, fileName)
            generateJpegImage(file, i + 1)
            createdFiles.add(file)
            attachments.add(
                FileAttachment(
                    localName = fileName,
                    originalName = "photo_${prefix}_${i + 1}.jpg",
                    mimeType = "image/jpeg",
                )
            )
        }
        return attachments
    }

    private fun createFileAttachmentPool(): List<FileAttachment> {
        if (!filesDir.exists()) filesDir.mkdirs()
        val specs =
            listOf(
                Triple("lt_report_q1.pdf", "application/pdf", 32_768),
                Triple("lt_budget_2026.csv", "text/csv", 16_384),
                Triple("lt_architecture_spec.txt", "text/plain", 24_576),
                Triple("lt_sync_manifest.json", "application/json", 12_288),
                Triple("lt_meeting_transcript.txt", "text/plain", 40_960),
                Triple("lt_invoice_archive.pdf", "application/pdf", 28_672),
            )
        return specs.mapIndexed { idx, (name, mime, sizeBytes) ->
            val file = File(filesDir, name)
            val content =
                buildString(sizeBytes) {
                    append("NotallyX Load Test Attachment #${idx + 1} ($name)\n")
                    while (length < sizeBytes) {
                        append("line=$length;topic=${TOPICS[idx % TOPICS.size]};status=ok\n")
                    }
                }
            file.writeText(content)
            createdFiles.add(file)
            FileAttachment(localName = name, originalName = name, mimeType = mime)
        }
    }

    companion object {
        private const val SHARED_IMAGE_POOL_SIZE = 12
        private const val SEED = 20261215L

        private val LABELS =
            listOf(
                "Work",
                "Personal",
                "Ideas",
                "Projects",
                "Finance",
                "Travel",
                "Recipes",
                "Reading",
                "Health",
                "Meetings",
                "Engineering",
                "Design",
                "Shopping",
                "Home",
                "Urgent",
                "Archive-Ref",
                "Books",
                "Research",
                "Journal",
                "Fitness",
                "Music",
                "Movies",
                "Quotes",
                "Taxes",
                "Receipts",
                "Roadmap",
                "Bugs",
                "Release",
                "Sync",
                "Android",
                "Desktop",
                "Linux",
                "Security",
                "Backup",
                "Family",
                "Events",
                "Goals",
                "Learning",
                "Templates",
                "Quarterly",
            )

        private val TOPICS =
            listOf(
                "Quarterly",
                "Architecture",
                "Sprint",
                "Travel",
                "Finance",
                "Recipe",
                "Book",
                "Project",
                "Workout",
                "Research",
                "Home",
                "Release",
                "Security",
                "Design",
                "Journal",
                "Sync",
            )

        private val SNIPPETS =
            listOf(
                "Reviewed offline-first storage reliability, incremental Room schema migrations, and WAL checkpoint behavior before backup exports.",
                "Captured follow-up items from the weekly design review including typography contrast, dark-mode note backgrounds, and keyboard shortcuts.",
                "Compared synchronization throughput across WebDAV, SMB shares, and local folders with large attachment payloads and encrypted records.",
                "Drafted itinerary details, train connections, hotel confirmation numbers, and local restaurant recommendations for the upcoming trip.",
                "Summarized performance measurements for lazy grid rendering, asynchronous image thumbnail decoding, and large rich-text note editing.",
                "Documented household maintenance checklist, warranty expiration dates, utility meter readings, and recurring reminder schedules.",
                "Collected reading notes covering distributed consensus, local-first software principles, CRDT conflict handling, and UI responsiveness.",
                "Prepared release checklist covering unit suites, screenshot baselines, localization updates across thirty languages, and changelog entries.",
            )
    }
}
