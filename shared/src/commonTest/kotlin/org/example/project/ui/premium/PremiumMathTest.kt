package org.example.project.ui.premium

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.example.project.data.billing.BillingPeriod
import org.example.project.data.billing.BillingState
import org.example.project.data.billing.IntroPrice
import org.example.project.data.billing.PeriodUnit
import org.example.project.data.billing.SubscriptionPlan
import org.example.project.data.billing.SubscriptionProduct

class PremiumMathTest {

    private fun product(
        plan: SubscriptionPlan,
        micros: Long,
        period: BillingPeriod,
        currency: String = "PKR",
    ) = SubscriptionProduct(plan, "", micros, currency, period)

    private val weekly = product(SubscriptionPlan.Weekly, 900_000_000, BillingPeriod(1, PeriodUnit.Week))

    @Test
    fun savingsOverWeeklyPercent_comparesAgainstAYearOfWeekly() {
        // 900 × 52 = 46,800; 9,360 is 20% of that, so the saving is 80%.
        val yearly = product(SubscriptionPlan.Yearly, 9_360_000_000, BillingPeriod(1, PeriodUnit.Year))
        assertEquals(80, savingsOverWeeklyPercent(weekly, yearly))
    }

    @Test
    fun savingsOverWeeklyPercent_comparesAgainstAMonthOfWeekly() {
        // 900 × 52 / 12 = 3,900; 2,730 is 70% of that, so the saving is 30%.
        val monthly = product(SubscriptionPlan.Monthly, 2_730_000_000, BillingPeriod(1, PeriodUnit.Month))
        assertEquals(30, savingsOverWeeklyPercent(weekly, monthly))
    }

    @Test
    fun savingsOverWeeklyPercent_nullWhenPriceMissingOrCurrenciesDiffer() {
        val yearly = product(SubscriptionPlan.Yearly, 1_200_000_000, BillingPeriod(1, PeriodUnit.Year), "USD")
        assertNull(savingsOverWeeklyPercent(null, yearly))
        assertNull(savingsOverWeeklyPercent(weekly, null))
        assertNull(savingsOverWeeklyPercent(weekly, yearly))
    }

    @Test
    fun savingsOverWeeklyPercent_nullWhenThereIsNoSaving() {
        val yearly = product(SubscriptionPlan.Yearly, 50_000_000_000, BillingPeriod(1, PeriodUnit.Year))
        assertNull(savingsOverWeeklyPercent(weekly, yearly))
    }

    @Test
    fun savingsOverWeeklyPercent_nullForUnexpectedPeriods() {
        val twoWeeks = weekly.copy(billingPeriod = BillingPeriod(2, PeriodUnit.Week))
        val yearly = product(SubscriptionPlan.Yearly, 9_360_000_000, BillingPeriod(1, PeriodUnit.Year))
        assertNull(savingsOverWeeklyPercent(twoWeeks, yearly))
    }
}

class LaunchOfferMathTest {

    @Test
    fun launchOfferEndsAt_twoHoursAfterStart() {
        assertEquals(LaunchOfferDurationMillis, launchOfferEndsAt(startedAt = 0, now = 1_000))
        assertNull(launchOfferEndsAt(startedAt = 0, now = LaunchOfferDurationMillis))
    }

    @Test
    fun countdown_splitsAndRoundsUp() {
        assertEquals(Countdown(0, 56, 28), countdown((56 * 60 + 28) * 1000L))
        assertEquals(Countdown(1, 59, 59), countdown(LaunchOfferDurationMillis - 1_000))
        assertEquals(Countdown(0, 0, 1), countdown(1))
        assertEquals(Countdown(0, 0, 0), countdown(-5))
    }

    @Test
    fun formatPriceLike_keepsTheStoreFormat() {
        assertEquals("PKR 46,800.00", formatPriceLike("PKR 900.00", 46_800_000_000))
        assertEquals("Rs 46,800", formatPriceLike("Rs 900", 46_800_000_000))
        assertEquals("$259.48", formatPriceLike("$4.99", 259_480_000))
        assertEquals("46.800,00 €", formatPriceLike("900,00 €", 46_800_000_000))
        assertEquals("PKR 62,400", formatPriceLike("PKR 1,200", 62_400_000_000))
        assertNull(formatPriceLike("Free", 1))
    }

    private fun product(plan: SubscriptionPlan, micros: Long, period: BillingPeriod, currency: String = "PKR") =
        SubscriptionProduct(plan, "", micros, currency, period)

