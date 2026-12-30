package app.zadaniya
import android.app.admin.DevicePolicyManager
import android.content.*
import android.graphics.Bitmap
import android.net.Uri
import android.os.*
import android.telecom.TelecomManager
import android.view.WindowManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.camera.core.*
import androidx.camera.view.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions

class Lock : ComponentActivity() {
    private val queue = mutableListOf<Task>()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var title: TextView
    private lateinit var done: Button
    private lateinit var busy: Button
    private lateinit var skip: Button
    private lateinit var camera: LifecycleCameraController
    private var timer: CountDownTimer? = null

    private val buzz = object : Runnable {
        override fun run() {
            getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(1000, VibrationEffect.DEFAULT_AMPLITUDE))
            handler.postDelayed(this, 30_000) // интервал вибрации
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onBackPressedDispatcher.addCallback(this) {}
        camera = LifecycleCameraController(this)
        camera.bindToLifecycle(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(30, 60, 30, 30) }
        title = TextView(this).apply { textSize = 24f }
        box.addView(title)
        box.addView(PreviewView(this).apply { controller = camera }, LinearLayout.LayoutParams(-1, 0, 1f))
        fun button(s: String, f: () -> Unit) = Button(this).apply { text = s; setOnClickListener { f() }; box.addView(this) }
        done = button("Сделать фото") { shoot() }
        busy = button("Выполняется (5 минут)") { pause() }
        skip = button("Скипнуть") { next() }
        button("Экстренный вызов") { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) }
        setContentView(box)
        add(intent)
        lock()
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); add(i) }

    private fun add(i: Intent) {
        val t = Store.load(this).find { it.id == i.getIntExtra("id", -1) }
        if (t != null && t !in queue) queue.add(t)
        if (queue.isEmpty()) finish() else if (queue.size == 1) begin()
    }

    private fun begin() {
        val t = queue[0]
        title.text = "${t.name}\n${PROOFS[t.proof]}"
        camera.cameraSelector = if (t.proof == 0) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        skip.isEnabled = t.skip
        done.isEnabled = true
        busy.isEnabled = true
        handler.removeCallbacks(buzz)
        handler.post(buzz)
    }

    private fun lock() {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        if (dpm.isDeviceOwnerApp(packageName)) {
            val admin = ComponentName(this, Admin::class.java)
            val dialer = getSystemService(TelecomManager::class.java).defaultDialerPackage
            dpm.setLockTaskPackages(admin, listOfNotNull(packageName, dialer).toTypedArray())
            dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS)
        }
        startLockTask()
    }

    private fun pause() {
        handler.removeCallbacks(buzz)
        listOf(done, busy, skip).forEach { it.isEnabled = false }
        timer = object : CountDownTimer(300_000, 1000) {
            override fun onTick(ms: Long) { title.text = "Выполняется: %d:%02d".format(ms / 60000, ms / 1000 % 60) }
            override fun onFinish() { begin() }
        }.start()
    }

    private fun shoot() {
        done.isEnabled = false
        camera.takePicture(mainExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(p: ImageProxy) {
                val bmp: Bitmap = p.toBitmap()
                val rotation = p.imageInfo.rotationDegrees
                p.close()
                check(InputImage.fromBitmap(bmp, rotation))
            }
            override fun onError(e: ImageCaptureException) = fail("Камера не сработала")
        })
    }

    private fun check(img: InputImage) {
        when (queue[0].proof) {
            0 -> FaceDetection.getClient().process(img)
                .addOnSuccessListener { if (it.isNotEmpty()) next() else fail("Лицо не найдено") }
                .addOnFailureListener { fail("Ошибка проверки") }
            1 -> ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS).process(img)
                .addOnSuccessListener { l -> if (l.any { it.text in listOf("Food", "Fruit", "Vegetable", "Cuisine") && it.confidence > 0.6f }) next() else fail("Еда не найдена") }
                .addOnFailureListener { fail("Ошибка проверки") }
            else -> next()
        }
    }

    private fun fail(s: String) { done.isEnabled = true; Toast.makeText(this, s, Toast.LENGTH_LONG).show() }

    private fun next() {
        queue.removeAt(0)
        if (queue.isNotEmpty()) begin() else { stopLockTask(); finish() }
    }

    override fun onDestroy() { handler.removeCallbacks(buzz); timer?.cancel(); super.onDestroy() }
}
