package com.applicationtv.iptv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uParserTest {

    private val sample = """
        ﻿#EXTM3U url-tvg="http://example.com/epg.xml"
        #EXTINF:-1 tvg-id="tf1.fr" tvg-name="TF1 HD" tvg-logo="http://logo/tf1.png" group-title="FRANCE | TNT",TF1 HD
        http://example.com/live/user/pass/101.ts
        #EXTINF:-1 tvg-id="" tvg-name="France 2" tvg-logo="" group-title="FRANCE | TNT",France 2
        #EXTVLCOPT:http-user-agent=VLC
        http://example.com/live/user/pass/102.ts

        #EXTINF:-1 tvg-chno="7" group-title="Sport, Foot",beIN, Sports 1
        http://other.tv/stream/bein1.m3u8
        #EXTINF:-1,Chaîne sans dossier
        http://other.tv/nogroup
        #EXTINF:-1 tvg-logo="http://logo/film.jpg" group-title="FILMS | Action",Mad Max: Fury Road (2015)
        http://example.com/movie/user/pass/5001.mkv
        #EXTINF:-1 group-title="Films FR",Le Grand Bleu
        http://cdn.example.org/films/le-grand-bleu.mp4?token=abc
        #EXTINF:-1 tvg-logo="http://logo/bb.jpg" group-title="SERIES | Drame",Breaking Bad S01 E01
        http://example.com/series/user/pass/9001.mkv
        #EXTINF:-1 group-title="SERIES | Drame",Breaking Bad S01 E02
        http://example.com/series/user/pass/9002.mkv
        #EXTINF:-1 group-title="SERIES | Drame",Breaking Bad S02E01 - Seven Thirty-Seven
        http://example.com/series/user/pass/9010.mkv
        #EXTINF:-1 group-title="Séries FR",Lupin - Saison 1 Épisode 3
        http://cdn.example.org/series/lupin-1-3.mp4
        #EXTINF:-1 tvg-name="Sans virgule"
        #EXTGRP:Divers
        http://example.com/live/user/pass/300.ts
    """.trimIndent()

    private val playlist = M3uParser.parse(sample)

    @Test
    fun countsEachType() {
        assertEquals(5, playlist.count(ContentType.LIVE))
        assertEquals(2, playlist.count(ContentType.MOVIE))
        assertEquals(2, playlist.count(ContentType.SERIES))
    }

    @Test
    fun liveChannelsKeepNameLogoAndFolder() {
        val live = playlist.items.getValue(ContentType.LIVE)
        val tf1 = live[0]
        assertEquals("TF1 HD", tf1.name)
        assertEquals("http://logo/tf1.png", tf1.image)
        assertEquals("http://example.com/live/user/pass/101.ts", tf1.url)
        assertNull(live[1].image)

        val folders = playlist.categories.getValue(ContentType.LIVE).map { it.name }
        assertEquals(listOf("FRANCE | TNT", "Sport, Foot", M3uParser.NO_GROUP, "Divers"), folders)
        val tnt = playlist.categories.getValue(ContentType.LIVE)[0]
        assertEquals(2, live.count { it.categoryId == tnt.id })
    }

    @Test
    fun commaInsideQuotesIsNotTheNameSeparator() {
        val bein = playlist.items.getValue(ContentType.LIVE)[2]
        assertEquals("beIN, Sports 1", bein.name)
        assertEquals(7, bein.num)
    }

    @Test
    fun entryWithoutCommaUsesTvgNameAndExtGrp() {
        val last = playlist.items.getValue(ContentType.LIVE).last()
        assertEquals("Sans virgule", last.name)
        val divers = playlist.categories.getValue(ContentType.LIVE).first { it.name == "Divers" }
        assertEquals(divers.id, last.categoryId)
    }

    @Test
    fun moviesAreDetected() {
        val movies = playlist.items.getValue(ContentType.MOVIE)
        assertEquals(listOf("Mad Max: Fury Road (2015)", "Le Grand Bleu"), movies.map { it.name })
        assertEquals("mkv", movies[0].extension)
        assertEquals("mp4", movies[1].extension)
        assertEquals(
            listOf("FILMS | Action", "Films FR"),
            playlist.categories.getValue(ContentType.MOVIE).map { it.name },
        )
    }

    @Test
    fun episodesAreGroupedIntoSeriesAndSeasons() {
        val seriesList = playlist.items.getValue(ContentType.SERIES)
        val breakingBad = seriesList.first { it.name == "Breaking Bad" }
        assertEquals("http://logo/bb.jpg", breakingBad.image)
        val details = playlist.series.getValue(breakingBad.id)
        assertEquals(listOf(1, 2), details.seasons)
        assertEquals(3, details.episodes.size)
        assertEquals(listOf(1 to 1, 1 to 2, 2 to 1), details.episodes.map { it.season to it.number })
        assertEquals("Seven Thirty-Seven", details.episodes[2].title)
        assertEquals("Épisode 1", details.episodes[0].title)
        assertEquals("http://example.com/series/user/pass/9010.mkv", details.episodes[2].url)

        val lupin = seriesList.first { it.name == "Lupin" }
        val lupinEpisode = playlist.series.getValue(lupin.id).episodes.single()
        assertEquals(1, lupinEpisode.season)
        assertEquals(3, lupinEpisode.number)
    }

    @Test
    fun idsAreStableBetweenLoads() {
        val again = M3uParser.parse(sample)
        assertEquals(
            playlist.items.getValue(ContentType.LIVE).map { it.id },
            again.items.getValue(ContentType.LIVE).map { it.id },
        )
        val ids = playlist.items.values.flatten().map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun classifyUsesPathThenExtension() {
        assertEquals(ContentType.LIVE, M3uParser.classify("http://a/live/u/p/1.m3u8", "x"))
        assertEquals(ContentType.MOVIE, M3uParser.classify("http://a/movie/u/p/1.mp4", "x S01E01"))
        assertEquals(ContentType.SERIES, M3uParser.classify("http://a/series/u/p/1.mkv", "x"))
        assertEquals(ContentType.SERIES, M3uParser.classify("http://a/b/c.mkv", "Show s2e10"))
        assertEquals(ContentType.MOVIE, M3uParser.classify("http://a/b/c.avi?x=1", "Film"))
        assertEquals(ContentType.LIVE, M3uParser.classify("http://a/b/c.ts", "Show S01E01"))
        assertEquals(ContentType.LIVE, M3uParser.classify("rtmp://a/b", "Chaîne"))
    }

    @Test
    fun emptyOrInvalidContentGivesEmptyPlaylist() {
        assertTrue(M3uParser.parse("").isEmpty)
        assertTrue(M3uParser.parse("<html><body>Erreur</body></html>").isEmpty)
    }
}
