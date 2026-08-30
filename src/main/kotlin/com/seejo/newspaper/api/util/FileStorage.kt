package com.seejo.newspaper.api.util

import com.seejo.newspaper.api.config.AppConfig
import org.slf4j.LoggerFactory
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.UUID

/**
 * Abstracts file I/O for IMAGE and REACTION content.
 * All paths are relative to [AppConfig.pathStorage] so that the DB stores
 * portable relative paths, not absolute server paths.
 */
object FileStorage {

    private val log = LoggerFactory.getLogger(FileStorage::class.java)

    private val root: Path get() = Paths.get(AppConfig.pathStorage).toAbsolutePath()

    fun init() {
        Files.createDirectories(root.resolve("images"))
        Files.createDirectories(root.resolve("reactions"))
        log.info("FileStorage initialised at {}", root)
    }

    /**
     * Saves [data] to a subdirectory under root.
     * @param subDir  "images" or "reactions"
     * @param extension  file extension including dot, e.g. ".jpg"
     * @return relative path from storage root, e.g. "images/abc123.jpg"
     */
    fun save(subDir: String, extension: String, data: InputStream): String {
        val filename  = "${UUID.randomUUID()}$extension"
        val relPath   = "$subDir/$filename"
        val absPath   = root.resolve(relPath)
        Files.createDirectories(absPath.parent)
        Files.copy(data, absPath)
        log.debug("Saved file to {}", absPath)
        return relPath
    }

    /** Saves plain text (Reaction content) to the reactions subdir. */
    fun saveText(text: String): String {
        val filename = "${UUID.randomUUID()}.txt"
        val relPath  = "reactions/$filename"
        val absPath  = root.resolve(relPath)
        Files.createDirectories(absPath.parent)
        Files.writeString(absPath, text)
        return relPath
    }

    /** Reads a file by its relative path and returns its content as a String. */
    fun readText(relativePath: String): String =
        Files.readString(root.resolve(relativePath))

    /** Deletes a file by its relative path. Safe to call if file doesn't exist. */
    fun delete(relativePath: String) {
        runCatching { Files.deleteIfExists(root.resolve(relativePath)) }
            .onFailure { log.warn("Could not delete file {}: {}", relativePath, it.message) }
    }

    /** Returns the absolute path for serving or streaming a file. */
    fun absolutePath(relativePath: String): Path = root.resolve(relativePath)
}
