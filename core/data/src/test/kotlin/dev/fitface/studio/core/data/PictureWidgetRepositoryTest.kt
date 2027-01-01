package dev.fitface.studio.core.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fitface.studio.core.data.db.FitFaceDatabase
import dev.fitface.studio.core.format.FaceEditor
import dev.fitface.studio.core.format.FaceRecordParser
import dev.fitface.studio.core.format.Fit3Container
import dev.fitface.studio.core.format.FontBinding
import dev.fitface.studio.core.model.AddedWidgetKind
import dev.fitface.studio.core.model.DiagnosticsLog
import dev.fitface.studio.core.model.EditKind
import dev.fitface.studio.core.model.EditorSnapshot
import dev.fitface.studio.core.model.FacePackage
import dev.fitface.studio.core.model.HandSweep
import dev.fitface.studio.core.model.HandPivot
import dev.fitface.studio.core.model.PictureSizePreset
import dev.fitface.studio.core.model.PreviewMetric
import dev.fitface.studio.core.model.PreviewSamples
import dev.fitface.studio.core.model.SpriteFrameTarget
import dev.fitface.studio.core.model.SpriteSource
import dev.fitface.studio.core.model.ImageFit
import dev.fitface.studio.core.model.ImagePlacement
import dev.fitface.studio.core.model.pictureAddedBytes
import dev.fitface.studio.core.model.WidgetPlacement
import dev.fitface.studio.core.model.WidgetCategory
import dev.fitface.studio.core.model.widgetSizeAt
import dev.fitface.studio.core.model.drawLeft
import dev.fitface.studio.core.model.drawTop
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures added as widgets, from a picked file to a saved, reopened, exported project: the
 * cost shown is what the face grows by, it lands where it was placed in the colour chosen,
 * the size added is a rung it resizes back to, and schema 5 is written exactly while one
 * exists. The background shares the colour rule.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PictureWidgetRepositoryTest {
    private val root = Path.of(requireNotNull(System.getProperty("fit3.corpusRoot")))
    private lateinit var context: Context
    private lateinit var database: FitFaceDatabase
    private lateinit var repository: WatchFaceRepositoryImpl
    private val red = 0xFFFF0000.toInt()

    @Before fun setup() {
        assumeTrue(Files.isDirectory(root.resolve("SM_R390")))
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, FitFaceDatabase::class.java).allowMainThreadQueries().build()
        repository = repository()
    }

    @After fun cleanup() {
        if (::database.isInitialized) database.close()
        if (::context.isInitialized) {
            File(context.filesDir, "projects").deleteRecursively()
            File(context.cacheDir, "pictures").deleteRecursively()
        }
    }

    private fun repository() = WatchFaceRepositoryImpl(context, database.projectDao(),
        AndroidImageSource(context.contentResolver), context.contentResolver, DiagnosticsLog())

    private fun face(id: String): FacePackage {
        val name = "SM-R390_${id}_256x402"
        val path = root.resolve("SM_R390/$name/$name.bin")
        assumeTrue("no corpus face $id", Files.isRegularFile(path))
        return FacePackage(FacePackage.sourceKey("test-$id", 1, 0), "SM-R390_$id.apk", id, 0, 1,
            ByteArrayOutputStream().also { bytes ->
                ZipOutputStream(bytes).use { zip ->
                    zip.putNextEntry(ZipEntry("assets/$name.bin")); zip.write(Files.readAllBytes(path)); zip.closeEntry()
                }
            }.toByteArray())
    }

    /** A PNG on disk, [color] all over, with its left quarter fully transparent when [clearQuarter]. */
    private fun png(width: Int, height: Int, color: Int = 0xFF2255CC.toInt(), clearQuarter: Boolean = true): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        if (clearQuarter) for (y in 0 until height) for (x in 0 until width / 4) bitmap.setPixel(x, y, 0)
        val file = File(context.cacheDir, "pictures/p-${System.nanoTime()}.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(file).toString()
    }

    private suspend fun bytes() = repository.prepareDirectInstall().copyBytes()

    /** The checkpoint the project row names; undo history keeps others beside it. */
    private suspend fun checkpoint(projectId: Long): String =
        File(requireNotNull(database.projectDao().findById(projectId)?.editedBinPath)).readText()

    private suspend fun add(s: EditorSnapshot, uri: String, preset: PictureSizePreset = PictureSizePreset.MEDIUM,
        x: Int? = null, y: Int? = null, tint: Int? = null): EditorSnapshot {
        val prepared = repository.preparePicture(uri, s.projectId, s.selectedVariant.basename)
        val size = prepared.sizes.single { it.preset == preset }
        return repository.addPicture(prepared.handle, s.projectId, s.selectedVariant.basename, size.percent,
            x ?: (256 - size.width) / 2, y ?: (402 - size.height) / 2, tint)
    }

    @Test fun creatingAWeekdaySpriteSelectsAllSevenFramesAndPersistsWithTheirArtwork() = runBlocking {
        val base = repository.openPackage(face("00011"))
        val variant = base.selectedVariant.basename
        val previous = bytes()
        val source = SpriteSource.WEEKDAY
        val inputs = (0 until source.frameCount).map { slot ->
            png(24, 12, 0xFF000000.toInt() or (slot * 32 shl 16), clearQuarter = false)
        }
        val added = repository.addSprite(base.projectId, variant, source, inputs, 128)
        val widget = added.widgets.last()
        assertEquals(AddedWidgetKind.SPRITE, widget.addedKind)
        assertEquals(listOf(17), widget.readingSources)
        assertEquals(7, widget.frameCount)
        assertEquals(EditKind.ADD_SPRITE, added.undoKind)
        val target = SpriteFrameTarget(added.projectId, variant, widget.globalIndex, widget.sequenceId, widget.x, widget.y)
        val frames = repository.spriteFrames(target)
        assertEquals(7, frames.map { it.preview.argb.first() }.distinct().size)
        val monday = java.time.LocalDateTime.of(2027, 1, 4, 10, 8)
        frames.forEach { frame ->
            val view = repository.setPreviewSamples(added.projectId, PreviewSamples(clock = monday.plusDays(frame.index.toLong())))
            assertArrayEquals(frame.preview.argb, view.widgetImageLayers.single { it.globalIndex == widget.globalIndex }.frame.argb)
        }
        repository.undo()
        assertArrayEquals(previous, bytes())
        repository.redo()
        repository = repository()
        val reopened = repository.openProject(base.projectId)
        assertEquals(AddedWidgetKind.SPRITE, reopened.widgets.last().addedKind)
        val replaced = repository.setSpriteFrame(target, 0, png(24, 12, red, clearQuarter = false))
        assertEquals(EditKind.SPRITE_FRAME, replaced.undoKind)
        assertEquals(red, repository.spriteFrames(target).first().preview.argb.first())
        repository = repository()
        val reopenedWithReplacement = repository.openProject(base.projectId)
        assertEquals(AddedWidgetKind.SPRITE, reopenedWithReplacement.widgets.last().addedKind)
        assertTrue(repository.spriteFrames(target).first().edited)
        val archive = File(context.cacheDir, "weekday-project.zip").apply { createNewFile() }
        val uri = Uri.fromFile(archive).toString()
        repository.exportProject(base.projectId, uri)
        val imported = repository.importProject(uri)
        val importedSprite = repository.openProject(imported.id).widgets.last()
        assertEquals(AddedWidgetKind.SPRITE, importedSprite.addedKind)
        assertEquals(listOf(source.id), importedSprite.readingSources)
        assertTrue(repository.spriteFrames(target.copy(projectId = imported.id)).first().edited)
    }

    @Test fun sampleReadingsRedrawValuesAndSpriteFramesWithoutChangingTheProject() = runBlocking {
        val original = repository.openPackage(face("00106"))
        val originalBytes = bytes()
        val weather = original.widgets.single { it.sequenceId == 69 && it.frameCount == 24 }
        val steps = original.widgets.single { it.category == WidgetCategory.VALUE && it.readingSources == listOf(29) }
        val target = SpriteFrameTarget(original.projectId, original.selectedVariant.basename,
            weather.globalIndex, weather.sequenceId, weather.x, weather.y)
        val frames = repository.spriteFrames(target)
        val other = frames.first { !it.preview.argb.contentEquals(frames.first().preview.argb) }
        val samples = PreviewSamples(readings = mapOf(PreviewMetric.WEATHER_ICON to other.index, PreviewMetric.STEPS to 4200))
        val changed = repository.setPreviewSamples(original.projectId, samples)
        fun layer(snapshot: EditorSnapshot, index: Int) =
            snapshot.widgetImageLayers.single { it.globalIndex == index }.frame.argb

        assertArrayEquals(other.preview.argb, layer(changed, weather.globalIndex))
        assertTrue(!layer(original, steps.globalIndex).contentEquals(layer(changed, steps.globalIndex)))
        assertEquals(samples, repository.currentSnapshot(null).previewSamples)
        assertEquals(original.undoKind, changed.undoKind)
        assertEquals(original.isDirty, changed.isDirty)
        assertArrayEquals(originalBytes, bytes())
        val thumbnail = requireNotNull(FaceEditor.renderedThumbnail(
            Fit3Container.parse(originalBytes),
            original.styleNames.indexOf(original.activeStyleName),
            original.composedPreview,
        ))
        val refreshed = repository.refreshThumbnail()
        assertArrayEquals(thumbnail.argb, requireNotNull(refreshed.pickerThumbnail).argb)
        assertEquals(samples, refreshed.previewSamples)
        val reset = repository.setPreviewSamples(original.projectId, PreviewSamples.DEFAULT)
        assertArrayEquals(original.composedPreview.argb, reset.composedPreview.argb)
    }

    @Test fun sampleTimeMovesHandsAndRedrawsTheCachedAod() = runBlocking {
        val original = repository.openPackage(face("00046"))
        val hand = original.canvasWidgets.single { it.category == WidgetCategory.HAND && it.sequenceId == 9 }
        val samples = PreviewSamples.DEFAULT.copy(clock = PreviewSamples.DEFAULT.clock.withMinute(40))
        val changed = repository.setPreviewSamples(original.projectId, samples)
        val moved = changed.canvasWidgets.single { it.globalIndex == hand.globalIndex }
        assertTrue(moved.sampledBounds != hand.sampledBounds)
        val aod = repository.currentSnapshot("aod.bin")
        assertEquals(samples, aod.previewSamples)
        assertArrayEquals(requireNotNull(changed.aodThumbnail).argb, aod.composedPreview.argb)
        assertTrue(!requireNotNull(original.aodThumbnail).argb.contentEquals(aod.composedPreview.argb))
    }

    @Test fun replacingHandArtworkPreservesItsPivotAndSweepAndSurvivesReopening() = runBlocking {
        val original = repository.openPackage(face("00046"))
        val variant = original.selectedVariant.basename
        val hand = original.canvasWidgets.single { it.category == WidgetCategory.HAND && it.readingSources == listOf(9) }
        val target = SpriteFrameTarget(original.projectId, variant, hand.globalIndex,
            hand.sequenceId, hand.x, hand.y, isHand = true)
        val raster = repository.spriteFrames(target).single()
        val originalBytes = bytes()
        fun record(bytes: ByteArray) = FaceRecordParser.scanWidgets(Fit3Container.parse(bytes).entryByBasename(variant))
            .single { it.globalIndex == hand.globalIndex }

        val updated = repository.setSpriteFrame(target, 0, png(raster.originalWidth, raster.originalHeight, red))
        val redrawn = updated.canvasWidgets.single { it.globalIndex == hand.globalIndex }
        assertEquals(hand.handSweep, redrawn.handSweep)
        assertEquals(hand.readingSources, redrawn.readingSources)
        assertEquals(record(originalBytes).unknown20, record(bytes()).unknown20)
        assertTrue(repository.spriteFrames(target).single().preview.argb.any { it == red })
        repository.undo()
        assertArrayEquals(originalBytes, bytes())
        repository.redo()
        repository = repository()
        repository.openProject(original.projectId)
        assertTrue(repository.spriteFrames(target).single().edited)
        repository.setSpriteFrame(target, 0, null)
        assertArrayEquals(originalBytes, bytes())
    }

    @Test fun editingHandPivotMovesTheRotationPointAndSurvivesUndoReopenAndResize() = runBlocking {
        val original = repository.openPackage(face("00046"))
        val variant = original.selectedVariant.basename
        val hand = original.canvasWidgets.single { it.category == WidgetCategory.HAND && it.readingSources == listOf(9) }
        val target = SpriteFrameTarget(original.projectId, variant, hand.globalIndex,
            hand.sequenceId, hand.x, hand.y, isHand = true)
        val image = repository.handImage(target)
        val originalBytes = bytes()
        val pivot = HandPivot(12, 108)
        val changed = repository.setHandPivot(target, pivot)
        fun handIn(snapshot: EditorSnapshot) = snapshot.widgets.single { it.globalIndex == hand.globalIndex }
        assertEquals(HandPivot(8, 116), hand.handPivot)
        assertEquals(EditKind.HAND_PIVOT, changed.undoKind)
        assertEquals(pivot, handIn(changed).handPivot)
        assertEquals(hand.x to hand.y, handIn(changed).let { it.x to it.y })
        assertEquals(hand.handSweep, handIn(changed).handSweep)
        assertTrue(hand.sampledBounds != handIn(changed).sampledBounds)
        assertArrayEquals(image.argb, repository.handImage(target).argb)
        val invalid = runCatching { repository.setHandPivot(target, HandPivot(image.width + 1, 0)) }
        assertTrue(invalid.exceptionOrNull() is dev.fitface.studio.core.format.Fit3FormatException)
        assertEquals(hand.handPivot, handIn(repository.undo()).handPivot)
        assertArrayEquals(originalBytes, bytes())
        assertEquals(pivot, handIn(repository.redo()).handPivot)
        repository = repository()
        val reopened = repository.openProject(original.projectId)
        assertEquals(pivot, handIn(reopened).handPivot)
        val resized = repository.resizeWidget(variant, hand.globalIndex, hand.type, hand.sequenceId,
            hand.x, hand.y, image.width / 2, image.height / 2, false)
        val smaller = handIn(resized)
        assertEquals(HandPivot(6, 54), smaller.handPivot)
        assertEquals(hand.drawLeft + pivot.x, smaller.drawLeft + requireNotNull(smaller.handPivot).x)
        assertEquals(hand.drawTop + pivot.y, smaller.drawTop + requireNotNull(smaller.handPivot).y)
    }

    @Test fun previewClockTicksBothClocksAndLeavesTheSampleAndPackageAtRest() = runBlocking {
        val original = repository.openPackage(face("00046"))
        val samples = PreviewSamples.DEFAULT.copy(secondClock = PreviewSamples.DEFAULT.secondClock
            .withHour(23).withMinute(59).withSecond(59))
        val base = repository.setPreviewSamples(original.projectId, samples)
        val originalBytes = bytes()
        val frame = requireNotNull(repository.renderPreviewClock(base, 2))
        assertEquals(samples.clock.plusSeconds(2), frame.previewSamples.clock)
        assertEquals(samples.secondClock.plusSeconds(2), frame.previewSamples.secondClock)
        assertEquals(samples, repository.currentSnapshot(null).previewSamples)
        assertTrue(!base.composedPreview.argb.contentEquals(frame.composedPreview.argb))
        assertArrayEquals(originalBytes, bytes())
        val full = repository.setPreviewSamples(original.projectId, frame.previewSamples)
        assertArrayEquals(full.composedPreview.argb, frame.composedPreview.argb)
        assertEquals(full.canvasWidgets.map { it.sampledBounds }, frame.canvasWidgets.map { it.sampledBounds })
    }

    @Test fun replacingWeatherFrameUpdatesOnlyTheSharedRasterAndSurvivesReopening() = runBlocking {
        var snapshot = repository.openPackage(face("00106"))
        val sprite = snapshot.widgets.first { it.sequenceId == 69 && it.frameCount == 24 }
        val target = SpriteFrameTarget(snapshot.projectId, snapshot.selectedVariant.basename,
            sprite.globalIndex, sprite.sequenceId, sprite.x, sprite.y)
        val original = repository.spriteFrames(target)
        val chosen = original.first { it.linkedIndices.isNotEmpty() }
        val linked = chosen.linkedIndices + chosen.index
        val source = Fit3Container.parse(bytes())
        snapshot = repository.setSpriteFrame(target, chosen.index, png(32, 28, red, clearQuarter = false))
        assertEquals(EditKind.SPRITE_FRAME, snapshot.undoKind)
        val edited = Fit3Container.parse(bytes())
        assertEquals(source.fileSize, edited.fileSize)
        assertEquals(listOf(target.variant), snapshot.editedVariantNames.toList())
        val result = repository.spriteFrames(target)
        result.forEach { frame ->
            if (frame.index in linked) {
                assertTrue(frame.edited)
                assertTrue(frame.preview.argb.all { it == red })
            } else assertArrayEquals(original[frame.index].preview.argb, frame.preview.argb)
        }
        repository = repository()
        repository.openProject(snapshot.projectId)
        assertTrue(repository.spriteFrames(target)[chosen.index].edited)
        repository.setSpriteFrame(target, chosen.index, null)
        assertArrayEquals(source.toByteArray(), bytes())
    }

    @Test fun replacesOneSpriteFrameInTheLegacyWorldTimeArchive() = runBlocking {
        val archive = root.resolve("SM-R390_00011_World-Time.zip")
        assumeTrue("needs the legacy World Time archive", Files.isRegularFile(archive))
        val imported = repository.importProject(Uri.fromFile(archive.toFile()).toString())
        val snapshot = repository.openProject(imported.id)
        val sprite = snapshot.widgets.first { it.sequenceId == 3 && it.frameCount == 10 }
        val target = SpriteFrameTarget(snapshot.projectId, snapshot.selectedVariant.basename,
            sprite.globalIndex, sprite.sequenceId, sprite.x, sprite.y)
        val frames = repository.spriteFrames(target)
        repository.setSpriteFrame(target, 8, png(40, 70, red, clearQuarter = false))
        val edited = repository.spriteFrames(target)
        assertTrue(edited[8].preview.argb.all { it == red })
        edited.filter { it.index != 8 }.forEach { assertArrayEquals(frames[it.index].preview.argb, it.preview.argb) }
        val editedContainer = Fit3Container.parse(bytes())
        val clocks = FaceRecordParser.scanWidgets(editedContainer.entryByBasename(target.variant))
        val date = clocks.single { it.widgetType == 13 }
        val binding = FontBinding.parse(editedContainer.entryByBasename("font_${date.fontBindingIndex}.bin"))
        assertEquals(15, binding.family)
        assertEquals(32, binding.pixelSize)
    }

    @Test fun replacementResolutionUsesOriginalSpriteDimensionsAfterResize() = runBlocking {
        val original = repository.openPackage(face("00011"))
        val sprite = original.widgets.first { it.sequenceId == 3 && it.frameCount == 10 }
        val variant = original.selectedVariant.basename
        val size = requireNotNull(widgetSizeAt(sprite.originalWidth, sprite.originalHeight, 95, sprite.resizeKind))
        val updated = repository.resizeWidget(variant, sprite.globalIndex, sprite.type, sprite.sequenceId,
            sprite.x, sprite.y, size.width, size.height, false)
        val resized = updated.widgets.single { it.globalIndex == sprite.globalIndex }
        val target = SpriteFrameTarget(updated.projectId, variant, resized.globalIndex, resized.sequenceId, resized.x, resized.y)
        val frame = repository.spriteFrames(target).first()
        assertEquals(sprite.originalWidth to sprite.originalHeight, frame.originalWidth to frame.originalHeight)
        assertEquals(size.width to size.height, frame.preview.width to frame.preview.height)
    }

    @Test fun aWorldTimeColonBlinksInPlaceAndUndoRestoresItsStillImage() = runBlocking {
        val archive = root.resolve("SM-R390_00011_World-Time.zip")
        assumeTrue("needs the legacy World Time archive", Files.isRegularFile(archive))
        val imported = repository.importProject(Uri.fromFile(archive.toFile()).toString())
        val snapshot = repository.openProject(imported.id)
        val colon = snapshot.widgets.single { it.category == WidgetCategory.IMAGE &&
            it.width == 20 && it.height == 70 && it.placement == WidgetPlacement.CANVAS }
        val variant = snapshot.selectedVariant.basename
        val updated = repository.blinkImage(variant, colon.globalIndex, colon.sequenceId, colon.x, colon.y, 500)
        val animation = updated.widgetAnimations.single { it.globalIndex == colon.globalIndex }
        assertEquals(500, animation.periodMs)
        assertEquals(2, animation.frames.size)
        assertTrue(animation.frames.last().argb.all { it ushr 24 == 0 })
        val moved = updated.widgets.single { it.globalIndex == colon.globalIndex }
        assertEquals(colon.drawLeft to colon.drawTop, moved.drawLeft to moved.drawTop)
        val undone = repository.undo()
        assertEquals(WidgetCategory.IMAGE, undone.widgets.single { it.globalIndex == colon.globalIndex }.category)
    }

    @Test fun renderedMinuteHandIsSelectableAndKeepsItsReadingThroughSweepAndTintEdits() = runBlocking {
        val snapshot = repository.openPackage(face("00046"))
        val hand = snapshot.canvasWidgets.single { it.category == WidgetCategory.HAND && it.sequenceId == 9 }
        assertEquals(listOf(9), hand.readingSources)
        assertEquals("minute", hand.sourceLabel)
        assertTrue(hand.sampledBounds != null)
        assertTrue(hand.canResize)
        assertTrue(hand.canTintArtwork)
        val variant = snapshot.selectedVariant.basename
        val swept = repository.setHandSweep(variant, hand.globalIndex, hand.sequenceId, hand.x, hand.y,
            HandSweep(-90, 270), false)
        val moved = swept.canvasWidgets.single { it.globalIndex == hand.globalIndex }
        assertEquals(HandSweep(-90, 270), moved.handSweep)
        assertEquals(hand.readingSources, moved.readingSources)
        assertEquals(hand.drawLeft to hand.drawTop, moved.drawLeft to moved.drawTop)
        assertTrue(moved.sampledBounds != hand.sampledBounds)
        val colored = repository.recolorWidget(variant, moved.globalIndex, moved.type, moved.sequenceId,
            moved.x, moved.y, red, false)
        assertEquals(red, colored.widgets.single { it.globalIndex == moved.globalIndex }.artworkTint)
    }

    @Test fun aPictureArrivesWhereItWasPlacedAndCostsWhatWasShown() = runBlocking {
        val s = repository.openPackage(face("00112"))
        val before = s.containerBytes
        val prepared = repository.preparePicture(png(600, 400), s.projectId, s.selectedVariant.basename)
        assertEquals("fitted to the panel width", 256 to 171, prepared.width to prepared.height)
        assertEquals(256 to 171, prepared.preview.width to prepared.preview.height)
        assertEquals("a transparent quarter needs alpha", false, prepared.opaque)
        val medium = requireNotNull(prepared.defaultSize)
        assertEquals(PictureSizePreset.MEDIUM, medium.preset)

        val added = repository.addPicture(prepared.handle, s.projectId, s.selectedVariant.basename,
            medium.percent, 10, 20)
        assertEquals("shown cost is actual cost",
            pictureAddedBytes(medium.width, medium.height, prepared.opaque), added.containerBytes - before)
        val widget = added.widgets.last()
        assertEquals(AddedWidgetKind.PICTURE, widget.addedKind)
        assertNull(widget.importedFromFaceId)
        assertEquals(medium.width to medium.height, widget.width to widget.height)
        assertEquals(10 to 20, widget.drawLeft to widget.drawTop)
        assertEquals("resizes are measured from the whole picture", 256 to 171, widget.originalWidth to widget.originalHeight)
        assertTrue(widget.canResize)
        assertEquals(EditKind.PICTURE, added.undoKind)
        assertTrue(checkpoint(s.projectId).startsWith("{\"schema\":5,\"lineage\":{"))
    }

    @Test fun aPictureReopensAndResizesFromItsBaseline() = runBlocking {
        var s = repository.openPackage(face("00112"))
        s = add(s, png(512, 256, red, clearQuarter = false), PictureSizePreset.SMALL)
        assertEquals(64 to 32, s.widgets.last().width to s.widgets.last().height)

        repository = repository()
        s = repository.openProject(s.projectId)
        val picture = s.widgets.last()
        assertEquals(AddedWidgetKind.PICTURE, picture.addedKind)
        assertEquals(256 to 128, picture.originalWidth to picture.originalHeight)
        s = repository.resizeWidget(s.selectedVariant.basename, picture.globalIndex, picture.type, picture.sequenceId,
            picture.x, picture.y, 256, 128, false)
        val full = s.widgets.single { it.globalIndex == picture.globalIndex }
        assertEquals(256 to 128, full.width to full.height)
        assertEquals("a picture as wide as the face is still a widget", WidgetPlacement.CANVAS, full.placement)
    }

    /** The tint can be replaced or reset and follows the picture through resizing and reopening. */
    @Test fun aColouredPictureDrawsOnTopInItsColourAndKeepsItWhenResized() = runBlocking {
        var s = repository.openPackage(face("00106"))
        s = add(s, png(300, 300, 0xFFFFFFFF.toInt(), clearQuarter = false), PictureSizePreset.LARGE, tint = red)
        fun centre(snapshot: EditorSnapshot): Int {
            val picture = snapshot.widgets.last()
            val frame = snapshot.composedPreview
            return frame.argb[(picture.drawTop + picture.height / 2) * frame.width + picture.drawLeft + picture.width / 2]
        }
        assertEquals(red, centre(s))
        val picture = s.widgets.last()
        s = repository.resizeWidget(s.selectedVariant.basename, picture.globalIndex, picture.type, picture.sequenceId,
            picture.x, picture.y, picture.originalWidth / 2, picture.originalHeight / 2, false)
        assertEquals("the tint survives a resize", red, centre(s))
        assertTrue(s.widgets.last().canTintArtwork)
        val blue = 0xFF0000FF.toInt()
        s = repository.recolorWidget(s.selectedVariant.basename, picture.globalIndex, picture.type,
            picture.sequenceId, picture.x, picture.y, blue, false)
        assertEquals(blue, centre(s))
        assertTrue(checkpoint(s.projectId).startsWith("{\"schema\":7,"))
        repository = repository()
        s = repository.openProject(s.projectId)
        assertEquals(blue, s.widgets.last().artworkTint)
        s = repository.resetWidgetColor(s.selectedVariant.basename, picture.globalIndex, picture.type,
            picture.sequenceId, picture.x, picture.y, false)
        assertEquals(0xFFFFFFFF.toInt(), centre(s))
        assertTrue(checkpoint(s.projectId).startsWith("{\"schema\":5,"))
    }

    /** One colour rule on both pages: a background picked white and coloured blue is blue. */
    @Test fun aColouredBackgroundIsRecolouredByBrightness() = runBlocking {
        repository.openPackage(face("00112"))
        val white = png(256, 402, 0xFFFFFFFF.toInt(), clearQuarter = false)
        val plain = repository.replaceBackground(white, ImagePlacement(fit = ImageFit.STRETCH))
        val coloured = repository.replaceBackground(white, ImagePlacement(fit = ImageFit.STRETCH, tint = 0xFF0000FF.toInt()))
        val corner = 3 * plain.preview.width + 3
        assertEquals(0xFFFFFFFF.toInt(), plain.composedPreview.argb[corner])
        assertEquals(0xFF0000FF.toInt(), coloured.composedPreview.argb[corner])
    }

    @Test fun deletingTheLastPictureGivesBackTheFaceAndAnOlderSchema() = runBlocking {
        var s = repository.openPackage(face("00112"))
        val pristine = bytes()
        s = add(s, png(120, 120))
        val picture = s.widgets.last()
        s = repository.removeWidget(s.selectedVariant.basename, picture.globalIndex, picture.type, picture.sequenceId,
            picture.x, picture.y, requireFinal = false, applyToAllStyles = false)
        assertArrayEquals(pristine, bytes())
        val saved = checkpoint(s.projectId)
        assertTrue(saved.startsWith("{\"schema\":3,"))
        assertTrue("no picture table is left behind", !saved.contains("importOrigins"))
    }

    @Test fun undoAndRedoTakeAPictureAwayAndBack() = runBlocking {
        var s = repository.openPackage(face("00112"))
        val before = bytes()
        s = add(s, png(200, 50))
        val after = bytes()
        s = repository.undo()
        assertArrayEquals(before, bytes())
        assertEquals(EditKind.PICTURE, s.redoKind)
        s = repository.redo()
        assertArrayEquals(after, bytes())
        assertEquals(AddedWidgetKind.PICTURE, s.widgets.last().addedKind)
    }

    @Test fun aDuplicateProjectAndAnArchiveCarryThePicture() = runBlocking {
        var s = repository.openPackage(face("00112"))
        val prepared = repository.preparePicture(png(120, 90), s.projectId, s.selectedVariant.basename)
        assertEquals("small enough to keep whole", PictureSizePreset.ORIGINAL, prepared.defaultSize?.preset)
        s = repository.addPicture(prepared.handle, s.projectId, s.selectedVariant.basename, 100, 60, 150)
        val edited = bytes()

        val copy = repository.duplicateProject(s.projectId)
        assertEquals(AddedWidgetKind.PICTURE, repository.openProject(copy.id).widgets.last().addedKind)
        assertArrayEquals(edited, bytes())

        val transfers = File(context.cacheDir, "transfers").apply { mkdirs() }
        val archive = Uri.fromFile(File(transfers, "picture.zip")).toString()
        repository.exportProject(s.projectId, archive)
        val imported = repository.importProject(archive)
        assertEquals(AddedWidgetKind.PICTURE, repository.openProject(imported.id).widgets.last().addedKind)
        assertArrayEquals(edited, bytes())

        // The same archive claiming schema 4, which predates pictures, is refused: a build
        // that reads 4 would keep the widget and lose what it is.
        val older = File(transfers, "older.zip")
        older.writeBytes(rewritten(File(transfers, "picture.zip").readBytes()) { _, text ->
            text.replace("\"schema\":5", "\"schema\":4")
        })
        try {
            repository.importProject(Uri.fromFile(older).toString())
            fail("a picture under schema 4 was accepted")
        } catch (expected: Exception) {
            // Refused, and no half-made project is left behind.
        }
        assertEquals(3, repository.observeProjects().first().size)
    }

    /** A turned picture is still a widget, however large: never taken for the background. */
    @Test fun aLargePictureTurnedStaysAWidget() = runBlocking {
        // A small face: a 200 × 400 picture turned to 45° needs room 00112 does not have.
        var s = repository.openPackage(face("00006"))
        // Kept whole, so its own size is also the largest: offered once, as Original.
        s = add(s, png(200, 400, red, clearQuarter = false), PictureSizePreset.ORIGINAL)
        val tall = s.widgets.last()
        assertEquals(200 to 400, tall.width to tall.height)
        s = repository.rotateWidget(s.selectedVariant.basename, tall.globalIndex, tall.sequenceId,
            tall.x, tall.y, 450, false)
        val turned = s.widgets.single { it.globalIndex == tall.globalIndex }
        assertEquals(WidgetPlacement.CANVAS, turned.placement)
        assertTrue(turned.canResize)
    }

    private fun rewritten(archive: ByteArray, edit: (String, String) -> String): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { out ->
            ZipInputStream(archive.inputStream()).use { input ->
                generateSequence { input.nextEntry }.forEach { entry ->
                    val data = input.readBytes()
                    out.putNextEntry(ZipEntry(entry.name))
                    out.write(if (entry.name.endsWith(".json")) edit(entry.name, data.decodeToString()).encodeToByteArray() else data)
                    out.closeEntry()
                }
            }
        }
        return output.toByteArray()
    }
}
