package com.example.zeissstylecamera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var messageText: TextView
    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var lastEditedBitmap: Bitmap? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else messageText.text = "Camera permission is required to take photos."
        }

    private val imagePicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri == null) return@registerForActivityResult
            messageText.text = "Applying ZEISS-inspired auto look…"
            cameraExecutor.execute {
                try {
                    val source = contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    } ?: throw IllegalStateException("Cannot open selected image")
                    val enhanced = ZeissProcessor.enhance(source)
                    lastEditedBitmap = enhanced
                    runOnUiThread {
                        saveBitmap(enhanced, "EDIT")
                        messageText.text = "Edited copy saved to Gallery. Original is unchanged."
                    }
                } catch (e: Exception) {
                    runOnUiThread { messageText.text = "Could not process image: ${e.message}" }
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        previewView = findViewById(R.id.previewView)
        messageText = findViewById(R.id.messageText)
        cameraExecutor = Executors.newSingleThreadExecutor()

        findViewById<Button>(R.id.captureButton).setOnClickListener { takePhoto() }
        findViewById<Button>(R.id.galleryButton).setOnClickListener { imagePicker.launch("image/*") }
        findViewById<Button>(R.id.switchButton).setOnClickListener {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            startCamera()
        }

        if (hasCameraPermission()) startCamera()
        else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setJpegQuality(100)
                    .build()
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                provider.unbindAll()
                provider.bindToLifecycle(this, selector, preview, imageCapture)
                messageText.text = "Ready • Auto ZEISS-inspired processing after capture"
            } catch (e: Exception) {
                messageText.text = "Camera could not start: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        val capture = imageCapture ?: return
        messageText.text = "Capturing and enhancing…"
        val photoFile = File(cacheDir, "capture_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(photoFile).build()
        capture.takePicture(options, cameraExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onError(exception: ImageCaptureException) {
                runOnUiThread { messageText.text = "Capture failed: ${exception.message}" }
            }
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                try {
                    val bitmap = BitmapFactory.decodeFile(photoFile.absolutePath)
                        ?: throw IllegalStateException("Could not decode captured photo")
                    val enhanced = ZeissProcessor.enhance(bitmap)
                    lastEditedBitmap = enhanced
                    saveBitmap(enhanced, "CAM")
                    photoFile.delete()
                    runOnUiThread {
                        messageText.text = "Done • Enhanced photo saved to Gallery"
                        Toast.makeText(this@MainActivity, "Saved to Gallery", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    runOnUiThread { messageText.text = "Enhancement failed: ${e.message}" }
                }
            }
        })
    }

    private fun saveBitmap(bitmap: Bitmap, prefix: String) {
        val name = "ZeissStyle_${prefix}_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ZeissStyleCamera")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create Gallery item")
        contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
        } ?: throw IllegalStateException("Could not write photo")
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}

/**
 * Lightweight on-device color rendering, not a trained/generative AI model.
 * It applies a restrained warm highlight / neutral shadow / natural saturation look.
 */
object ZeissProcessor {
    fun enhance(input: Bitmap): Bitmap {
        val width = input.width
        val height = input.height
        val src = IntArray(width * height)
        input.getPixels(src, 0, width, 0, 0, width, height)
        val out = IntArray(src.size)

        for (i in src.indices) {
            val c = src[i]
            var r = ((c shr 16) and 255) / 255f
            var g = ((c shr 8) and 255) / 255f
            var b = (c and 255) / 255f

            // Gentle contrast curve, slightly lifted shadows.
            r = tone(r); g = tone(g); b = tone(b)
            val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b

            // Natural, restrained saturation; avoid oversaturated skin.
            val sat = 1.07f
            r = lum + (r - lum) * sat
            g = lum + (g - lum) * sat
            b = lum + (b - lum) * sat

            // Warmth is strongest in highlights and very subtle in midtones.
            val highlight = ((lum - 0.42f) / 0.58f).coerceIn(0f, 1f)
            val shadow = (1f - lum / 0.55f).coerceIn(0f, 1f)
            r += 0.025f * highlight - 0.004f * shadow
            g += 0.008f * highlight
            b -= 0.018f * highlight
            // Tiny cool shadow bias, restrained to keep skin natural.
            b += 0.006f * shadow

            out[i] = (0xFF shl 24) or
                (to8(r) shl 16) or (to8(g) shl 8) or to8(b)
        }
        return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun tone(v: Float): Float {
        val x = v.coerceIn(0f, 1f)
        // Mild S curve with a small shadow lift.
        val curved = (x * x * (3f - 2f * x))
        return (0.12f * x + 0.88f * curved).coerceIn(0f, 1f)
    }

    private fun to8(v: Float) = (v.coerceIn(0f, 1f) * 255f).toInt()
}
