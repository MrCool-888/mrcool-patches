package com.openbubbles.wear.patch

import org.junit.Assert.*
import org.junit.Test

class RcsNumbersTest {
    private val me = "+12025550123"
    private val peer = "+12025550124"

    @Test fun identifiesEitherPositionWithoutChangingAddresses() {
        for (pair in listOf(listOf(me, peer), listOf(peer, me), listOf(peer, "tel:(202) 555-0123"))) {
            assertEquals(listOf(peer), RcsNumbers.visible(pair, me))
            assertEquals(2, pair.size)
        }
    }

    @Test fun preservesAmbiguousChatsAndGroups() {
        for (people in listOf(listOf(peer), listOf(peer, "business", "+12025550125"),
                listOf(peer, "+12025550125"), listOf(me, me), listOf(me, "business"))) {
            assertSame(people, RcsNumbers.visible(people, me))
        }
        val unknown = listOf(peer, me)
        assertSame(unknown, RcsNumbers.visible(unknown, null))
        assertSame(unknown, RcsNumbers.visible(unknown, "+442025550123"))
    }

    @Test fun removesOnlySelfFromGroupsAndKeepsOrderAndOtherAddresses() {
        assertEquals(listOf(peer, "+12025550125"),
                RcsNumbers.visible(listOf(me, peer, "+12025550125"), me))
        val group = mutableListOf("+12025550124", "business", "tel:(202) 555-0123", "+12025550125")
        val original = group.toList()

        assertEquals(listOf("+12025550124", "business", "+12025550125"),
                RcsNumbers.visible(group, "tel:+1 (202) 555-0123"))
        assertEquals(original, group)
    }

    @Test fun leavesGroupsAloneWhenSelfIsMissingOrAmbiguous() {
        for (people in listOf(
                listOf(peer, "business", "+12025550125"),
                listOf(me, "tel:(202) 555-0123", peer))) {
            assertSame(people, RcsNumbers.visible(people, me))
        }
    }

    @Test fun rejectsNonPhoneAddressesAndDialCommands() {
        for (value in listOf(null, "", "911", "*111#", "+12025550123;45", "contact@example.org",
                "tel:+12025550123?foo", "1234567890123456")) assertNull(RcsNumbers.phone(value))
        assertEquals(me, RcsNumbers.phone("tel:+1 (202) 555-0123"))
    }
}