    private val monthly = product(SubscriptionPlan.Monthly, 820_000_000, BillingPeriod(1, PeriodUnit.Month))

    @Test
    fun offerDiscount_comparesTheOffersFirstChargeWithMainMonthly() {
        val plain = product(SubscriptionPlan.MonthlyOffer, 410_000_000, BillingPeriod(1, PeriodUnit.Month))
        assertEquals(50, offerDiscountPercent(monthly, plain))
        val intro = plain.copy(introPrice = IntroPrice("Rs 41", 41_000_000, BillingPeriod(3, PeriodUnit.Day)))
        assertEquals(95, offerDiscountPercent(monthly, intro))
        // Rounded down: 190.71 of 820 is 76.7% off, shown as 76.
        val rs190 = plain.copy(introPrice = IntroPrice("Rs 190.71", 190_710_000, BillingPeriod(3, PeriodUnit.Day)))
        assertEquals(76, offerDiscountPercent(monthly, rs190))
    }

    @Test
    fun offerDiscount_isNullWithoutARealSaving() {
        assertNull(offerDiscountPercent(monthly, monthly))
        assertNull(offerDiscountPercent(null, monthly))
        assertNull(offerDiscountPercent(monthly, product(SubscriptionPlan.MonthlyOffer, 1, BillingPeriod(1, PeriodUnit.Month), "USD")))
    }

    @Test
    fun introPrice_totalPeriodMultipliesCycles() {
        assertEquals(BillingPeriod(4, PeriodUnit.Week), IntroPrice("", 1, BillingPeriod(1, PeriodUnit.Week), cycles = 4).totalPeriod)
        assertEquals(BillingPeriod(3, PeriodUnit.Day), IntroPrice("", 1, BillingPeriod(3, PeriodUnit.Day)).totalPeriod)
    }

    @Test
    fun productFor_fallsBackToTheMainPlanUntilTheVariantIsInTheStore() {
        val state = BillingState(products = mapOf<SubscriptionPlan, SubscriptionProduct>(SubscriptionPlan.Monthly to monthly))
        assertEquals(monthly, state.productFor(SubscriptionPlan.MonthlyOffer))
        assertNull(state.productFor(SubscriptionPlan.WeeklyPro))
        assertEquals(SubscriptionPlan.Monthly, SubscriptionPlan.MonthlyOffer.basePlan)
    }

    private val weekly = SubscriptionProduct(SubscriptionPlan.Weekly, "Rs 300", 300_000_000, "PKR", BillingPeriod(1, PeriodUnit.Week))

    @Test
    fun trialOrIntroLine_onlyWhenTheStoreOffersOne() {
        assertNull(trialOrIntroLine(null))
        assertNull(trialOrIntroLine(weekly))
        assertEquals(
            "3-Day Free Trial. Then Rs 300/week will be charged.",
            trialOrIntroLine(weekly.copy(freeTrial = BillingPeriod(3, PeriodUnit.Day))),
        )
        assertEquals(
            "Only Rs 50 for 1 week. Then Rs 300/week will be charged.",
            trialOrIntroLine(weekly.copy(introPrice = IntroPrice("Rs 50", 50_000_000, BillingPeriod(1, PeriodUnit.Week)))),
        )
        assertEquals(
            "3-Day Free Trial. Then Rs 50 for 1 week, then Rs 300/week.",
            trialOrIntroLine(
                weekly.copy(
                    freeTrial = BillingPeriod(3, PeriodUnit.Day),
                    introPrice = IntroPrice("Rs 50", 50_000_000, BillingPeriod(1, PeriodUnit.Week)),
                ),
            ),
        )
    }

    @Test
    fun proOfferPriceLine_saysTheTrialOrIntroOrJustThePrice() {
        assertEquals("Rs 300/week", proOfferPriceLine(weekly))
        assertEquals(
            "3-Day Free Trial then Rs 300/week",
            proOfferPriceLine(weekly.copy(freeTrial = BillingPeriod(3, PeriodUnit.Day))),
        )
        assertEquals(
            "Pay Rs 50 for 3 days then Rs 300/week",
            proOfferPriceLine(weekly.copy(introPrice = IntroPrice("Rs 50", 50_000_000, BillingPeriod(3, PeriodUnit.Day)))),
        )
        assertEquals(
            "Pay Rs 50/week for 4 weeks then Rs 300/week",
            proOfferPriceLine(weekly.copy(introPrice = IntroPrice("Rs 50", 50_000_000, BillingPeriod(1, PeriodUnit.Week), cycles = 4))),
        )
    }
}
