package com.example.streamrecorder

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.IOException

class MainActivity : AppCompatActivity() {

    private var isRecording = false
    private var tempVideoFile: File? = null
    private val client = OkHttpClient()

    private lateinit var etStreamUrl: EditText
    private lateinit var etHeaders: EditText
    private lateinit var btnRecord: Button
    private lateinit var tvStatus: TextView
    private lateinit var tvGofileLink: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)[span_0](start_span)[span_0](end_span)

        etStreamUrl = findViewById(R.id.etStreamUrl)
        etHeaders = findViewById(R.id.etHeaders)
        btnRecord = findViewById(R.id.btnRecord)
        tvStatus = findViewById(R.id.tvStatus)
        tvGofileLink = findViewById(R.id.tvGofileLink)

        btnRecord.setOnClickListener {
            if (!isRecording) {
                startRecording()
            } else {
                stopAndUpload()
            }
        }
    }

    private fun startRecording() {
        val url = etStreamUrl.text.toString().trim()
        val rawHeaders = etHeaders.text.toString().trim()

        if (url.isEmpty()) {
            tvStatus.text = "Status: আগে একটি Stream URL দিন"
            return
        }

        tempVideoFile = File(cacheDir, "record_${System.currentTimeMillis()}.mp4")
        isRecording = true
        btnRecord.text = "STOP RECORDING"
        tvStatus.text = "Status: রেকর্ডিং চলছে..."
        tvGofileLink.text = "Stop চাপলে এখানে Gofile লিংক আসবে..."

        val ffmpegCmd = buildFfmpegCommand(url, rawHeaders, tempVideoFile!!.absolutePath)
        runFfmpegRecording(ffmpegCmd)
    }

    private fun buildFfmpegCommand(url: String, rawHeaders: String, outputPath: String): String {
        val headerBuilder = StringBuilder()
        if (rawHeaders.isNotEmpty()) {
            val parts = rawHeaders.split("|")
            for (part in parts) {
                val clean = part.trim()
                if (clean.isNotEmpty()) {
                    headerBuilder.append("$clean\r\n")
                }
            }
        }

        val headerArg = if (headerBuilder.isNotEmpty()) {
            "-headers \"${headerBuilder.toString().replace("\"", "\\\"")}\" "
        } else {
            ""
        }

        return "$headerArg-i \"$url\" -c copy -bsf:a aac_adtstoasc -y \"$outputPath\""
    }

    private fun runFfmpegRecording(cmd: String) {
        // FFmpeg SDK কল পরের ধাপে যুক্ত হবে
    }

    private fun stopAndUpload() {
        isRecording = false
        btnRecord.text = "START RECORDING"
        tvStatus.text = "Status: রেকর্ডিং বন্ধ হয়েছে, Gofile-এ আপলোড হচ্ছে..."

        val fileToUpload = tempVideoFile
        if (fileToUpload == null || !fileToUpload.exists()) {
            tvStatus.text = "Status: আপলোড করার মতো ফাইল পাওয়া যায়নি"
            return
        }

        uploadToGofile(fileToUpload)
    }

    private fun uploadToGofile(file: File) {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                file.name,
                file.asRequestBody("video/mp4".toMediaTypeOrNull())
            )
            .build()

        val request = Request.Builder()
            .url("https://upload.gofile.io/uploadfile")
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    tvStatus.text = "Status: আপলোড ব্যর্থ হয়েছে (${e.message})"
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val bodyString = response.body?.string()
                runOnUiThread {
                    if (response.isSuccessful && bodyString != null) {
                        try {
                            val json = JSONObject(bodyString)
                            val data = json.optJSONObject("data")
                            val downloadPage = data?.optString("downloadPage")
                                ?: data?.optString("directLink")
                                ?: "লিংক পাওয়া যায়নি"

                            tvGofileLink.text = downloadPage
                            tvStatus.text = "Status: Gofile-এ আপলোড সম্পন্ন!"

                            if (file.exists()) {
                                file.delete()
                            }
                            tempVideoFile = null
                        } catch (e: Exception) {
                            tvStatus.text = "Status: রেসপন্স পড়তে সমস্যা হয়েছে"
                        }
                    } else {
                        tvStatus.text = "Status: Gofile সার্ভার এরর (${response.code})"
                    }
                }
            }
        })
    }
}
