package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.model.ActorUse
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.TagGender
import com.doggy.clip_manager.core.model.TagUse
import com.doggy.clip_manager.core.model.matchKeyOf
import kotlinx.serialization.Serializable

internal enum class GridSort(val startsDescending: Boolean) {
    VOTES(true),
    NAME(false),
    MODIFIED(true),
    SIZE(true),
    LENGTH(true),
    PLAYED(true),
    ;

    companion object {
        fun offeredFor(kind: MediaKind): List<GridSort> = when (kind) {
            MediaKind.VIDEO -> entries
            MediaKind.AUDIO -> entries - PLAYED
            MediaKind.IMAGE -> entries - LENGTH - PLAYED
        }
    }
}

@Serializable
internal data class SortOrder(val key: GridSort = GridSort.NAME, val descending: Boolean = false) {
    fun choosing(next: GridSort): SortOrder =
        if (next == key) copy(descending = !descending) else SortOrder(next, next.startsDescending)

    companion object {
        fun startingFor(kind: MediaKind): SortOrder =
            if (kind == MediaKind.VIDEO) SortOrder(GridSort.VOTES, descending = true) else SortOrder()
    }
}

@Serializable
internal enum class LabelRule { INCLUDE, ANY_OF, EXCLUDE }

@Serializable
internal data class GridFilter(
    val search: String? = null,
    val tagRules: Map<Long, LabelRule> = emptyMap(),
    val actorRules: Map<Long, LabelRule> = emptyMap(),
    val untaggedOnly: Boolean = false,
    val watchStates: Set<WatchState> = emptySet(),
) {
    val ruleCount: Int get() = tagRules.size + actorRules.size + watchStates.size + if (untaggedOnly) 1 else 0

    fun togglingTag(id: Long, rule: LabelRule): GridFilter = copy(tagRules = tagRules.toggling(id, rule), untaggedOnly = false)

    fun togglingActor(id: Long, rule: LabelRule): GridFilter = copy(actorRules = actorRules.toggling(id, rule))

    fun togglingUntagged(): GridFilter = copy(untaggedOnly = !untaggedOnly, tagRules = emptyMap())

    fun togglingWatchState(state: WatchState): GridFilter =
        copy(watchStates = if (state in watchStates) watchStates - state else watchStates + state)

    fun withoutRules(): GridFilter = GridFilter(search = search)

    fun knownIn(choices: LabelChoices): GridFilter = copy(
        tagRules = tagRules.filterKeys { id -> choices.tags.any { it.id == id } },
        actorRules = actorRules.filterKeys { id -> choices.actors.any { it.id == id } },
    )

    private fun Map<Long, LabelRule>.toggling(id: Long, rule: LabelRule) = if (this[id] == rule) this - id else this + (id to rule)
}

internal data class GridQuery(
    val filter: GridFilter = GridFilter(),
    val sort: SortOrder = SortOrder(),
    val folders: Set<String> = emptySet(),
)

private val WORD_GAP = Regex("[\\s\\p{Z}]+")

internal fun List<MediaCard>.matching(filter: GridFilter, played: Map<String, Played> = emptyMap()): List<MediaCard> {
    val words = filter.search.orEmpty().split(WORD_GAP).map(::matchKeyOf).filter { it.isNotEmpty() }
    if (words.isEmpty() && filter.ruleCount == 0) return this
    val tags = RuleSet(filter.tagRules)
    val actors = RuleSet(filter.actorRules)
    return filter { card ->
        (!filter.untaggedOnly || card.tags.isEmpty()) &&
            (filter.watchStates.isEmpty() || played[card.entry.uri].watchState in filter.watchStates) &&
            tags.accepts(card.tags) { it.id } &&
            actors.accepts(card.actors) { it.id } &&
            words.all { it in card.searchKey }
    }
}

private class RuleSet(rules: Map<Long, LabelRule>) {
    private val included = rules.filterValues { it == LabelRule.INCLUDE }.keys
    private val anyOf = rules.filterValues { it == LabelRule.ANY_OF }.keys
    private val excluded = rules.filterValues { it == LabelRule.EXCLUDE }.keys

    fun <T> accepts(labels: List<T>, idOf: (T) -> Long): Boolean =
        included.all { id -> labels.any { idOf(it) == id } } &&
            (anyOf.isEmpty() || labels.any { idOf(it) in anyOf }) &&
            labels.none { idOf(it) in excluded }
}

internal data class LabelChoice(
    val id: Long,
    val name: String,
    val cards: Int,
    val gender: TagGender = TagGender.NONE,
    val starred: Boolean = false,
)

internal data class LabelChoices(val tags: List<LabelChoice> = emptyList(), val actors: List<LabelChoice> = emptyList())

internal fun labelChoices(cards: List<MediaCard>, tags: List<TagUse>, actors: List<ActorUse>): LabelChoices {
    val cardsByTag = cards.flatMap { it.tags }.groupingBy { it.id }.eachCount()
    val cardsByActor = cards.flatMap { it.actors }.groupingBy { it.id }.eachCount()
    val order = compareByDescending<LabelChoice> { it.starred }.thenByDescending { it.cards }.thenBy { matchKeyOf(it.name) }.thenBy { it.gender }
    return LabelChoices(
        tags = tags.map { (tag) -> LabelChoice(tag.id, tag.name, cardsByTag[tag.id] ?: 0, tag.gender, tag.starred) }.sortedWith(order),
        actors = actors.map { (actor) -> LabelChoice(actor.id, actor.name, cardsByActor[actor.id] ?: 0) }.sortedWith(order),
    )
}
