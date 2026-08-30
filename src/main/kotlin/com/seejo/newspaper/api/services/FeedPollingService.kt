package com.seejo.newspaper.api.services

import com.rometools.rome.io.SyndFeedInput
import com.rometools.rome.io.XmlReader
import kotlinx.coroutines.*
import org.slf4j.LoggerFactory
import java.net.URL

/**
 * Background coroutine job that polls managed RSS/Atom feeds on a configurable interval.
 * On each tick it:
 *  1. Loads all feeds whose last_polled_at is null or past due
 *  2. Fetches and parses the feed with Rome
 *  3. Ingests each feed item as a WEB_LINK Scoop via [ScoopService.ingestFeedItem]
 *  4. Updates last_polled_at via [FeedService.markPolled]
 */
class FeedPollingService(
    private val feedService: FeedService,
    private val scoopService: ScoopService
) {
    private val log = LoggerFactory.getLogger(FeedPollingService::class.java)

    /**
     * Launches the polling loop in [scope]. Returns the launched [Job] so the caller can cancel it.
     * [intervalMs] controls how often the scheduler wakes up to look for due feeds.
     */
    fun start(scope: CoroutineScope, intervalMs: Long = 60_000L): Job {
        log.info("Feed polling service starting (check interval: {}ms)", intervalMs)
        return scope.launch {
            while (isActive) {
                try {
                    pollDueFeeds()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.error("Feed polling cycle failed", e)
                }
                delay(intervalMs)
            }
        }
    }

    private suspend fun pollDueFeeds() {
        val dueFeeds = feedService.getFeedsDue()
        if (dueFeeds.isEmpty()) return

        log.info("Polling {} due feed(s)", dueFeeds.size)
        dueFeeds.forEach { feed ->
            try {
                pollFeed(feed)
                feedService.markPolled(feed.feedId)
            } catch (e: Exception) {
                log.warn("Failed to poll feed '{}' ({}): {}", feed.name, feed.url, e.message)
            }
        }
    }

    private suspend fun pollFeed(feed: FeedService.FeedRow) {
        log.debug("Polling feed: {} ({})", feed.name, feed.url)
        val syndFeed = withContext(Dispatchers.IO) {
            SyndFeedInput().build(XmlReader(URL(feed.url)))
        }

        var ingested = 0
        syndFeed.entries.forEach { entry ->
            val url = entry.link ?: entry.uri ?: return@forEach
            val description = buildString {
                append(entry.title ?: "(no title)")
                entry.description?.value?.takeIf { it.isNotBlank() }?.let {
                    append(" — ")
                    append(it.take(500))
                }
            }
            val result = scoopService.ingestFeedItem(feed.feedId, url, description)
            if (result is ScoopService.ScoopResult.Created) ingested++
        }

        log.info("Feed '{}': {} new scoop(s) ingested", feed.name, ingested)
    }
}
