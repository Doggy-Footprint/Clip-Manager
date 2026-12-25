package com.doggy.clip_manager.core.testing.repository

import com.doggy.clip_manager.core.data.repository.TagRepository
import com.doggy.clip_manager.core.model.LabelName
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.Tag
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.TagUse
import com.doggy.clip_manager.core.model.keptGender
import com.doggy.clip_manager.core.model.matchKeyOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TestTagRepository(private val store: TestMetadataStore = TestMetadataStore()) : TagRepository {
    override fun observeTags(kind: MediaKind): Flow<List<TagUse>> = store.state.map { state ->
        state.tags.filter { it.kind == kind }
            .map { tag -> TagUse(tag, state.tagLinks.count { it.labelId == tag.id }) }
            .sortedWith(
                compareByDescending<TagUse> { it.tag.starred }.thenByDescending { it.useCount }
                    .thenBy { matchKeyOf(it.tag.name) }.thenBy { it.tag.gender },
            )
    }

    override suspend fun create(kind: MediaKind, name: LabelName, gender: TagGender): Tag {
        val kept = kind.keptGender(gender)
        return find(kind, kept, name) ?: Tag(store.newId(), kind, kept, name.text, starred = false).also { tag ->
            store.change { copy(tags = tags + tag) }
        }
    }

    private fun find(kind: MediaKind, gender: TagGender, name: LabelName): Tag? =
        store.state.value.tags.firstOrNull { it.kind == kind && it.gender == gender && matchKeyOf(it.name) == name.matchKey }

    override suspend fun rename(id: Long, name: LabelName) {
        val renamed = store.state.value.tags.firstOrNull { it.id == id } ?: return
        val absorbed = find(renamed.kind, renamed.gender, name)?.takeIf { it.id != id }
        val result = renamed.copy(name = name.text, starred = renamed.starred || absorbed?.starred == true)
        store.change {
            copy(
                tags = tags.filterNot { it.id == absorbed?.id }.map { if (it.id == id) result else it },
                tagLinks = if (absorbed == null) tagLinks else tagLinks.merging(from = absorbed.id, into = id),
            )
        }
    }

    override suspend fun setStarred(id: Long, starred: Boolean) = store.change {
        copy(tags = tags.map { if (it.id == id) it.copy(starred = starred) else it })
    }

    override suspend fun delete(id: Long) = store.change {
        copy(tags = tags.filterNot { it.id == id }, tagLinks = tagLinks.filterNotTo(mutableSetOf()) { it.labelId == id })
    }

    override suspend fun attach(fingerprints: Collection<String>, tagIds: Collection<Long>) = store.change {
        copy(tagLinks = tagLinks + linksOf(fingerprints, tagIds.filter { id -> tags.any { it.id == id } }))
    }

    override suspend fun detach(fingerprints: Collection<String>, tagIds: Collection<Long>) = store.change {
        copy(tagLinks = tagLinks - linksOf(fingerprints, tagIds))
    }
}
