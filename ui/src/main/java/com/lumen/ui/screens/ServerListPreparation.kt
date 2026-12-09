package com.lumen.ui.screens

import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class ServerListQuery(
    val group: String, val text: String = "", val protocol: String = "",
    val onlyReachable: Boolean = false, val sort: ServerSort = ServerSort.PING,
    val maxPing: Int = 0, val groupByCountry: Boolean = false,
    /** App language: names and countries sort as they are shown, in this language's order. */
    val language: String = "en"
)

internal data class PreparedServerList(
    val source: List<NodeUiModel>, val query: ServerListQuery,
    val visible: List<NodeUiModel>, val protocols: List<String> = emptyList(),
    val subscribedCount: Int = 0, val manualCount: Int = 0
)

/** CPU work lives off Main. Cancelling the producer prevents an older query publishing later. */
@Composable
internal fun rememberPreparedServerList(nodes: List<NodeUiModel>, query: ServerListQuery): State<PreparedServerList> =
    produceState(PreparedServerList(emptyList(), query, emptyList()), nodes, query) {
        val previous = value
        value = withContext(Dispatchers.Default) {
            if (previous.query == query && selectionOnlyUpdate(previous.source, nodes)) {
                val byId = nodes.associateBy { it.id }
                previous.copy(source = nodes, visible = previous.visible.mapNotNull { byId[it.id] })
            } else prepareServerList(nodes, query)
        }
    }

internal fun selectionOnlyUpdate(previous: List<NodeUiModel>, next: List<NodeUiModel>): Boolean =
    previous.size == next.size && previous.indices.all { i ->
        val a = previous[i]; val b = next[i]
        a === b || a.copy(isSelected = b.isSelected) == b
    }

internal fun prepareServerList(nodes: List<NodeUiModel>, query: ServerListQuery): PreparedServerList {
    val protocols = sortedSetOf<String>()
    var subscribed = 0
    var manual = 0
    nodes.forEach { node ->
        if (node.subscriptionId != null) subscribed++
        if (nodeInGroup(node, GROUP_MANUAL)) manual++
        protocolKey(node).takeIf { it.isNotBlank() }?.let(protocols::add)
    }
    val search = query.text
    val searchEmpty = search.isBlank()
    val candidates = nodesForServerFilter(nodes, query.group).filter { node ->
        (searchEmpty ||
            node.name.contains(search, true) ||
            node.server.contains(search, true) ||
            node.protocol.contains(search, true) ||
            node.displayProtocol.contains(search, true) ||
            (MozillaNodeNaming.isMozillaNode(node) && MozillaNodeNaming.searchKeywords(node).contains(search, true))) &&
            (query.protocol.isBlank() || protocolKey(node) == query.protocol) &&
            (!query.onlyReachable || (node.pingMs ?: 0) > 0) &&
            (query.maxPing <= 0 || (node.pingMs?.let { it in 1..query.maxPing } == true))
    }
    // Sort by what the row shows: Carbon Global servers display their country, not their raw
    // edge name, and countries sort by their name in the app language, not by ISO code
    // (which put Austria before Australia and Bulgaria before Brazil). Every key is resolved
    // once per node, never per comparison.
    val locale = java.util.Locale.forLanguageTag(query.language.ifBlank { "en" })
    val collator = java.text.Collator.getInstance(locale).apply { strength = java.text.Collator.SECONDARY }
    val strings = stringsForLanguage(query.language)
    val names = candidates.associate { it.id to it.localizedName(strings) }
    val nameOf: (NodeUiModel) -> String = { names[it.id] ?: it.name }
    val withinGroup = if (query.sort == ServerSort.PROTOCOL) {
        val keys = candidates.associate { it.id to protocolKey(it) }
        compareBy<NodeUiModel> { keys[it.id] }.thenComparing(nameOf, collator)
    } else serverSortComparator(if (query.sort == ServerSort.COUNTRY) ServerSort.NAME else query.sort, nameOf, collator)
    val comparator = if (query.sort == ServerSort.COUNTRY || query.groupByCountry) {
        val countries = candidates.associate { node ->
            node.id to countryCodeOf(node).takeIf { it.length == 2 }
                ?.let { code -> java.util.Locale("", code).getDisplayCountry(locale).ifBlank { code } }
        }
        // Servers without a country (protocols such as SNI Split) come after every country.
        compareBy<NodeUiModel> { countries[it.id] == null }
            .thenComparing({ countries[it.id].orEmpty() }, collator)
            .then(withinGroup)
    } else withinGroup
    // Pinned servers always come first, in the same order among themselves.
    val pinnedFirst = compareByDescending<NodeUiModel> { it.isPinned }.then(comparator)
    return PreparedServerList(nodes, query, candidates.sortedWith(pinnedFirst), protocols.toList(), subscribed, manual)
}
