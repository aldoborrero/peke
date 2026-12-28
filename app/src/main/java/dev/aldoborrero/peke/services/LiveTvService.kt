package dev.aldoborrero.peke.services

import dev.aldoborrero.peke.data.model.BaseItem
import dev.aldoborrero.peke.ui.toServerString
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.liveTvApi
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LiveTvService
    @Inject
    constructor(
        private val api: ApiClient,
    ) {
        /**
         * Fetch a tv program by ID
         */
        suspend fun fetchProgramForDialog(programId: UUID): BaseItem {
            val result =
                api.liveTvApi
                    .getProgram(programId.toServerString())
                    .content
                    .let { BaseItem(it) }
            return result
        }
    }
