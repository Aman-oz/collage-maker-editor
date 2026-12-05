package org.example.project.ui.premium

import org.example.project.ui.premium.PremiumPlan.Monthly
import org.example.project.ui.premium.PremiumPlan.Weekly
import org.example.project.ui.premium.PremiumPlan.Yearly
import kotlin.test.Test
import kotlin.test.assertEquals

class PremiumPlanVisibilityTest {

    @Test
    fun anyCombinationInTheGivenOrder() {
        assertEquals(listOf(Weekly, Monthly), PremiumPlan.visible("weekly,monthly", null))
        assertEquals(listOf(Weekly, Yearly), PremiumPlan.visible("weekly,yearly", null))
        assertEquals(listOf(Yearly, Monthly), PremiumPlan.visible(" Yearly , MONTHLY ", null))
        assertEquals(listOf(Weekly, Monthly, Yearly), PremiumPlan.visible("weekly,monthly,yearly", null))
        assertEquals(listOf(Yearly), PremiumPlan.visible("yearly", null))
    }

    @Test
    fun missingOrUnusableValuesShowTheDefault() {
        listOf(null, "", "  ", "lifetime", ",,").forEach { raw ->
            assertEquals(listOf(Monthly, Yearly), PremiumPlan.visible(raw, null), "raw = '$raw'")
        }
    }

    @Test
    fun unknownNamesAndDuplicatesAreDropped() {
        assertEquals(listOf(Weekly, Yearly), PremiumPlan.visible("weekly,lifetime,weekly,yearly", null))
    }

    @Test
    fun theSubscribedPlanIsAlwaysListed() {
        assertEquals(listOf(Monthly, Yearly, Weekly), PremiumPlan.visible("monthly,yearly", Weekly))
        assertEquals(listOf(Weekly, Yearly), PremiumPlan.visible("weekly,yearly", Yearly))
    }
}
