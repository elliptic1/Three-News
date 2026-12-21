package com.tbse.threenews.domain

import kotlinx.serialization.Serializable

@Serializable
data class NewsStory(
    val title: String,
    val link: String,
    val imageUrl: String?,
    val publishedAtEpochMs: Long?,
    val sourceId: String,
    val sourceName: String,
)
