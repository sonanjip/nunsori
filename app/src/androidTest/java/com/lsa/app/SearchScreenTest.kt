package com.lsa.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.lsa.app.data.db.*
import com.lsa.app.indexing.AutoIndexMode
import com.lsa.app.ml.embedding.Quant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.io.File

class SearchScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun mixedResultsOpenTheMatchingExcerpt() {
        val app = rule.activity.application as LsaApplication
        val c = app.container
        val dao = c.db.itemDao()
        val image = File(app.cacheDir, "seaside.png")
        val fake = FakeEmbedder("sonanjip-review")
        val capture = InstrumentationRegistry.getArguments().getString("capture") == "true"
        fun hold() { if (capture) SystemClock.sleep(2_800) }

        val bitmap = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(252, 228, 187))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(225, 137, 71)
        canvas.drawCircle(362f, 94f, 42f, paint)
        paint.color = Color.rgb(40, 107, 139)
        canvas.drawRect(0f, 190f, 480f, 360f, paint)
        paint.color = Color.rgb(132, 186, 185)
        for (y in listOf(231f, 269f, 310f)) canvas.drawRoundRect(38f, y, 292f, y + 10f, 5f, 5f, paint)
        image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()

        val previousModel = runBlocking { c.settings.embeddingModelId.first() }
        val ids = mutableListOf<Long>()
        try {
            runBlocking {
                c.settings.completeOnboarding(AutoIndexMode.MANUAL, 180, true)
                c.settings.setEmbeddingModelId(fake.modelId)
                c.models.embedderOverride = { fake }
                val vector = Quant.encode(fake.embedQuery("seaside"))
                suspend fun add(kind: ItemKind, name: String, type: SegmentType, text: String, page: Int? = null) {
                    val id = dao.insertItem(
                        ItemEntity(
                            sourceKey = "review:$name", kind = kind, uri = Uri.fromFile(image).toString(),
                            folderKey = "Review", displayName = name, mimeType = null, sizeBytes = image.length(),
                            modifiedAt = 1, title = null, durationMs = null, pageCount = page, width = 0, height = 0,
                            dateTaken = null, latitude = null, longitude = null, status = ItemStatus.DONE,
                            error = null, embeddingModelId = fake.modelId, pipelineKey = "review", progress = 0, indexedAt = 1,
                        ),
                    )
                    ids += id
                    dao.insertSegments(listOf(SegmentEntity(0, id, type, 0, null, null, page, text, vector, null)))
                }
                add(ItemKind.IMAGE, "Seaside.png", SegmentType.OCR_TEXT, "Seaside field trip")
                add(ItemKind.DOC, "Field notes.pdf", SegmentType.TEXT_CHUNK, "Seaside field trip starts at the north pier. The group meets at 9 AM.", 2)
            }
            val menu = rule.onNodeWithContentDescription("Open menu")
            rule.waitUntil(10_000) { runCatching { menu.assertIsDisplayed() }.isSuccess }
            menu.performClick()
            rule.onNode(hasText("Search") and hasClickAction()).performClick()
            val query = rule.onNode(hasSetTextAction())
            hold()
            query.performTextInput("seaside")
            query.performImeAction()
            val document = rule.onNodeWithText("Field notes.pdf", substring = true)
            rule.waitUntil(10_000) { runCatching { document.assertIsDisplayed() }.isSuccess }
            rule.onNodeWithText("Seaside.png").assertIsDisplayed()
            hold()
            document.performClick()
            rule.onNodeWithText("Field notes.pdf").assertIsDisplayed()
            hold()
        } finally {
            runBlocking {
                dao.deleteItems(ids)
                c.settings.setEmbeddingModelId(previousModel)
            }
            c.models.embedderOverride = null
            image.delete()
        }
    }
}
