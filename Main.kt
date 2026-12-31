package app.voxmitis
import android.Manifest
import android.app.Activity
import android.content.*
import android.media.*
import android.os.Bundle
import android.webkit.*
import org.json.*
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.*

class Main : Activity() {
  private external fun load(asr: ByteArray, vad: ByteArray): Long
  private external fun run(model: Long, pcm: FloatArray): ByteArray
  private lateinit var web: WebView
  private val worker = Executors.newSingleThreadExecutor()
  private var model = 0L
  @Volatile private var recording = false
  private var recorder: Thread? = null
  private val chunks = ArrayList<FloatArray>()
  private fun js(code: String) = runOnUiThread { web.evaluateJavascript(code, null) }

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    System.loadLibrary("vox")
    web = WebView(this)
    web.settings.javaScriptEnabled = true
    web.settings.domStorageEnabled = true
    web.webChromeClient = WebChromeClient()
    web.addJavascriptInterface(this, "Native")
    web.loadUrl("file:///android_asset/index.html")
    setContentView(web)
    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
  }

  @JavascriptInterface fun start(): Boolean {
    if (recording || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != 0) return false
    val size = maxOf(AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT), 12800)
    val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT, size)
    if (mic.state != AudioRecord.STATE_INITIALIZED) return false
    chunks.clear(); recording = true; mic.startRecording()
    recorder = thread {
      val buf = FloatArray(1600)
      while (recording) {
        val n = mic.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
        if (n <= 0) continue
        chunks.add(buf.copyOf(n))
        js("onLevel(${sqrt(buf.take(n).sumOf { (it * it).toDouble() } / n)})")
      }
      mic.stop(); mic.release()
    }
    return true
  }

  @JavascriptInterface fun stop() {
    recording = false
    worker.execute {
      recorder?.join()
      try {
        if (model == 0L) model = load(assets.open("asr.tzf").readBytes(), assets.open("vad.onnx").readBytes())
        check(model != 0L)
        val pcm = FloatArray(chunks.sumOf { it.size })
        var i = 0
        for (c in chunks) { c.copyInto(pcm, i); i += c.size }
        val words = ArrayList<String>()
        String(run(model, pcm)).lines().filter { it.isNotBlank() }.forEach { line ->
          val a = JSONArray(line)
          for (k in 0 until a.length()) words.add(a.getJSONObject(k).getString("text"))
        }
        js("onText(${JSONObject.quote(words.joinToString(" "))})")
      } catch (x: Exception) { js("onFail()") }
    }
  }

  @JavascriptInterface fun copy(t: String) = (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("VOXMITIS", t))
  @JavascriptInterface fun share(t: String) = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null))
}
