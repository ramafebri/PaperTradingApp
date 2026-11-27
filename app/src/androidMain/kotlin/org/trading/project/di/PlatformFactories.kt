package org.trading.project.di

import android.content.Context
import com.chuckerteam.chucker.api.ChuckerInterceptor
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.serialization.kotlinx.json.json
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import org.trading.project.domain.port.WallClock

fun createHttpClient(context: Context): HttpClient = HttpClient(OkHttp) {
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    install(WebSockets)
    engine {
        addInterceptor(ChuckerInterceptor.Builder(context).build())
    }
}

object SystemWallClock : WallClock {
    override fun now() = Instant.fromEpochMilliseconds(java.lang.System.currentTimeMillis())
}

val networkJson = Json { ignoreUnknownKeys = true }
