package com.CXXX

import android.util.Log
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.loadExtractor
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class Fxprnhd : MainAPI() {
    override var mainUrl = "https://fxpornhd.com"
    override var name = "FXPornHD"
    override val hasMainPage = true
    override val hasDownloadSupport = true
    override val vpnStatus = VPNStatus.MightBeNeeded
    override val supportedTypes = setOf(TvType.NSFW)

    override val mainPage = mainPageOf(
        mainUrl to "Newest",
        "$mainUrl/c/bangbros" to "Bang Bros",
        "$mainUrl/c/brazzers" to "Brazzers",
        "$mainUrl/c/realitykings" to "Reality Kings",
        "$mainUrl/c/blacked" to "Blacked",
        "$mainUrl/c/pervmom" to "Pervmom",
        )

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        val document = app.get("${request.data}/page/$page").document
        val home = document.select("article").mapNotNull { it.toSearchResult() }
        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = home,
                isHorizontalImages = true
            ),
            hasNext = true
        )
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val title = this.selectFirst("span.title")?.text() ?: return null
        val href = fixUrl(this.selectFirst("a")!!.attr("href"))
        val posterUrl = this.selectFirst("img,video")?.let { img ->
            img.attr("src")
                .ifEmpty { img.attr("poster") }
                .ifEmpty { img.attr("data-src") }
        } ?: ""
        val quality= this.select("span.hd-video").text()
        Log.d("posterUrl", this.toString())
        return newMovieSearchResponse(title, href, TvType.NSFW) {
            this.posterUrl = posterUrl
            this.quality= getQualityFromString(quality)
        }

    }

    override suspend fun search(query: String): List<SearchResponse> {
        val searchResponse = mutableListOf<SearchResponse>()
        for (i in 1..10) {
            val document = app.get("$mainUrl/?s=$query&page=$i", headers = mapOf("X-Requested-With" to "XMLHttpRequest")).document
            val results = document.select("div.videos-list > article").mapNotNull { it.toSearchResult() }
            searchResponse.addAll(results)
            if (results.isEmpty()) break
        }
        return searchResponse
    }

    override suspend fun load(url: String): LoadResponse {
        val document = app.get(url).document

        val title = document.selectFirst("div.title-views > h1")?.text()?.trim().toString()
        val poster =
            fixUrlNull(document.selectFirst("meta[property=og:image]")?.attr("content").toString())
        val tags = document.select("div.tags-list > i").map { it.text() }
        val description = document.select("div#rmjs-1 p:nth-child(1) > br").text().trim()
        val actors = document.select("div#rmjs-1 p:nth-child(1) a:nth-child(2) > strong").map { it.text() }

        val recommendations =
            document.select("div.videos-list > article").mapNotNull {
                it.toSearchResult()
            }

        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            this.posterUrl = poster
            this.plot = description
            this.tags = tags
            addActors(actors)
            this.recommendations = recommendations
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {

        val document = app.get(data).document
        val iframe = document.select("div.responsive-player iframe").attr("src")

        if (iframe.startsWith(mainUrl) && iframe.isNotBlank()) {
            val video = app.get(iframe, referer = data).document.select("video source").attr("src")
            callback.invoke(
                newExtractorLink(
                    source = this.name,
                    name = this.name,
                    url = video,
                    type = INFER_TYPE
                ) {
                    this.referer = "$mainUrl/"
                    this.quality = Qualities.Unknown.value
                    this.headers = mapOf(
                        "Range" to "bytes=0-"
                    )
                }
            )
            return true
        }

        if (iframe.isNotBlank()) {
            return loadExtractor(iframe, "$mainUrl/", subtitleCallback, callback)
        }

        val jwvpRaw = document.selectFirst("[data-jwvp]")?.attr("data-jwvp")?.replace("\\/", "/")
        if (!jwvpRaw.isNullOrBlank()) {
            var found = false
            for (match in Regex(""""file"\s*:\s*"([^"]+)"[^}]*?"type"\s*:\s*"([^"]+)"""").findAll(jwvpRaw)) {
                val fileUrl = match.groupValues[1]
                val fileType = match.groupValues[2].lowercase()
                if (fileUrl.isBlank()) continue
                val linkType = if (fileType == "hls" || fileUrl.contains(".m3u8")) ExtractorLinkType.M3U8 else INFER_TYPE
                callback.invoke(
                    newExtractorLink(
                        source = this.name,
                        name = this.name,
                        url = fileUrl,
                        type = linkType
                    ) {
                        this.referer = "$mainUrl/"
                        this.quality = Qualities.Unknown.value
                    }
                )
                found = true
            }
            if (found) return true
        }

        return false
    }
}