package com.triposr.mobile

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.triposr.mobile.ui.Actions
import com.triposr.mobile.ui.BottomNav
import com.triposr.mobile.ui.C
import com.triposr.mobile.ui.CreateScreen
import com.triposr.mobile.ui.LegalScreen
import com.triposr.mobile.ui.ModelsScreen
import com.triposr.mobile.ui.TermsDialog
import com.triposr.mobile.ui.isRoot
import com.triposr.mobile.ui.DiagnosticsScreen
import com.triposr.mobile.ui.HomeScreen
import com.triposr.mobile.ui.ProcessingScreen
import com.triposr.mobile.ui.ProjectsScreen
import com.triposr.mobile.ui.ResultScreen
import com.triposr.mobile.ui.SettingsScreen
import com.triposr.mobile.ui.SpaceBackground
import com.triposr.mobile.ui.TripoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    /** Set by the widget's "create" button: open the gallery as soon as the UI is up. */
    private var pendingPick by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        com.triposr.mobile.ui.Appearance.load(this)
        setContent {
            TripoTheme {
                // Dark icons in the status and navigation bars on the light look.
                val dark = com.triposr.mobile.ui.C.dark
                androidx.compose.runtime.SideEffect {
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark
                    }
                }
                App()
            }
        }
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        TouchLog.onTouch(this, ev)
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) StressTest.stopByUser("touch")
        return super.dispatchTouchEvent(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        // Test builds: the CI stress job seeds projects and starts the stress test through adb.
        if (!BuildConfig.STORE && intent != null) {
            intent.getIntExtra("qa_seed", 0).takeIf { it > 0 }?.let {
                Settings.acceptTerms(this); com.triposr.mobile.ui.Tour.finish(this, stay = true)
                StressTest.seed(it)
            }
            if (intent.getBooleanExtra("qa_video", false)) StressTest.videos()
            intent.getIntExtra("qa_stress", 0).takeIf { it > 0 }?.let { StressTest.start(it) { r -> CrashLog.log("QA stress result: ${r}") } }
        }
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { uri ->
                    Actions.loadBitmap(this, uri)?.let {
                        val busy = AppState.isRunning
                        AppState.offer(it, Actions.sourceInfo(this, uri))
                        if (busy) Actions.toast(this, tr("התמונה נוספה לתור")) else AppState.navigate(Screen.Create)
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                if (uris.isNotEmpty()) { addPhotos(uris); AppState.navigate(if (AppState.isRunning) Screen.Processing else Screen.Create) }
            }
            CreateWidget.ACTION_CREATE -> { AppState.startNew(); pendingPick = AppState.input == null }
            CreateWidget.ACTION_PROJECTS -> AppState.navigateRoot(Screen.Projects)
            ProcessingService.ACTION_RESULT -> AppState.showResult()
        }
    }

    /** Several photos: they wait in line and become models one after the other. */
    private fun addPhotos(uris: List<Uri>) {
        if (uris.size > PhotoQueue.MAX) Actions.toast(this, tr("עד {0} תמונות בפעם אחת", PhotoQueue.MAX))
        AppState.addPhotos(uris.map { u -> { Actions.loadBitmap(applicationContext, u) } }) { bad ->
            Actions.toast(this, tr("{0} תמונות לא נפתחו", bad))
        }
    }

    @androidx.compose.runtime.Composable
    private fun App() {
        val ctx = LocalContext.current
        val onImage: (Uri?) -> Unit = { uri ->
            if (uri != null) Actions.loadBitmap(ctx, uri)?.let { if (AppState.isRunning) Actions.toast(ctx, tr("התמונה נוספה לתור")); AppState.offer(it, Actions.sourceInfo(ctx, uri)) }
                ?: Actions.toast(ctx, tr("לא הצלחתי לפתוח את התמונה"))
        }
        val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), onImage)
        val several = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(PhotoQueue.MAX)) { if (it.isNotEmpty()) addPhotos(it) }
        val files = rememberLauncherForActivityResult(ActivityResultContracts.GetContent(), onImage)
        val cameraUri = remember { Actions.cameraUri(ctx) }
        val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            if (ok) onImage(cameraUri)
        }
        val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

        var retired by remember { mutableStateOf<RemoteConfig.Retired?>(null) }
        LaunchedEffect(Unit) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            // No network means no answer: the app keeps working offline.
            retired = runCatching { RemoteConfig.retired() }
                .onFailure { CrashLog.log("Remote config failed: ${it.message}") }.getOrNull()
            AppState.update = runCatching { withContext(Dispatchers.IO) { Updater.check() } }
                .onFailure {
                    CrashLog.log("Update check failed: ${it.message}")
                    Health.report(tr("בדיקת עדכונים"), tr("לא הצלחתי לבדוק עדכונים: {0}", it.message), Health.Level.WARNING)
                }.getOrNull()
        }
        LaunchedEffect(pendingPick) {
            if (pendingPick) {
                pendingPick = false
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }

        val screen = AppState.screen
        BackHandler(enabled = AppState.backStack.size > 1) { AppState.back() }
        BackHandler(enabled = StressTest.running) { StressTest.stopByUser("back") }
        var termsOk by remember { mutableStateOf(Settings.termsAccepted(ctx)) }

        Box(Modifier.fillMaxSize().background(C.Bg)) {
            SpaceBackground()
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                AnimatedContent(
                    targetState = screen,
                    modifier = Modifier.weight(1f),
                    transitionSpec = {
                        fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                    },
                    label = "screen",
                ) { s ->
                    when (s) {
                        Screen.Home -> HomeScreen()
                        Screen.Create -> CreateScreen(
                            onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            onSeveral = { several.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            onCamera = { camera.launch(cameraUri) },
                            onFiles = { files.launch("image/*") },
                        )
                        Screen.Processing -> ProcessingScreen()
                        Screen.Result -> ResultScreen()
                        Screen.Compare -> com.triposr.mobile.ui.CompareScreen()
                        Screen.Projects -> ProjectsScreen()
                        Screen.Diagnostics -> DiagnosticsScreen()
                        Screen.Extra -> com.triposr.mobile.ui.ExtraScreen()
                        Screen.Models -> ModelsScreen()
                        Screen.Legal -> LegalScreen()
                        Screen.Make -> com.triposr.mobile.ui.MakeScreen()
                        Screen.More -> SettingsScreen()
                        Screen.Sculpt -> com.triposr.mobile.ui.SculptScreen()
                        Screen.Chess -> com.triposr.mobile.ui.ChessScreen()
                    }
                }
                if (screen.isRoot) BottomNav(screen)
            }
            if (StressTest.running) StressBanner(Modifier.align(Alignment.BottomCenter))
            com.triposr.mobile.ui.PhotoTipsOverlay()
            LaunchedEffect(termsOk) {
                if (termsOk) { com.triposr.mobile.ui.Tour.startOnce(ctx); com.triposr.mobile.ui.WhatsNew.showIfNew(ctx) }
            }
            if (termsOk && retired == null) com.triposr.mobile.ui.TourOverlay()
            if (termsOk && retired == null) com.triposr.mobile.ui.WhatsNewOverlay()
            if (!termsOk && screen != Screen.Legal) TermsDialog { Settings.acceptTerms(ctx); termsOk = true }
            retired?.let { com.triposr.mobile.ui.RetiredScreen(it) }
        }
    }
}


/** Shown over every screen while the stress test drives the app, so it is clear how to get the phone back. */
@Composable
private fun StressBanner(modifier: Modifier) {
    Column(modifier.fillMaxWidth().systemBarsPadding().padding(12.dp)
        .background(C.Red.copy(alpha = 0.92f), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
        .padding(horizontal = 14.dp, vertical = 10.dp)) {
        androidx.compose.material3.Text(tr("בדיקת עומס רצה · נגיעה במסך עוצרת אותה"), color = androidx.compose.ui.graphics.Color.White,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontSize = 14.sp)
        if (StressTest.status.isNotBlank()) androidx.compose.material3.Text(StressTest.status,
            color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp)
    }
}
