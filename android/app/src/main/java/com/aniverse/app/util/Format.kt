package com.aniverse.app.util

import com.aniverse.app.data.remote.ApiClient

/** Turn a relative API path ("/images/poster.jpg") into a full URL for Coil/ExoPlayer. */
fun mediaUrl(path: String?): String? {
    if (path.isNullOrBlank()) return null
    if (path.startsWith("http://") || path.startsWith("https://")) return path
    val base = ApiClient.baseUrl.trimEnd('/')
    return base + (if (path.startsWith("/")) path else "/$path")
}

fun formatDuration(seconds: Long): String {
    if (seconds <= 0) return "--:--"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatDuration(seconds: Int): String = formatDuration(seconds.toLong())

fun initials(name: String?): String {
    val clean = name?.trim().orEmpty()
    if (clean.isEmpty()) return "A"
    return clean.split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }
}
