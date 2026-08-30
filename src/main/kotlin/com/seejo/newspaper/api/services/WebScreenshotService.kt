package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.util.FileStorage
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import org.slf4j.LoggerFactory
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import javax.imageio.ImageIO

class WebScreenshotService(
    private val httpClient: HttpClient
) {
    private val log = LoggerFactory.getLogger(WebScreenshotService::class.java)

    data class ScreenshotResult(
        val screenshotPath: String,
        val urlCalled: String,
        val capturedAt: OffsetDateTime
    )

    /**
     * Captures a visual snapshot of [url].
     * Fetches HTTP response status and content preview, rendering a clean high-resolution
     * browser-like card with page details, status, timestamp, and visual framing.
     */
    suspend fun captureScreenshot(url: String): ScreenshotResult {
        val now = OffsetDateTime.now()
        var pageTitle = url
        var httpStatus = "200 OK"
        var previewSnippet = ""

        try {
            val response = httpClient.get(url)
            httpStatus = "${response.status.value} ${response.status.description}"
            val bodyText = response.bodyAsText().take(2000)

            val titleMatch = Regex("<title>(.*?)</title>", RegexOption.IGNORE_CASE).find(bodyText)
            if (titleMatch != null) {
                pageTitle = titleMatch.groupValues[1].trim()
            }

            // Extract plain text snippet
            previewSnippet = bodyText
                .replace(Regex("<script.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
                .replace(Regex("<style.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(350)
        } catch (e: Exception) {
            log.warn("Could not fetch URL {}: {}", url, e.message)
            httpStatus = "Fetch notice: ${e.javaClass.simpleName}"
            previewSnippet = "Page preview unavailable at capture time."
        }

        val imgBytes = renderBrowserCard(
            url = url,
            title = pageTitle,
            status = httpStatus,
            snippet = previewSnippet,
            timestamp = now.format(DateTimeFormatter.RFC_1123_DATE_TIME)
        )

        val relPath = FileStorage.save("scoops/screenshots", ".png", ByteArrayInputStream(imgBytes))

        return ScreenshotResult(
            screenshotPath = relPath,
            urlCalled = url,
            capturedAt = now
        )
    }

    private fun renderBrowserCard(
        url: String,
        title: String,
        status: String,
        snippet: String,
        timestamp: String
    ): ByteArray {
        val width = 1200
        val height = 700
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g: Graphics2D = image.createGraphics()

        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

        // Background
        g.color = Color(245, 247, 250)
        g.fillRect(0, 0, width, height)

        // Browser Header bar
        g.color = Color(30, 41, 59)
        g.fillRect(0, 0, width, 70)

        // Window controls (Red, Yellow, Green circles)
        g.color = Color(239, 68, 68)
        g.fillOval(25, 25, 20, 20)
        g.color = Color(245, 158, 11)
        g.fillOval(55, 25, 20, 20)
        g.color = Color(16, 185, 129)
        g.fillOval(85, 25, 20, 20)

        // Address bar box
        g.color = Color(51, 65, 85)
        g.fillRoundRect(130, 15, width - 160, 40, 8, 8)

        // URL in address bar
        g.color = Color(226, 232, 240)
        g.font = Font("SansSerif", Font.PLAIN, 18)
        g.drawString(url.take(85), 150, 42)

        // Content Area Card
        g.color = Color.WHITE
        g.fillRoundRect(50, 110, width - 100, height - 160, 16, 16)
        g.color = Color(226, 232, 240)
        g.drawRoundRect(50, 110, width - 100, height - 160, 16, 16)

        // Title
        g.color = Color(15, 23, 42)
        g.font = Font("SansSerif", Font.BOLD, 28)
        g.drawString(title.take(60), 90, 170)

        // Metadata badge (Status & Time)
        g.color = Color(71, 85, 105)
        g.font = Font("SansSerif", Font.PLAIN, 16)
        g.drawString("Status: $status    |    Captured: $timestamp", 90, 210)

        // Divider
        g.color = Color(226, 232, 240)
        g.drawLine(90, 235, width - 90, 235)

        // Snippet Text / Body Preview
        g.color = Color(51, 65, 85)
        g.font = Font("SansSerif", Font.PLAIN, 20)

        val words = snippet.split(" ")
        var line = ""
        var y = 280
        for (word in words) {
            if (line.length + word.length > 70) {
                g.drawString(line, 90, y)
                y += 35
                line = "$word "
            } else {
                line += "$word "
            }
            if (y > height - 120) break
        }
        if (line.isNotBlank() && y <= height - 100) {
            g.drawString(line, 90, y)
        }

        g.dispose()

        val baos = ByteArrayOutputStream()
        ImageIO.write(image, "png", baos)
        return baos.toByteArray()
    }
}
