package com.doggy.clip_manager.feature.fileinfo

import com.doggy.clip_manager.core.data.repository.ActorRepository
import com.doggy.clip_manager.core.data.repository.TagRepository
import com.doggy.clip_manager.core.model.Actor
import com.doggy.clip_manager.core.model.FileInfo
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.matchKeyOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

internal enum class LabelCategory(val tagKind: MediaKind?) {
    VIDEO_TAGS(MediaKind.VIDEO),
    AUDIO_TAGS(MediaKind.AUDIO),
    IMAGE_TAGS(MediaKind.IMAGE),
    ACTORS(null),
    ;

    val hasGender: Boolean get() = tagKind == MediaKind.IMAGE

    companion object {
        fun tagsOf(kind: MediaKind): LabelCategory = when (kind) {
            MediaKind.VIDEO -> VIDEO_TAGS
            MediaKind.AUDIO -> AUDIO_TAGS
            MediaKind.IMAGE -> IMAGE_TAGS
        }
    }
}

internal data class LabelKey(val name: String, val gender: TagGender)

internal data class Label(val name: LabelName, val gender: TagGender = TagGender.NONE) {
    val key: LabelKey = LabelKey(name.matchKey, gender)

    companion object {
        fun parse(input: String, gender: TagGender = TagGender.NONE): Label? = LabelName.parse(input.trim())?.let { Label(it, gender) }
    }
}

internal data class StoredLabel(val id: Long, val label: Label, val starred: Boolean, val useCount: Int)

internal fun List<StoredLabel>.matching(input: String): List<StoredLabel> {
    val typed = matchKeyOf(input)
    return filter { typed in it.label.key.name }
        .sortedWith(compareByDescending<StoredLabel> { it.starred }.thenByDescending { it.label.key.name.startsWith(typed) })
}

internal fun FileInfo.attached(category: LabelCategory): Map<Label, Long> {
    val named = when (val kind = category.tagKind) {
        null -> actors.map { it.label() to it.id }
        else -> tags.filter { it.kind == kind }.map { it.label() to it.id }
    }
    return named.mapNotNull { (label, id) -> label?.let { it to id } }.toMap()
}

private fun Tag.label(): Label? = Label.parse(name, gender)

private fun Actor.label(): Label? = Label.parse(name)

internal class LabelStore @Inject constructor(private val tags: TagRepository, private val actors: ActorRepository) {
    fun observe(category: LabelCategory): Flow<List<StoredLabel>> {
        val kind = category.tagKind ?: return actors.observeActors().map { uses ->
            uses.mapNotNull { (actor, count) -> actor.label()?.let { StoredLabel(actor.id, it, starred = false, count) } }
        }
        return tags.observeTags(kind).map { uses ->
            uses.mapNotNull { (tag, count) -> tag.label()?.let { StoredLabel(tag.id, it, tag.starred, count) } }
        }
    }

    suspend fun attach(category: LabelCategory, fingerprints: Collection<String>, labels: Collection<Label>) {
        val kind = category.tagKind
        if (kind == null) {
            actors.attach(fingerprints, labels.map { actors.create(it.name).id })
        } else {
            tags.attach(fingerprints, labels.map { tags.create(kind, it.name, it.gender).id })
        }
    }

    suspend fun detach(category: LabelCategory, fingerprint: String, id: Long) =
        if (category.tagKind == null) actors.detach(listOf(fingerprint), listOf(id)) else tags.detach(listOf(fingerprint), listOf(id))

    suspend fun rename(category: LabelCategory, id: Long, name: LabelName) =
        if (category.tagKind == null) actors.rename(id, name) else tags.rename(id, name)

    suspend fun delete(category: LabelCategory, id: Long) =
        if (category.tagKind == null) actors.delete(id) else tags.delete(id)

    suspend fun setStarred(id: Long, starred: Boolean) = tags.setStarred(id, starred)
}
