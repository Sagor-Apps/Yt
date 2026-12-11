package com.example.data.extractor

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException

/**
 * Custom OkHttp-backed NewPipeExtractor [Downloader] with browser User-Agent,
 * consent cookies, configurable headers, and transient retry handling.
 */
class OkHttpDownloader(
    private val client: OkHttpClient,
) : Downloader() {

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
        private const val YOUTUBE_CONSENT_COOKIE = "SOCS=CAE; CONSENT=PENDING+987"
        private const val MAX_RETRIES = 2
    }

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val okBuilder = okhttp3.Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)

        if (url.contains("youtube.com") || url.contains("youtu.be")) {
            okBuilder.header("Cookie", YOUTUBE_CONSENT_COOKIE)
        }

        headers.forEach { (key, values) ->
            okBuilder.removeHeader(key)
            values.forEach { value ->
                okBuilder.addHeader(key, value)
            }
        }

        val requestBody = when {
            dataToSend != null -> dataToSend.toRequestBody(null)
            httpMethod.equals("POST", ignoreCase = true) ||
                httpMethod.equals("PUT", ignoreCase = true) -> ByteArray(0).toRequestBody(null)
            else -> null
        }
        okBuilder.method(httpMethod, requestBody)

        val okRequest = okBuilder.build()
        var lastException: IOException? = null

        for (attempt in 0..MAX_RETRIES) {
            try {
                client.newCall(okRequest).execute().use { okResponse ->
                    if (okResponse.code == 429) {
                        throw ReCaptchaException("reCaptcha Challenge requested", url)
                    }
                    val bodyString = okResponse.body?.string().orEmpty()
                    val latestUrl = okResponse.request.url.toString()
                    return Response(
                        okResponse.code,
                        okResponse.message,
                        okResponse.headers.toMultimap(),
                        bodyString,
                        latestUrl,
                    )
                }
            } catch (e: ReCaptchaException) {
                throw e
            } catch (e: IOException) {
                lastException = e
                if (attempt == MAX_RETRIES) throw e
            }
        }
        throw lastException ?: IOException("Failed to execute request to $url")
    }
}
