package com.seejo.newspaper.api.util

import com.github.luben.zstd.Zstd
import com.seejo.newspaper.api.config.AppConfig
import org.slf4j.LoggerFactory
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.UUID

/**
 * Abstracts file I/O for publishable content (under scoops/) and glacial archives (under glacial/).
 * All paths are relative to [AppConfig.pathStorage].
 */
object FileStorage {

    private val log = LoggerFactory.getLogger(FileStorage::class.java)

    val root: Path get() = Paths.get(AppConfig.pathStorage).toAbsolutePath()

    fun init() {
        Files.createDirectories(root.resolve("scoops/images"))
        Files.createDirectories(root.resolve("scoops/reactions"))
        Files.createDirectories(root.resolve("scoops/screenshots"))
        Files.createDirectories(root.resolve("newspapers"))
        Files.createDirectories(root.resolve("glacial"))
        log.info("FileStorage initialised at {}", root)
    }

    /**
     * Saves [data] to a subdirectory under root.
     * @param subDir e.g. "scoops/images", "scoops/reactions", "scoops/screenshots", "newspapers"
     * @param extension file extension including dot, e.g. ".jpg"
     * @return relative path from storage root, e.g. "scoops/images/abc123.jpg"
     */
    fun save(subDir: String, extension: String, data: InputStream): String {
        val filename = "${UUID.randomUUID()}$extension"
        val normalizedSubDir = if (subDir.startsWith("scoops/") || subDir == "newspapers" || subDir == "glacial") {
            subDir
        } else {
            "scoops/$subDir"
        }
        val relPath = "$normalizedSubDir/$filename"
        val absPath = root.resolve(relPath)
        Files.createDirectories(absPath.parent)
        Files.copy(data, absPath)
        log.debug("Saved file to {}", absPath)
        return relPath
    }

    /** Saves plain text (Reaction content) to scoops/reactions subdir. */
    fun saveText(text: String): String {
        val filename = "${UUID.randomUUID()}.txt"
        val relPath  = "scoops/reactions/$filename"
        val absPath  = root.resolve(relPath)
        Files.createDirectories(absPath.parent)
        Files.writeString(absPath, text)
        return relPath
    }

    /** Saves a PDF document byte array to newspapers/ directory. */
    fun saveNewspaperPdf(pdfBytes: ByteArray): String {
        val filename = "newspaper-${UUID.randomUUID()}.pdf"
        val relPath = "newspapers/$filename"
        val absPath = root.resolve(relPath)
        Files.createDirectories(absPath.parent)
        Files.write(absPath, pdfBytes)
        return relPath
    }

    /** Reads a file by its relative path and returns its content as a String. */
    fun readText(relativePath: String): String =
        Files.readString(root.resolve(relativePath))

    /** Reads a file by its relative path and returns its content as ByteArray. */
    fun readBytes(relativePath: String): ByteArray =
        Files.readAllBytes(root.resolve(relativePath))

    /** Deletes a file by its relative path. Safe to call if file doesn't exist. */
    fun delete(relativePath: String) {
        runCatching { Files.deleteIfExists(root.resolve(relativePath)) }
            .onFailure { log.warn("Could not delete file {}: {}", relativePath, it.message) }
    }

    /** Returns the absolute path for serving or streaming a file. */
    fun absolutePath(relativePath: String): Path = root.resolve(relativePath)

    // ─── Glacial Zstandard Compression ─────────────────────────────────────────

    /** Compresses raw bytes with Zstandard level 19 for maximum compression ratio. */
    fun compressZstd(data: ByteArray): ByteArray {
        return Zstd.compress(data, 19)
    }

    /** Decompresses Zstandard-compressed bytes. */
    fun decompressZstd(compressed: ByteArray): ByteArray {
        val originalSize = Zstd.decompressedSize(compressed)
        val dst = ByteArray(if (originalSize > 0) originalSize.toInt() else compressed.size * 5)
        val decompressedSize = Zstd.decompress(dst, compressed)
        return if (decompressedSize == dst.size.toLong()) dst else dst.copyOf(decompressedSize.toInt())
    }

    /**
     * Saves a compressed file to the glacial/ folder.
     * Returns the relative path e.g. "glacial/uuid.zst"
     */
    fun saveGlacial(filenameHint: String, compressedBytes: ByteArray): String {
        val filename = "${UUID.randomUUID()}-$filenameHint.zst"
        val relPath = "glacial/$filename"
        val absPath = root.resolve(relPath)
        Files.createDirectories(absPath.parent)
        Files.write(absPath, compressedBytes)
        return relPath
    }
}
