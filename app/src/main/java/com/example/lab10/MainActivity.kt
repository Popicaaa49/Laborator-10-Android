package com.example.lab10

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.text.Html
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.lab10.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST

private const val IMAGE_JSON_URL = "https://dog.ceo/api/breeds/image/random"

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val okHttpClient = OkHttpClient()

    private val translateApi: TranslateApi by lazy {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .addHeader("x-rapidapi-key", BuildConfig.RAPIDAPI_KEY)
                    .addHeader("x-rapidapi-host", BuildConfig.RAPIDAPI_HOST)
                    .build()
                chain.proceed(request)
            }
            .build()

        Retrofit.Builder()
            .baseUrl("https://${BuildConfig.RAPIDAPI_HOST}/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TranslateApi::class.java)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.loadImageButton.setOnClickListener { loadImage() }
        binding.translateButton.setOnClickListener { translate() }
    }

    private fun loadImage() {
        setImageLoading(true)
        binding.imageStatus.text = getString(R.string.image_status_loading)
        binding.imagePreview.setImageDrawable(null)

        lifecycleScope.launch {
            val imageUrl = fetchImageUrl()
            if (imageUrl == null) {
                binding.imageStatus.text = getString(R.string.image_status_error)
                setImageLoading(false)
                return@launch
            }

            val bitmap = fetchBitmap(imageUrl)
            if (bitmap == null) {
                binding.imageStatus.text = getString(R.string.image_status_error)
            } else {
                binding.imagePreview.setImageBitmap(bitmap)
                binding.imageStatus.text = getString(R.string.image_status_loaded)
            }
            setImageLoading(false)
        }
    }

    private fun translate() {
        val text = binding.inputText.text.toString().trim()
        if (text.isEmpty()) {
            binding.translationStatus.text = getString(R.string.translation_status_idle)
            return
        }

        if (BuildConfig.RAPIDAPI_KEY.isBlank()) {
            binding.translationStatus.text = getString(R.string.translation_status_missing_key)
            return
        }

        setTranslationLoading(true)
        binding.translationStatus.text = getString(R.string.translation_status_loading)

        lifecycleScope.launch {
            val translated = withContext(Dispatchers.IO) {
                runCatching {
                    translateApi.translate(TranslateRequest(text, "ro", "en"))
                }.getOrNull()
            }?.data?.translations?.firstOrNull()?.translatedText

            if (!translated.isNullOrBlank()) {
                binding.translatedText.text = decodeHtml(translated)
                binding.translationStatus.text = getString(R.string.translation_status_done)
            } else {
                binding.translatedText.text = ""
                binding.translationStatus.text = getString(R.string.translation_status_error)
            }
            setTranslationLoading(false)
        }
    }

    private fun setImageLoading(loading: Boolean) {
        binding.imageProgress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.loadImageButton.isEnabled = !loading
    }

    private fun setTranslationLoading(loading: Boolean) {
        binding.translationProgress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.translateButton.isEnabled = !loading
    }

    private suspend fun fetchImageUrl(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(IMAGE_JSON_URL).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@runCatching null
                }
                val body = response.body?.string() ?: return@runCatching null
                val json = JSONObject(body)
                if (json.optString("status") != "success") {
                    return@runCatching null
                }
                val url = json.optString("message")
                if (url.isBlank()) null else url
            }
        }.getOrNull()
    }

    private suspend fun fetchBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(url).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@runCatching null
                }
                val body = response.body ?: return@runCatching null
                val bytes = body.bytes()
                if (bytes.isEmpty()) {
                    null
                } else {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            }
        }.getOrNull()
    }

    private fun decodeHtml(value: String): String {
        return Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString()
    }
}

private interface TranslateApi {
    @Headers("Content-Type: application/json")
    @POST("v2")
    suspend fun translate(
        @Body request: TranslateRequest
    ): TranslateResponse
}

data class TranslateRequest(
    val q: String,
    val target: String,
    val source: String
)

data class TranslateResponse(
    val data: TranslateData
)

data class TranslateData(
    val translations: List<TranslateItem>
)

data class TranslateItem(
    val translatedText: String
)
