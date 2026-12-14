package com.maxrave.kotlinytmusicscraper.models.response

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AccountSwitcherEndpointResponseTest {
    private val json = Json { explicitNulls = false }

    private fun parse(data: String, code: String = "SUCCESS") =
        json.decodeFromString<AccountSwitcherEndpointResponse>("""{"code":"$code","data":$data}""").toListAccountInfo()

    private fun section(vararg groups: String): String {
        val contents = groups.joinToString(",") { """{"accountItemSectionRenderer":{"contents":[$it]}}""" }
        return """{"accountSectionListRenderer":{"contents":[$contents]}}"""
    }

    private val first = """{"accountItem":{"accountName":{"simpleText":"First"}}}"""
    private val second = """{"accountItem":{"accountName":{"simpleText":"Second"},"isSelected":false}}"""
    private val disabled = """{"accountItem":{"accountName":{"simpleText":"Unavailable"},"isSelected":true,"isDisabled":true}}"""

    @Test
    fun selectedChannelInLaterGroupKeepsItsOwnAccountIndexAndPage() {
        val selected =
            """
            {"accountItem":{
                "accountName":{"simpleText":"Selected"},
                "channelHandle":{"simpleText":"@selected"},
                "isSelected":true,
                "serviceEndpoint":{"selectActiveIdentityEndpoint":{"supportedTokens":[
                    {"accountSigninToken":{"signinUrl":"/signin?authuser=2"}},
                    {"pageIdToken":{"pageId":"selected-page"}}
                ]}}
            }}
            """.trimIndent()
        val sections = listOf(section("$disabled,$first"), section(second, selected)).joinToString(",")
        val accounts = parse("""{"contents":[$sections]}""")
        assertEquals(listOf("Selected", "First", "Second"), accounts.map { it.name })
        assertEquals("@selected", accounts.first().email)
        assertEquals(2, accounts.first().authUser)
        assertEquals("selected-page", accounts.first().pageId)
    }

    @Test
    fun menuFallbackPreservesUnselectedOrderAndRejectsInvalidResults() {
        val menu = """{"multiPageMenuRenderer":{"sections":[null,${section("$first,$second")}]}}"""
        val data = """{"actions":[{"getMultiPageMenuAction":{"menu":$menu}}]}"""
        assertEquals(listOf("First", "Second"), parse(data).map { it.name })
        assertTrue(parse(data, code = "ERROR").isEmpty())
        assertTrue(parse("""{"contents":[${section(disabled)}]}""").isEmpty())
    }
}
