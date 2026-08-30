package com.seejo.newspaper.api.services

import com.seejo.newspaper.api.config.AppConfig
import com.seejo.newspaper.api.domain.models.PrintPageResponse
import com.seejo.newspaper.api.domain.models.PrintResponse
import com.seejo.newspaper.api.util.FileStorage
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.slf4j.LoggerFactory
import java.io.ByteArrayOutputStream
import java.nio.file.Files

object PdfNewspaperGenerator {

    private val log = LoggerFactory.getLogger(PdfNewspaperGenerator::class.java)

    /**
     * Assembles and renders a multi-page PDF for a published Newspaper.
     * Page 1 is the Cover & Table of Contents.
     * Pages 2..N are the Section articles.
     */
    fun generatePdf(
        headline: String,
        message: String,
        issueNumber: Int,
        print: PrintResponse
    ): ByteArray {
        val document = PDDocument()

        try {
            val fontBold = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)
            val fontRegular = PDType1Font(Standard14Fonts.FontName.HELVETICA)
            val fontItalic = PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE)

            // ═════════════════════════════════════════════════════════════════
            // PAGE 1: COVER & TABLE OF CONTENTS
            // ═════════════════════════════════════════════════════════════════
            val coverPage = PDPage(PDRectangle.A4)
            document.addPage(coverPage)

            PDPageContentStream(document, coverPage).use { cs ->
                val pageWidth = coverPage.mediaBox.width
                val pageHeight = coverPage.mediaBox.height

                // Top Header Line
                cs.setLineWidth(3f)
                cs.moveTo(50f, pageHeight - 50f)
                cs.lineTo(pageWidth - 50f, pageHeight - 50f)
                cs.stroke()

                // Newspaper Name / Banner
                cs.beginText()
                cs.setFont(fontBold, 32f)
                cs.newLineAtOffset(50f, pageHeight - 85f)
                cs.showText("THE NEWSPAPER")
                cs.endText()

                // Subtitle: Issue & Date
                cs.beginText()
                cs.setFont(fontRegular, 14f)
                cs.newLineAtOffset(50f, pageHeight - 110f)
                cs.showText("Issue $issueNumber  •  Created: ${print.createdAt.take(19).replace('T', ' ')}")
                cs.endText()

                // Headline Line separator
                cs.setLineWidth(1f)
                cs.moveTo(50f, pageHeight - 125f)
                cs.lineTo(pageWidth - 50f, pageHeight - 125f)
                cs.stroke()

                // Cover Headline
                cs.beginText()
                cs.setFont(fontBold, 22f)
                cs.newLineAtOffset(50f, pageHeight - 160f)
                cs.showText(sanitizeText(headline.take(50)))
                cs.endText()

                // Cover Message / Editor Note
                if (message.isNotBlank()) {
                    cs.beginText()
                    cs.setFont(fontItalic, 12f)
                    cs.newLineAtOffset(50f, pageHeight - 185f)
                    cs.showText("\"${sanitizeText(message.take(100))}\"")
                    cs.endText()
                }

                // Table of Contents Header
                cs.setLineWidth(1.5f)
                cs.moveTo(50f, pageHeight - 220f)
                cs.lineTo(pageWidth - 50f, pageHeight - 220f)
                cs.stroke()

                cs.beginText()
                cs.setFont(fontBold, 16f)
                cs.newLineAtOffset(50f, pageHeight - 245f)
                cs.showText("TABLE OF CONTENTS")
                cs.endText()

                // TOC Items
                var tocY = pageHeight - 280f
                print.sections.forEach { section ->
                    cs.beginText()
                    cs.setFont(fontBold, 13f)
                    cs.newLineAtOffset(50f, tocY)
                    cs.showText("SECTION: #${section.tagName.uppercase()}")
                    cs.endText()
                    tocY -= 20f

                    section.pages.forEach { page ->
                        val displayTitle = if (page.isRandom) {
                            "[${AppConfig.randomPageTitle}] ${page.title}"
                        } else {
                            page.title
                        }
                        cs.beginText()
                        cs.setFont(fontRegular, 11f)
                        cs.newLineAtOffset(70f, tocY)
                        val titleSnippet = sanitizeText(displayTitle.take(55))
                        cs.showText("$titleSnippet ................................ Page ${page.pageNumber}")
                        cs.endText()
                        tocY -= 18f

                        if (tocY < 80f) return@forEach
                    }
                    tocY -= 10f
                }

                // Page number
                cs.beginText()
                cs.setFont(fontRegular, 10f)
                cs.newLineAtOffset(pageWidth / 2 - 20f, 35f)
                cs.showText("Page 1")
                cs.endText()
            }

