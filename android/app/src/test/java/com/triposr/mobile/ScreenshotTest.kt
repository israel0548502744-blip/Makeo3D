package com.triposr.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.triposr.mobile.ui.BottomNav
import com.triposr.mobile.ui.CreateScreen
import com.triposr.mobile.ui.DiagnosticsScreen
import com.triposr.mobile.ui.HomeScreen
import com.triposr.mobile.ui.Panel
import com.triposr.mobile.ui.ProcessingScreen
import com.triposr.mobile.ui.ProjectsScreen
import com.triposr.mobile.ui.ResultScreen
import com.triposr.mobile.ui.SettingsScreen
import com.triposr.mobile.ui.SpaceBackground
import com.triposr.mobile.ui.TripoTheme
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.sqrt

/**
 * Renders every screen with realistic fake data so the design can be reviewed from CI
 * (the images are pushed to the ui-screenshots branch). Phone size ≈ Galaxy S25 Ultra.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun shot(name: String, nav: Screen? = null, content: @Composable () -> Unit) {
        captureRoboImage("build/screenshots/$name.png") {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TripoTheme(animations = false) {
                    Box(Modifier.fillMaxSize()) {
                        SpaceBackground()
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f)) { content() }
                            if (nav != null) BottomNav(nav)
                        }
                    }
                }
            }
        }
    }

    private fun sampleImage(hue: Int = 0): Bitmap {
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFDDE6F0.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val colors = intArrayOf(0xFFE07A3F.toInt(), 0xFF7C5CFF.toInt(), 0xFF2EB88A.toInt(), 0xFFE0457B.toInt())
        p.color = colors[hue % colors.size]
        c.drawOval(RectF(206f, 70f, 306f, 170f), p)
        c.drawRoundRect(RectF(186f, 175f, 326f, 340f), 50f, 50f, p)
        c.drawRoundRect(RectF(196f, 330f, 246f, 470f), 25f, 25f, p)
        c.drawRoundRect(RectF(266f, 330f, 316f, 470f), 25f, 25f, p)
        return bmp
    }

    private fun sphere(): Mesh {
        val res = 48; val r = TripoEngine.RADIUS; val step = 2 * r / (res - 1)
        val f = FloatArray(res * res * res) { idx ->
            val x = -r + idx / (res * res) * step; val y = -r + idx / res % res * step; val z = -r + idx % res * step
            0.5f - sqrt(x * x + y * y + z * z)
        }
        return SurfaceNets.extract(f, res, r)
    }

    @Before
    fun setUp() {
        // The test machine's language is English; the app's main language is Hebrew.
        I18n.setChoice(ctx, I18n.Choice.HE); I18n.init(ctx)
        com.triposr.mobile.ui.Appearance.set(ctx, com.triposr.mobile.ui.Look.DARK)
        ReflectionHelpers.setStaticField(Build::class.java, "SOC_MANUFACTURER", "QTI")
        ReflectionHelpers.setStaticField(Build::class.java, "SOC_MODEL", "SM8750")
        // Model downloaded.
        val models = ctx.getSharedPreferences("models", Context.MODE_PRIVATE).edit()
        for (n in ModelStore.FILES) {
            val f = ModelStore.file(ctx, n).apply { parentFile?.mkdirs() }
            RandomAccessFile(f, "rw").use { it.setLength(1000) }
            models.putLong("size_$n", 1000)
        }
        models.putBoolean("complete", true).commit()
        // Device test done: NPU failed, GPU works.
        val results = JSONObject()
            .put("NPU", JSONObject().put("support", "FAILED").put("ms", 0.0).put("detail", "QNN graph finalize failed"))
            .put("GPU", JSONObject().put("support", "OK").put("ms", 41.0).put("detail", ""))
            .put("CPU", JSONObject().put("support", "OK").put("ms", 0.0).put("detail", ""))
        ctx.getSharedPreferences("capabilities", Context.MODE_PRIVATE).edit()
            .putString("results", results.toString()).putInt("build", BuildConfig.VERSION_CODE).commit()
        // Saved projects with thumbnails.
        for (i in 0 until 5) {
            val p = Project("p$i", "מודל ${i + 1}", 1_760_000_000_000 + i * 3_600_000L, "GPU", "בינונית", 32.4 + i, 3631, 7284)
            val dir = p.dir(ctx).apply { mkdirs() }
            File(dir, "thumb.png").outputStream().use { sampleImage(i).compress(Bitmap.CompressFormat.PNG, 100, it) }
            File(dir, "meta.json").writeText(JSONObject().put("name", p.name).put("created", p.created)
                .put("backend", p.backend).put("quality", p.quality).put("seconds", p.seconds)
                .put("vertices", p.vertices).put("triangles", p.triangles).toString())
        }
        Gallery.reload()
        Maker.job = null
        PhotoInput.input = null
        PhotoInput.framed = null
        PhotoInput.preview = null
    }

    @Test fun home() = shot("01_home", Screen.Home) { HomeScreen() }

    @Test fun createEmpty() = shot("02_create_empty") { CreateScreen({}, {}, {}) }

    @Test fun createWithImage() {
        PhotoInput.input = sampleImage()
        shot("03_create_image") { CreateScreen({}, {}, {}) }
    }

    @Test fun createWithWarnings() {
        val img = sampleImage(1)
        PhotoInput.input = img
        PhotoInput.preview = Preview(img, true, sampleImage(2), listOf(ImageIssue.FLAT, ImageIssue.BACKGROUND_FAILED))
        shot("11_create_warnings") { CreateScreen({}, {}, {}) }
        PhotoInput.preview = null
    }

    @Test fun processing() {
        PhotoInput.framed = sampleImage()
        Maker.job = JobState(stage = Stage.FIELD, stageProgress = 0.62f, status = "בניית שדה תלת־ממד", backend = Backend.GPU)
        shot("04_processing") { ProcessingScreen() }
    }

    @Test fun processingError() {
        PhotoInput.framed = sampleImage()
        Maker.job = JobState(stage = Stage.LOAD, error = "לא הצלחתי לטעון את המודל על NPU", backend = Backend.NPU)
        shot("05_processing_error") { ProcessingScreen() }
    }

    private fun openModel() {
        val m = sphere()
        AppState.mesh = m
        AppState.originalMesh = m
        AppState.project = Gallery.projects.first()
    }

    /** The finished model, and each of its panels. */
    @Test fun result() {
        openModel()
        shot("06_result") { ResultScreen() }
        for (p in Panel.entries) shot("06_result_${p.name.lowercase()}") { ResultScreen(p) }
        AppState.mesh = sphere()  // not the saved one: the "unsaved" line shows
        shot("06_result_unsaved") { ResultScreen() }
    }

    /** The same photo by both models, and the edit panel that leads there. */
    @Test fun compare() {
        openModel()
        val a = Gallery.projects[0]
        Maker.compared = listOf(a.copy(kind = "TRIPOSG", triangles = 412_000, seconds = 96.0), Gallery.projects[1].copy(kind = "TRIPOSR"))
        shot("36_both_models") { com.triposr.mobile.ui.CompareScreen() }
    }

    @Test fun printTools() {
        openModel()
        shot("38_base_dialog") { com.triposr.mobile.ui.BaseDialog("נועה", {}) {} }
        shot("42_paint_colors") {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(20.dp)) {
                com.triposr.mobile.ui.PaintColors(androidx.compose.ui.graphics.Color(0xFFE5322D), false, {}) {}
            }
        }
        shot("43_style_dialog") { com.triposr.mobile.ui.StyleDialog({}) { _, _ -> } }
        shot("44_join_dialog") { com.triposr.mobile.ui.JoinDialog(Gallery.projects.first(), {}) {} }
        val j = Joiner(sphere(), sphere())
        shot("45_join_panel") { com.triposr.mobile.ui.JoinPanel(j, j.at(Joiner.Spot.TOP, 0.35f), false, {}, {}) {} }
        shot("40_album_dialog") { com.triposr.mobile.ui.AlbumDialog(Gallery.projects.first()) {} }
        shot("39_parts_dialog") { com.triposr.mobile.ui.PartsDialog(Printability.prepared(sphere()).report, {}) { _, _ -> } }
    }

    @Test fun photoGood() {
        val img = sampleImage(1)
        PhotoInput.input = img
        PhotoInput.preview = Preview(img, true, img, emptyList())
        shot("37_photo_good") { CreateScreen({}, {}, {}) }
        PhotoInput.preview = null
    }

    @Test fun photoQueue() {
        PhotoInput.input = sampleImage(1)
        for (i in 0..5) PhotoQueue.items.add(PhotoQueue.Item(java.io.File("x$i"), sampleImage(i % 3)))
        try {
            shot("46_photo_queue") { CreateScreen({}, {}, {}) }
            PhotoInput.framed = sampleImage()
            Maker.job = JobState(stage = Stage.FIELD, stageProgress = 0.62f, status = "בניית שדה תלת־ממד", backend = Backend.GPU, number = 2)
            shot("47_queue_running") { ProcessingScreen() }
        } finally { PhotoQueue.items.clear(); PhotoInput.input = null; Maker.job = null }
    }

    @Test fun nameList() {
        AppState.extraKind = Creations.Kind.NAME
        AppState.draft = AppState.Draft(Creations.Kind.NAME, "נועה\nאיתי\nיעל\nדניאל\nתמר", Creations.Options(many = true), null)
        shot("48_name_list") { com.triposr.mobile.ui.ExtraScreen() }
        shot("52_coin") { com.triposr.mobile.ui.CoinSizeDialog(sampleImage(), {}) {} }
        shot("51_chess") { com.triposr.mobile.ui.ChessScreen(Gallery.projects.take(3).withIndex().associate { (i, p) -> Chess.Role.entries[i] to p }) }
        AppState.extraKind = Creations.Kind.TOY
        AppState.draft = AppState.Draft(Creations.Kind.TOY, "דני", Creations.Options(sizeMm = 90f, alt = true), sampleImage())
        shot("50_toy") { com.triposr.mobile.ui.ExtraScreen() }
        shot("49_video_dialog") { com.triposr.mobile.ui.VideoDialog({}) {} }
    }

    @Test fun extras() = shot("13_extra") { com.triposr.mobile.ui.ExtraScreen() }

    @Test fun gallery() = shot("07_gallery", Screen.Projects) { ProjectsScreen() }

    @Test @Config(qualifiers = "w411dp-h2300dp-xhdpi") fun settingsWhole() = shot("41_settings_whole", Screen.More) { SettingsScreen() }

    @Test fun settings() = shot("08_settings", Screen.More) { SettingsScreen() }

    @Test fun diagnostics() {
        Health.clear()
        Health.report("ספריות מערכת", "חסרות: libQnnHtp.so")
        Health.report("אחסון", "נשארו 1500 MB פנויים. הורדת מודלים נוספים דורשת יותר", Health.Level.WARNING)
        shot("09_diagnostics") { DiagnosticsScreen() }
        Health.clear()
    }

    @Test fun models() = shot("14_models") { com.triposr.mobile.ui.ModelsScreen() }

    /** What is offered when a photo is ready and no model is: on a strong, a mid-range and a basic phone. */
    @Test fun modelNeeded() {
        ctx.getSharedPreferences("models", Context.MODE_PRIVATE).edit().clear().commit()
        for ((name, advice) in listOf(
            "32_needed_strong" to com.triposr.mobile.DeviceTier.Advice(DeviceTier.Tier.STRONG, true, false),
            "34_needed_basic" to com.triposr.mobile.DeviceTier.Advice(DeviceTier.Tier.WEAK, false, false))) {
            val options = com.triposr.mobile.ui.ModelInfo.possible(ctx, advice)
            shot(name) { Box(Modifier.padding(20.dp)) { com.triposr.mobile.ui.ModelNeededCard(com.triposr.mobile.ui.ModelInfo.recommended(advice), options, advice) {} } }
        }
    }

    @Test fun photoTips() {
        com.triposr.mobile.ui.PhotoTips.show = true
        shot("35_photo_tips") { com.triposr.mobile.ui.PhotoTipsOverlay() }
        com.triposr.mobile.ui.PhotoTips.show = false
    }

    @Test fun sculpt() {
        shot("31_sculpt") { com.triposr.mobile.ui.SculptScreen() }
        shot("31_sculpt_shapes") { com.triposr.mobile.ui.SculptScreen(ready = true) }
    }

    @Test fun tour() {
        com.triposr.mobile.ui.Tour.step = 4
        AppState.navigateRoot(Screen.Home)  // the tour lights a part up only on its own screen
        // One frame is captured, before a screen part can report where it is: say where the cards are.
        com.triposr.mobile.ui.Tour.bounds["cards"] = androidx.compose.ui.geometry.Rect(60f, 1203f, 1175f, 1904f)
        shot("30_tour", Screen.Home) { Box(Modifier.fillMaxSize()) { HomeScreen(); com.triposr.mobile.ui.TourOverlay() } }
        com.triposr.mobile.ui.Tour.step = -1
    }

    @Test fun tryNow() {
        com.triposr.mobile.ui.Tour.step = 2
        shot("36_try_now", Screen.Home) { Box(Modifier.fillMaxSize()) { HomeScreen(); com.triposr.mobile.ui.TourOverlay() } }
        com.triposr.mobile.ui.Tour.step = -1
    }

    @Test fun keyringPictures() = shot("38_logo_keyrings") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            com.triposr.mobile.ui.Logo(176)
            for (s in com.triposr.mobile.Templates.TagStyle.entries)
                com.triposr.mobile.ui.KeyringPicture("ישראל", s, Modifier.fillMaxWidth().height(140.dp))
        }
    }

    @Test fun meshRender() {
        // The project-card picture drawn on the CPU: a cylinder in clay, and a cube colored by its height.
        val cyl = com.triposr.mobile.Sculpt.shape(com.triposr.mobile.Sculpt.Shape.CYLINDER, 60f).first
        val cube = com.triposr.mobile.Sculpt.shape(com.triposr.mobile.Sculpt.Shape.CUBE, 60f).first
        for (v in 0 until cube.vertexCount) {
            val y = cube.positions[v * 3 + 1]
            cube.colors[v * 3] = 0.9f; cube.colors[v * 3 + 1] = 0.4f + y * 0.01f; cube.colors[v * 3 + 2] = 0.3f
        }
        val a = com.triposr.mobile.MeshRender.render(cyl, colors = false)
        val b = com.triposr.mobile.MeshRender.render(cube)
        shot("39_render") {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(24.dp)) {
                androidx.compose.foundation.Image(a.asImageBitmap(), null, Modifier.fillMaxWidth().height(300.dp))
                androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().height(300.dp))
            }
        }
    }

    @Test fun whatsNew() {
        com.triposr.mobile.ui.WhatsNew.show = true
        shot("37_whats_new") { com.triposr.mobile.ui.WhatsNewOverlay() }
        com.triposr.mobile.ui.WhatsNew.show = false
    }

    /** Everything that can be made, and one group of it. */
    @Test fun navigation() {
        AppState.category = ""; shot("20_make", Screen.Make) { com.triposr.mobile.ui.MakeScreen() }
        AppState.category = "TEXT"; shot("21_category", Screen.Make) { com.triposr.mobile.ui.MakeScreen() }
        AppState.category = ""
    }
    @Test fun navigationEnglish() = english {
        AppState.category = ""; shot("en_20_make", Screen.Make) { com.triposr.mobile.ui.MakeScreen() }
        openModel(); shot("en_06_result") { ResultScreen() }
        shot("en_06_result_edit") { ResultScreen(Panel.EDIT) }
        shot("en_06_result_share") { ResultScreen(Panel.SHARE) }
        shot("en_31_sculpt") { com.triposr.mobile.ui.SculptScreen() }
    }

    /** The main screens in the light look. */
    @Test fun light() {
        com.triposr.mobile.ui.Appearance.set(ctx, com.triposr.mobile.ui.Look.LIGHT)
        try {
            shot("light_01_home", Screen.Home) { HomeScreen() }
            PhotoInput.input = sampleImage(); shot("light_03_create_image") { CreateScreen({}, {}, {}) }; PhotoInput.input = null
            shot("light_07_gallery", Screen.Projects) { ProjectsScreen() }
            shot("light_08_settings", Screen.More) { SettingsScreen() }
            shot("light_14_models") { com.triposr.mobile.ui.ModelsScreen() }
            AppState.category = ""; shot("light_20_make", Screen.Make) { com.triposr.mobile.ui.MakeScreen() }
            AppState.extraKind = Creations.Kind.MOLD; shot("light_x_mold") { com.triposr.mobile.ui.ExtraScreen() }
            openModel(); shot("light_06_result") { ResultScreen(Panel.EDIT) }
        } finally { com.triposr.mobile.ui.Appearance.set(ctx, com.triposr.mobile.ui.Look.DARK) }
    }

    /** Every print product's screen, and the full product menu scrolled to its end. */
    @Test fun crafts() {
        for (k in Creations.Kind.entries) { AppState.extraKind = k; shot("x_${k.name.lowercase()}") { com.triposr.mobile.ui.ExtraScreen() } }
    }
    @Test fun craftsEnglish() = english {
        for (k in Creations.Kind.entries) { AppState.extraKind = k; shot("en_x_${k.name.lowercase()}") { com.triposr.mobile.ui.ExtraScreen() } }
    }

    @Test fun legal() = shot("16_legal") { com.triposr.mobile.ui.LegalScreen() }

    /** The same screens in English (left-to-right). */
    private fun english(block: () -> Unit) {
        I18n.setChoice(ctx, I18n.Choice.EN); I18n.init(ctx)
        try { block() } finally { I18n.setChoice(ctx, I18n.Choice.HE); I18n.init(ctx) }
    }

    @Test fun homeEnglish() = english { shot("en_01_home", Screen.Home) { HomeScreen() } }
    @Test fun createEnglish() = english { PhotoInput.input = sampleImage(); shot("en_03_create_image") { CreateScreen({}, {}, {}) } }
    @Test fun settingsEnglish() = english { shot("en_08_settings", Screen.More) { SettingsScreen() } }
    @Test fun modelsEnglish() = english { shot("en_14_models") { com.triposr.mobile.ui.ModelsScreen() } }
    @Test fun legalEnglish() = english { shot("en_16_legal") { com.triposr.mobile.ui.LegalScreen() } }

    @Test fun homeModelMissing() {
        ctx.getSharedPreferences("models", Context.MODE_PRIVATE).edit().clear().commit()
        shot("10_home_no_model", Screen.Home) { HomeScreen() }
        shot("10_models_missing") { com.triposr.mobile.ui.ModelsScreen() }
    }
}
