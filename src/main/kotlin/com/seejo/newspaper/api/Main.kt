package com.seejo.newspaper.api

import com.seejo.newspaper.api.config.AppConfig
import com.seejo.newspaper.api.db.DatabaseFactory
import com.seejo.newspaper.api.plugins.configureSecurity
import com.seejo.newspaper.api.plugins.configureSerialization
import com.seejo.newspaper.api.plugins.configureStatusPages
import com.seejo.newspaper.api.routes.*
import com.seejo.newspaper.api.services.*
import com.seejo.newspaper.api.util.FileStorage
import io.ktor.client.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.routing.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("Application")

fun main() {
    log.info("Starting Newspaper API…")

    DatabaseFactory.init()
    FileStorage.init()

    val httpClient = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }

    val authService            = AuthService(httpClient)
    val userService            = UserService()
    val feedService            = FeedService()
    val tagService             = TagService()
    val scoopService           = ScoopService(tagService)
    val pollingService         = FeedPollingService(feedService, scoopService)
    val webScreenshotService   = WebScreenshotService(httpClient)
    val glacialArchiveService  = GlacialArchiveService()
    val printService           = PrintService(webScreenshotService)
    val newspaperService       = NewspaperService(printService, glacialArchiveService)

    val supervisorJob  = SupervisorJob()
    val pollingScope   = CoroutineScope(supervisorJob)

    embeddedServer(Netty, port = AppConfig.port, host = "0.0.0.0") {
        configureSerialization()
        configureSecurity(authService)
        configureStatusPages()

        routing {
            authRoutes(authService)
            userRoutes(userService)
            feedRoutes(feedService)
            tagRoutes(tagService)
            scoopRoutes(scoopService)
            queueRoutes(scoopService)
            readerFeedRoutes(scoopService)
            printRoutes(printService, newspaperService)
            newspaperRoutes(newspaperService)
            glacialRoutes(glacialArchiveService)
        }

        environment.monitor.subscribe(ServerReady) {
            pollingService.start(pollingScope, intervalMs = 60_000L)
            log.info("Feed polling service started")
        }
        environment.monitor.subscribe(ApplicationStopped) {
            supervisorJob.cancel()
            httpClient.close()
            log.info("Newspaper API shut down cleanly")
        }

    }.start(wait = true)
}
