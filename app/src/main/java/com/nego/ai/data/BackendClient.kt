package com.nego.ai.data

import com.nego.ai.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Minimal in-memory CookieJar, keyed by host — enough for a single backend
 * origin for the lifetime of the process. Avoids pulling in the separate
 * okhttp-urlconnection artifact just for JavaNetCookieJar.
 */
private class InMemoryCookieJar : CookieJar {
    private val store = mutableMapOf<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        store.getOrPut(url.host) { mutableListOf() }.apply {
            removeAll { existing -> cookies.any { it.name == existing.name } }
            addAll(cookies)
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        store[url.host]?.filter { !it.hasExpired() } ?: emptyList()

    private fun Cookie.hasExpired() = expiresAt < System.currentTimeMillis()
}

object BackendClient {

    val api: BackendApi by lazy { createApi() }
    val discoveryApi: BackendApi by lazy { createApi() }

    private fun createApi(): BackendApi {
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        // The backend's own guest-identity model is an HttpOnly session
        // cookie set on room creation/join (see payer()/set_cookie in
        // services/api/app/main.py) — without a CookieJar here, that cookie
        // is silently dropped and every call after room creation (checkout,
        // payment create/capture) looks like an auth failure that has
        // nothing to do with auth.
        // OkHttp's 10s default read timeout isn't enough for this backend's
        // occasional Cloud Run cold starts — seen timing out room creation
        // at exactly 10.1s against the real deployed service.
        val client = OkHttpClient.Builder()
            .cookieJar(InMemoryCookieJar())
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(BuildConfig.BACKEND_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(BackendApi::class.java)
    }
}
