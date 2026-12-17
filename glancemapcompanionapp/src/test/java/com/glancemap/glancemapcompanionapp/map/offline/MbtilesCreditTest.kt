package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MbtilesCreditTest {
    @Test
    fun keepsTextAndWebLinks() {
        assertEquals(
            "&copy; <a href=\"https://example.invalid/copyright?a=1&amp;b=2\">Map makers</a> &amp; friends",
            mbtilesCredit(
                "&copy; <a target='_blank' href='https://example.invalid/copyright?a=1&amp;b=2'>" +
                    "<b>Map makers</b></a> & friends",
            ),
        )
    }

    @Test
    fun unsafeLinksBecomeText() {
        listOf("javascript:alert(1)", "file:///sdcard/a", "intent://x", "&#106;avascript:alert(1)", "").forEach {
            assertEquals(it, "Maker", mbtilesCredit("<a href=\"$it\">Maker</a>"))
        }
    }

    @Test
    fun dropsOtherMarkup() {
        assertEquals("One Two", mbtilesCredit("<p>One</p><img src=\"https://example.invalid/track.png\"><br>Two"))
        assertEquals("Maker", mbtilesCredit("Maker<script>alert('<b>x</b>')</script><!-- note -->"))
        assertEquals("a &lt; b", mbtilesCredit("a < b"))
    }

    @Test
    fun brokenLinksStayClosed() {
        assertEquals("<a href=\"http://a.invalid\">A</a>", mbtilesCredit("<a href=http://a.invalid>A"))
        assertEquals(
            "<a href=\"http://a.invalid\">A</a><a href=\"http://b.invalid\">B</a>",
            mbtilesCredit("<a href=http://a.invalid>A<a href=http://b.invalid>B</a></a>"),
        )
    }

    @Test
    fun emptyCreditsAreNotShown() {
        assertNull(mbtilesCredit(null))
        assertNull(mbtilesCredit("  "))
        assertNull(mbtilesCredit("<a href=\"https://example.invalid\"> </a>"))
    }
}