            // ═════════════════════════════════════════════════════════════════
            // PAGES 2..N: ARTICLE PAGES
            // ═════════════════════════════════════════════════════════════════
            print.sections.forEach { section ->
                section.pages.forEach { page ->
                    val articlePage = PDPage(PDRectangle.A4)
                    document.addPage(articlePage)

                    renderArticlePage(
                        document = document,
                        page = articlePage,
                        sectionTag = section.tagName,
                        pageData = page,
                        fontBold = fontBold,
                        fontRegular = fontRegular,
                        fontItalic = fontItalic
                    )
                }
            }

            val baos = ByteArrayOutputStream()
            document.save(baos)
            return baos.toByteArray()
        } finally {
            document.close()
        }
    }

    private fun renderArticlePage(
        document: PDDocument,
        page: PDPage,
        sectionTag: String,
        pageData: PrintPageResponse,
        fontBold: PDType1Font,
        fontRegular: PDType1Font,
        fontItalic: PDType1Font
    ) {
        PDPageContentStream(document, page).use { cs ->
            val pageWidth = page.mediaBox.width
            val pageHeight = page.mediaBox.height

            // Top Header: Section Tag
            cs.setLineWidth(1.5f)
            cs.moveTo(50f, pageHeight - 45f)
            cs.lineTo(pageWidth - 50f, pageHeight - 45f)
            cs.stroke()

            cs.beginText()
            cs.setFont(fontBold, 11f)
            cs.newLineAtOffset(50f, pageHeight - 40f)
            cs.showText("SECTION: #${sectionTag.uppercase()}")
            cs.endText()

            // Special wildcard badge if random page
            if (pageData.isRandom) {
                cs.beginText()
                cs.setFont(fontBold, 11f)
                cs.newLineAtOffset(pageWidth - 250f, pageHeight - 40f)
                cs.showText("★ ${sanitizeText(AppConfig.randomPageTitle.uppercase())}")
                cs.endText()
            }

            // Article Title / Description
            cs.beginText()
            cs.setFont(fontBold, 18f)
            cs.newLineAtOffset(50f, pageHeight - 75f)
            cs.showText(sanitizeText(pageData.title.take(55)))
            cs.endText()

            // Credit & Owner metadata
            var metaY = pageHeight - 95f
            val metaInfo = buildString {
                pageData.credit?.takeIf { it.isNotBlank() }?.let { append("Credit: $it    ") }
                pageData.ownerInfo?.takeIf { it.isNotBlank() }?.let { append("Owner: $it    ") }
                append("Type: ${pageData.contentType}")
            }
            cs.beginText()
            cs.setFont(fontItalic, 10f)
            cs.newLineAtOffset(50f, metaY)
            cs.showText(sanitizeText(metaInfo))
            cs.endText()

            cs.setLineWidth(0.5f)
            cs.moveTo(50f, metaY - 10f)
            cs.lineTo(pageWidth - 50f, metaY - 10f)
            cs.stroke()

            var contentY = metaY - 30f

            // Render Content according to Type
            when (pageData.contentType) {
                "IMAGE" -> {
                    val imgPath = pageData.contentPath?.let { FileStorage.absolutePath(it) }
                    if (imgPath != null && Files.exists(imgPath)) {
                        try {
                            val pdImage = PDImageXObject.createFromFile(imgPath.toString(), document)
                            val imgWidth = 495f
                            val imgHeight = 450f
                            cs.drawImage(pdImage, 50f, contentY - imgHeight, imgWidth, imgHeight)
                        } catch (e: Exception) {
                            log.warn("Could not draw image for scoop {}: {}", pageData.scoopId, e.message)
                            drawPlaceholder(cs, "Image preview unavailable: ${e.message}", 50f, contentY - 300f, 495f, 300f, fontRegular)
                        }
                    } else {
                        drawPlaceholder(cs, "Image file not found on disk", 50f, contentY - 300f, 495f, 300f, fontRegular)
                    }
                }
                "WEB_LINK" -> {
                    val ssPath = pageData.screenshotPath?.let { FileStorage.absolutePath(it) }
                    if (ssPath != null && Files.exists(ssPath)) {
                        try {
                            val pdImage = PDImageXObject.createFromFile(ssPath.toString(), document)
                            val imgWidth = 495f
                            val imgHeight = 350f
                            cs.drawImage(pdImage, 50f, contentY - imgHeight, imgWidth, imgHeight)

                            // Link details below screenshot
                            cs.beginText()
                            cs.setFont(fontRegular, 11f)
                            cs.newLineAtOffset(50f, contentY - imgHeight - 30f)
                            cs.showText("Original URL: ${sanitizeText(pageData.webLinkUrl ?: "N/A").take(70)}")
                            cs.endText()
                        } catch (e: Exception) {
                            drawPlaceholder(cs, "Screenshot preview unavailable: ${e.message}", 50f, contentY - 250f, 495f, 250f, fontRegular)
                        }
                    } else {
                        drawPlaceholder(cs, "Web Link: ${pageData.webLinkUrl ?: "N/A"}", 50f, contentY - 250f, 495f, 250f, fontRegular)
                    }
                }
                "REACTION" -> {
                    val reactionText = pageData.contentPath?.let {
                        runCatching { FileStorage.readText(it) }.getOrNull()
                    } ?: pageData.title

                    val lines = wrapText(reactionText, 70)
                    var textY = contentY
                    cs.setFont(fontRegular, 11f)

                    lines.take(38).forEach { line ->
                        cs.beginText()
                        cs.newLineAtOffset(50f, textY)
                        cs.showText(sanitizeText(line))
                        cs.endText()
                        textY -= 16f
                    }
                }
                else -> {
                    drawPlaceholder(cs, "Content type: ${pageData.contentType}", 50f, contentY - 200f, 495f, 200f, fontRegular)
                }
            }

            // Page Footer
            cs.beginText()
            cs.setFont(fontRegular, 10f)
            cs.newLineAtOffset(pageWidth / 2 - 20f, 35f)
            cs.showText("Page ${pageData.pageNumber}")
            cs.endText()
        }
    }

    private fun drawPlaceholder(
        cs: PDPageContentStream,
        text: String,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        font: PDType1Font
    ) {
        cs.setLineWidth(1f)
        cs.addRect(x, y, w, h)
        cs.stroke()

        cs.beginText()
        cs.setFont(font, 12f)
        cs.newLineAtOffset(x + 20f, y + h / 2)
        cs.showText(sanitizeText(text.take(60)))
        cs.endText()
    }

    private fun wrapText(text: String, lineLength: Int): List<String> {
        val words = text.replace("\r", "").split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var currentLine = ""
        for (word in words) {
            if (currentLine.length + word.length > lineLength) {
                if (currentLine.isNotBlank()) lines.add(currentLine.trim())
                currentLine = "$word "
            } else {
                currentLine += "$word "
            }
        }
        if (currentLine.isNotBlank()) lines.add(currentLine.trim())
        return lines
    }

    private fun sanitizeText(input: String): String {
        return input.replace("\n", " ")
            .replace("\r", "")
            .replace("\t", " ")
            .filter { it.code in 32..126 }
    }
}
