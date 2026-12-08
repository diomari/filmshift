package tech.filmshift.filmshift.model

import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline

@JvmInline @Serializable value class ProjectId(val value: String)

@JvmInline @Serializable value class ClipId(val value: String)

@JvmInline @Serializable value class LutId(val value: String)
