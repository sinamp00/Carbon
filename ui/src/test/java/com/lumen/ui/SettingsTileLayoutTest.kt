package com.lumen.ui

import com.lumen.ui.screens.*
import org.junit.Assert.*
import org.junit.Test

class SettingsTileLayoutTest {
    @Test fun oldInstallUsesCuratedLayoutAndIntentionalEmptyLayoutStaysEmpty() {
        assertEquals(defaultSettingsTiles(), decodeSettingsTiles(""))
        assertEquals(defaultSettingsTiles(), decodeSettingsTiles("unreadable"))
        assertTrue(decodeSettingsTiles(encodeSettingsTiles(emptyList())).isEmpty())
    }

    @Test fun orderSizesAndHiddenTilesSurviveStorageRoundTrip() {
        val tiles = defaultSettingsTiles().reversed().drop(2).map {
            it.copy(size = it.size.next())
        }
        assertEquals(tiles, decodeSettingsTiles(encodeSettingsTiles(tiles)))
    }

    @Test fun storageIgnoresUnknownAndDuplicateIdsWithoutLosingKnownTiles() {
        val tiles = decodeSettingsTiles("v1|unknown:SMALL,account:WIDE,dns:TALL,dns:WIDE,app:invalid")
        assertEquals(
            listOf(SettingsTileId.DNS, SettingsTileId.APP, SettingsTileId.SHARE, SettingsTileId.MOZILLA, SettingsTileId.COMMUNITY, SettingsTileId.TOUR),
            tiles.map { it.id }
        )
        assertEquals(SettingsTileSize.TALL, tiles.first { it.id == SettingsTileId.DNS }.size)
        assertEquals(SettingsTileSize.SMALL, tiles.first { it.id == SettingsTileId.APP }.size)
        assertEquals(defaultSettingsTiles(), decodeSettingsTiles("v1|unknown:WIDE"))
    }

    @Test fun communityMozillaAndTourAreAddedOnceToOldLayoutsAndCanThenBeHidden() {
        val migrated = decodeSettingsTiles("v1|dns:FULL")
        assertEquals(SettingsTileId.DNS, migrated.first().id)
        assertEquals(SettingsTileSize.FULL, migrated.first { it.id == SettingsTileId.DNS }.size)
        assertTrue(migrated.any { it.id == SettingsTileId.MOZILLA })
        assertTrue(migrated.any { it.id == SettingsTileId.COMMUNITY })
        assertEquals(listOf(SettingsTileId.TOUR, SettingsTileId.SHARE), migrated.takeLast(2).map { it.id })

        val migratedV2 = decodeSettingsTiles("v2|dns:FULL,community:WIDE")
        assertEquals(
            listOf(SettingsTileId.DNS, SettingsTileId.MOZILLA, SettingsTileId.COMMUNITY, SettingsTileId.TOUR, SettingsTileId.SHARE),
            migratedV2.map { it.id }
        )

        val migratedV3 = decodeSettingsTiles("v3|dns:FULL,community:WIDE")
        assertEquals(
            listOf(SettingsTileId.DNS, SettingsTileId.COMMUNITY, SettingsTileId.TOUR, SettingsTileId.SHARE),
            migratedV3.map { it.id }
        )

        val migratedV4WithLegacyAccount = decodeSettingsTiles("v4|account:WIDE,dns:FULL,community:WIDE")
        assertEquals(
            listOf(SettingsTileId.DNS, SettingsTileId.COMMUNITY, SettingsTileId.SHARE),
            migratedV4WithLegacyAccount.map { it.id }
        )

        val hidden = migrated.filterNot {
            it.id == SettingsTileId.COMMUNITY || it.id == SettingsTileId.MOZILLA || it.id == SettingsTileId.TOUR
        }
        assertEquals(hidden, decodeSettingsTiles(encodeSettingsTiles(hidden)))
    }

    @Test fun movingATilePreservesItsSizeAndEveryOtherTilesRelativeOrder() {
        val tiles = defaultSettingsTiles()
        val moved = moveSettingsTile(tiles, 0, tiles.lastIndex)
        assertEquals(tiles.first(), moved.last())
        assertEquals(tiles.drop(1), moved.dropLast(1))
        assertEquals(tiles, moveSettingsTile(moved, moved.lastIndex, 0))
        assertEquals(tiles, moveSettingsTile(tiles, -1, 0))
    }

    @Test fun mixedSizesNeverOverlapOrEscapeTheGridAfterReorderAndResize() {
        for (columns in listOf(2, 4)) {
            for (rotation in SettingsTileId.entries.indices) {
                for (size in SettingsTileSize.entries) {
                    val defaults = defaultSettingsTiles()
                    val tiles = (defaults.drop(rotation) + defaults.take(rotation)).mapIndexed { index, tile ->
                        if (index % 2 == 0) tile.copy(size = size) else tile
                    }
                    val placements = placeSettingsTiles(tiles, columns)
                    assertEquals(tiles, placements.map { it.tile })
                    val cells = mutableSetOf<Pair<Int, Int>>()
                    placements.forEach { placement ->
                        assertTrue(placement.column >= 0)
                        assertTrue(placement.column + placement.tile.size.columns <= columns)
                        repeat(placement.tile.size.rows) { y -> repeat(placement.tile.size.columns) { x ->
                            assertTrue("Overlapping tiles", cells.add(placement.column + x to placement.row + y))
                        } }
                    }
                }
            }
        }
    }

    @Test fun editorActionsAreTranslatedInEveryLanguage() {
        listOf("en", "ru", "zh", "fa").forEach { language ->
            val s = stringsForLanguage(language)
            listOf(s.settingsEditTiles, s.settingsTileEditHint, s.settingsAddTile, s.settingsHideTile,
                s.settingsResizeTile, s.settingsMoveEarlier, s.settingsMoveLater, s.settingsTileSmall,
                s.settingsTileWide, s.settingsTileTall, s.settingsAllTilesAdded, s.settingsResetTiles)
                .forEach { assertTrue(it.isNotBlank()) }
        }
    }

    @Test fun shareTileLandsAfterTrafficInOldLayoutsAndStaysHiddenOnceHidden() {
        val migrated = decodeSettingsTiles("v4|app:SMALL,traffic:SMALL,logs:SMALL")
        assertEquals(
            listOf(SettingsTileId.APP, SettingsTileId.TRAFFIC, SettingsTileId.SHARE, SettingsTileId.LOGS),
            migrated.map { it.id }
        )
        assertEquals(listOf(SettingsTileId.APP), decodeSettingsTiles("v5|app:SMALL").map { it.id })
    }
}
