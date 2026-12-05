package com.hmp.data.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.curl.Curl
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Phase 1：直接用 Ktor 的 **curl engine**。
 *
 * 依据 docs/harmonyos/plan.md §4.1：Ktor 默认引擎无 ohos 构建，
 * `ktor-client-curl-ohosarm64` 有 ohos 变体（`3.5.1-0.1.0-01`）。
 * 超时参数与 iOS / Android 保持同一口径。
 *
 * ⚠ Agent 全链路走 SSE（`LlmTransport.streamChat(): Flow<LlmEvent>`），
 * 且 commonMain 用了 `io.ktor.utils.io` 的 `readUTF8Line` / `ByteReadChannel`
 * 等底层 API 手写解析 —— 3.1.1 → 3.5.1 跨 4 个 minor，Phase 1 要重点验这条链路。
 */
actual fun createHttpClient(json: Json): HttpClient = HttpClient(Curl) {
    install(ContentNegotiation) {
        json(json)
    }
    install(HttpTimeout) {
        requestTimeoutMillis = 120000
        connectTimeoutMillis = 30000
        socketTimeoutMillis = 120000
    }
}

actual fun createJson(): Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
}
