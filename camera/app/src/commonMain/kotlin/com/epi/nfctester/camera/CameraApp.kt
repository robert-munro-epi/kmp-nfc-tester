package com.epi.nfctester.camera

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.time.Clock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The camera of the phone the app runs on, with its preview running so a photo takes a fraction of a second. */
interface PhoneCamera {
    /** A JPEG photo, upright, at most about 1600 pixels on its long side. */
    suspend fun shoot(): ByteArray
}

/**
 * Full screen camera preview. Asks for camera access; [onCamera] gets the camera once the preview runs (null when it
 * stops), [onProblem] a message for the user (null when fine).
 */
@Composable
expect fun CameraPreview(modifier: Modifier, onCamera: (PhoneCamera?) -> Unit, onProblem: (String?) -> Unit)

/** IPv4 addresses of this phone on Wi-Fi, for a tester that is not on USB. */
expect fun networkAddresses(): List<String>

/** What the app shows over the preview; updated from the server threads, so a flow. */
private data class Status(
    val requests: Int = 0,
    val shots: Int = 0,
    val tapped: Int = 0,
    val waiting: Int = 0,
    val last: String? = null,
    val error: String? = null,
)

/** Photos tapped on this phone, until the tester fetches them. */
private class TappedQueue {
    private val photos = MutableStateFlow<List<TappedPhoto>>(emptyList())

    fun add(photo: TappedPhoto): Int = photos.updateAndGet { (it + photo).takeLast(MAX_WAITING) }.size

    fun next(): Pair<TappedPhoto, Int>? {
        while (true) {
            val now = photos.value
            val first = now.firstOrNull() ?: return null
            if (photos.compareAndSet(now, now.drop(1))) return first to now.size - 1
        }
    }
}

private const val MAX_WAITING = 50

/**
 * NFC Tester Camera (06-ui-ux.md section 2.12): a second phone points its camera at the phone under test and the
 * tester asks it for a photo at each snapshot. Shows the preview and how to reach it; the work is in [CameraServer].
 */
@Composable
fun CameraApp(model: String) {
    val camera = remember { MutableStateFlow<PhoneCamera?>(null) }
    val status = remember { MutableStateFlow(Status()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var listening by remember { mutableStateOf<String?>(null) }
    val flash = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val addresses = remember { networkAddresses() }
    val tapped = remember { TappedQueue() }
    fun flash() {
        scope.launch { flash.snapTo(0.8f); flash.animateTo(0f, tween(300)) }
    }
    fun tap() {
        val cam = camera.value ?: return
        val at = Clock.System.now().toEpochMilliseconds()
        scope.launch {
            flash()
            try {
                val jpeg = cam.shoot()
                val waiting = tapped.add(TappedPhoto(at, jpeg))
                status.value = status.value.let { it.copy(tapped = it.tapped + 1, waiting = waiting, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.value = status.value.copy(error = "The photo failed: ${e.message}")
            }
        }
    }

    LaunchedEffect(Unit) {
        val server = CameraServer(
            model,
            shoot = {
                val cam = camera.value ?: throw IllegalStateException(
                    "the camera is not ready: open NFC Tester Camera on the camera phone and allow camera access",
                )
                val jpeg = cam.shoot()
                status.value = status.value.let { it.copy(shots = it.shots + 1) }
                flash()
                jpeg
            },
            onRequest = { r -> status.value = status.value.let { it.copy(requests = it.requests + 1, last = r) } },
            nextTapped = {
                tapped.next()?.let { (photo, left) ->
                    status.value = status.value.copy(waiting = left)
                    photo
                }
            },
        )
        try {
            withContext(Dispatchers.Default) {
                server.run { port -> listening = "Listening on port $port" }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            listening = null
            status.value = status.value.copy(error = "Could not listen on port ${CameraProtocol.PORT}: ${e.message}")
        }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            CameraPreview(Modifier.fillMaxSize(), onCamera = { camera.value = it }, onProblem = { problem = it })
            // Over the preview: native preview views do not pass taps to Compose.
            Box(Modifier.fillMaxSize().alpha(flash.value).background(Color.White).pointerInput(Unit) { detectTapGestures { tap() } })
            val s by status.collectAsState()
            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp).fillMaxWidth().align(Alignment.TopCenter),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("NFC Tester Camera", fontWeight = FontWeight.Bold, color = Color.White)
                    Text(listening ?: "Starting...", color = Color.White)
                    Text(
                        "Point the camera at the phone under test. Tap the screen to take a photo yourself: the tester adds it" +
                            " to the run on screen at the time you tapped. The tester finds this phone over USB by itself" +
                            " (Android: USB debugging on; iPhone: tap Trust on this computer), or enter " +
                            (addresses.firstOrNull()?.let { "$it:${CameraProtocol.PORT}" } ?: "this phone's Wi-Fi address") +
                            " in the tester's snapshot settings.",
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text("Snapshot photos sent: ${s.shots}   tapped: ${s.tapped}" + if (s.waiting > 0) " (${s.waiting} waiting for the tester)" else "", color = Color.White)
                    s.last?.let { Text("Last request from the tester: $it", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall) }
                    (problem ?: s.error)?.let { Text(it, color = Color(0xFFFF8A80)) }
                }
            }
        }
    }
}
