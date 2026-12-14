package com.CXXX

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.M3u8Helper

class WatchStreamUs : ExtractorApi() {
    override val name = "WatchStreamUs"
    override val mainUrl = "https://cdn.watchstreamus.com"
    override val requiresReferer = false

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val html = app.get(url, referer = referer).text
        val host = Regex("""^(https?://[^/]+)""").find(url)?.groupValues?.get(1) ?: mainUrl
        val streamPath = Regex("""data-src="([^"]+\.m3u8[^"]*)"""").find(html)?.groupValues?.get(1)
            ?: Regex(""""src"\s*:\s*"([^"]+\.m3u8[^"]*)"""").find(html)?.groupValues?.get(1)?.replace("\\/", "/")
            ?: return
        val streamUrl = if (streamPath.startsWith("http")) streamPath else "$host$streamPath"
        M3u8Helper.generateM3u8(name, streamUrl, url).forEach(callback)
    }
}
