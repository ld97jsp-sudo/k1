package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SupabaseChannel(
    @Json(name = "id") val id: Int? = null,
    @Json(name = "name") val name: String? = "",
    @Json(name = "logo_url") val logoUrl: String? = "",
    @Json(name = "user_agent") val userAgent: String? = null,
    @Json(name = "main_stream_url") val mainStreamUrl: String? = "",
    @Json(name = "qualities") val qualities: List<ChannelQuality>? = null
)

@JsonClass(generateAdapter = true)
data class ChannelQuality(
    @Json(name = "name") val name: String? = "",
    @Json(name = "url") val url: String? = ""
)
