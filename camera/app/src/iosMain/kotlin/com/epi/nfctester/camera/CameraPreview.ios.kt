package com.epi.nfctester.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.CValue
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readValue
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCapturePhoto
import platform.AVFoundation.AVCapturePhotoCaptureDelegateProtocol
import platform.AVFoundation.AVCapturePhotoOutput
import platform.AVFoundation.AVCapturePhotoSettings
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureSessionPresetPhoto
import platform.AVFoundation.AVCaptureVideoOrientationLandscapeLeft
import platform.AVFoundation.AVCaptureVideoOrientationLandscapeRight
import platform.AVFoundation.AVCaptureVideoOrientationPortrait
import platform.AVFoundation.AVCaptureVideoOrientationPortraitUpsideDown
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVVideoCodecKey
import platform.AVFoundation.AVVideoCodecTypeJPEG
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.fileDataRepresentation
import platform.AVFoundation.requestAccessForMediaType
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGRectZero
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.QuartzCore.CATransaction
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceOrientation
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIView
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create
import platform.posix.AF_INET
import platform.posix.INET_ADDRSTRLEN
import platform.posix.memcpy
import platform.posix.sockaddr_in
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.darwin.inet_ntop
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min

@Composable
actual fun CameraPreview(modifier: Modifier, onCamera: (PhoneCamera?) -> Unit, onProblem: (String?) -> Unit) {
    val camera = remember { IosCamera() }
    DisposableEffect(camera) {
        camera.start(onReady = { onCamera(camera); onProblem(null) }, onProblem = onProblem)
        onDispose {
            onCamera(null)
            camera.stop()
        }
    }
    // Not interactive: taps go to the Compose overlay that takes a photo.
    UIKitView(
        factory = { PreviewView(camera.session) },
        modifier = modifier,
        properties = UIKitInteropProperties(interactionMode = null),
    )
}

/** A view whose layer shows the camera preview, kept the size of the view. */
private class PreviewView(session: AVCaptureSession) : UIView(frame = CGRectZero.readValue()) {
    private val preview = AVCaptureVideoPreviewLayer(session = session).apply { videoGravity = AVLayerVideoGravityResizeAspectFill }

    init {
        layer.addSublayer(preview)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        preview.frame = bounds
        CATransaction.commit()
    }
}

private class IosCamera : PhoneCamera {
    val session = AVCaptureSession()
    private val output = AVCapturePhotoOutput()
    private val queue = dispatch_queue_create("nfc-tester-camera", null)
    private val pending = mutableSetOf<PhotoDelegate>()
    private var configured = false

    fun start(onReady: () -> Unit, onProblem: (String?) -> Unit) {
        when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
            AVAuthorizationStatusAuthorized -> configure(onReady, onProblem)
            AVAuthorizationStatusNotDetermined -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { ok ->
                dispatch_async(dispatch_get_main_queue()) {
                    if (ok) configure(onReady, onProblem) else onProblem(REFUSED)
                }
            }
            else -> onProblem(REFUSED)
        }
    }

    private fun configure(onReady: () -> Unit, onProblem: (String?) -> Unit) {
        if (!configured) {
            val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo)
                ?: return onProblem("This phone has no camera")
            val input = AVCaptureDeviceInput.deviceInputWithDevice(device, null) as AVCaptureDeviceInput?
                ?: return onProblem("The camera could not start")
            session.beginConfiguration()
            session.sessionPreset = AVCaptureSessionPresetPhoto
            if (session.canAddInput(input)) session.addInput(input)
            if (session.canAddOutput(output)) session.addOutput(output)
            session.commitConfiguration()
            configured = true
        }
        dispatch_async(queue) { session.startRunning() }
        onReady()
    }

    fun stop() {
        dispatch_async(queue) { session.stopRunning() }
    }

    override suspend fun shoot(): ByteArray {
        val data = suspendCancellableCoroutine<NSData> { cont ->
            dispatch_async(dispatch_get_main_queue()) {
                (output.connectionWithMediaType(AVMediaTypeVideo) as AVCaptureConnection?)?.let { c ->
                    if (c.isVideoOrientationSupported()) c.videoOrientation = videoOrientation()
                }
                val settings = AVCapturePhotoSettings.photoSettingsWithFormat(mapOf(AVVideoCodecKey to AVVideoCodecTypeJPEG))
                lateinit var delegate: PhotoDelegate
                delegate = PhotoDelegate { photo, error ->
                    pending.remove(delegate)
                    if (photo != null) cont.resume(photo)
                    else cont.resumeWithException(IllegalStateException("the camera could not take the photo: ${error ?: "no picture"}"))
                }
                pending += delegate
                output.capturePhotoWithSettings(settings, delegate)
            }
        }
        return downscaled(data)
    }

    /** Upright (UIImage applies the orientation when drawn), at most [MAX_SIDE] on the long side, JPEG. */
    private fun downscaled(data: NSData): ByteArray {
        val image = UIImage(data = data)
        val (w, h) = image.size.useContents { width to height }
        val scale = min(1.0, MAX_SIDE / max(w, h))
        val size = CGSizeMake(w * scale, h * scale)
        val drawn = UIGraphicsImageRenderer(size = size).imageWithActions { _ ->
            image.drawInRect(CGRectMake(0.0, 0.0, w * scale, h * scale))
        }
        val jpeg = UIImageJPEGRepresentation(drawn, JPEG_QUALITY) ?: data
        return jpeg.toByteArray()
    }

    private fun videoOrientation() = when (UIDevice.currentDevice.orientation) {
        UIDeviceOrientation.UIDeviceOrientationLandscapeLeft -> AVCaptureVideoOrientationLandscapeRight
        UIDeviceOrientation.UIDeviceOrientationLandscapeRight -> AVCaptureVideoOrientationLandscapeLeft
        UIDeviceOrientation.UIDeviceOrientationPortraitUpsideDown -> AVCaptureVideoOrientationPortraitUpsideDown
        else -> AVCaptureVideoOrientationPortrait
    }
}

private class PhotoDelegate(private val done: (NSData?, String?) -> Unit) : NSObject(), AVCapturePhotoCaptureDelegateProtocol {
    override fun captureOutput(output: AVCapturePhotoOutput, didFinishProcessingPhoto: AVCapturePhoto, error: NSError?) {
        done(if (error == null) didFinishProcessingPhoto.fileDataRepresentation() else null, error?.localizedDescription)
    }
}

private fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

actual fun networkAddresses(): List<String> = memScoped {
    val list = alloc<CPointerVar<ifaddrs>>()
    if (getifaddrs(list.ptr) != 0) return emptyList()
    val out = mutableListOf<String>()
    var p = list.value
    while (p != null) {
        val a = p.pointed
        val name = a.ifa_name?.toKString().orEmpty()
        val sa = a.ifa_addr
        if (sa != null && sa.pointed.sa_family.toInt() == AF_INET && name.startsWith("en")) {
            val buf = allocArray<ByteVar>(INET_ADDRSTRLEN)
            inet_ntop(AF_INET, sa.reinterpret<sockaddr_in>().pointed.sin_addr.ptr, buf, INET_ADDRSTRLEN.convert())
            out += buf.toKString()
        }
        p = a.ifa_next
    }
    freeifaddrs(list.value)
    out
}

private const val REFUSED = "Camera access was refused. Allow it in Settings > NFC Tester Camera."
private const val MAX_SIDE = 1600.0
private const val JPEG_QUALITY = 0.85
