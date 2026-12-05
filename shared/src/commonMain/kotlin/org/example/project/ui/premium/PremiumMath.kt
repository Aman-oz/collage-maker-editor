package org.example.project.ui.premium

import kotlin.math.roundToInt
import org.example.project.data.billing.BillingPeriod
import org.example.project.data.billing.IntroPrice
import org.example.project.data.billing.PeriodUnit
import org.example.project.data.billing.SubscriptionProduct
import org.example.project.i18n.tr

/**
 * How much cheaper [longer] (a one-month or one-year plan) is than the same time on [weekly], as a
 * whole percentage — the "SAVE 30%" on the Monthly plan, and the launch offer's yearly discount.
 * It is worked out from the store's own prices rather than hard-coded, so the badge can never
 * promise a discount the store isn't giving. Returns null when either price is missing, the
 * currencies differ, either period isn't one of those, or there is no saving.
 */
internal fun savingsOverWeeklyPercent(weekly: SubscriptionProduct?, longer: SubscriptionProduct?): Int? {
    if (weekly == null || longer == null) return null
    if (weekly.currencyCode != longer.currencyCode) return null
    if (weekly.billingPeriod != BillingPeriod(1, PeriodUnit.Week)) return null
    val weeks = when (longer.billingPeriod) {
        BillingPeriod(1, PeriodUnit.Month) -> WeeksPerYear / 12.0
        BillingPeriod(1, PeriodUnit.Year) -> WeeksPerYear.toDouble()
        else -> return null
    }
    val weeklyOverPeriod = weekly.priceMicros.toDouble() * weeks
    if (weeklyOverPeriod <= 0.0) return null
    val percent = ((1.0 - longer.priceMicros / weeklyOverPeriod) * 100).roundToInt()
    return percent.takeIf { it > 0 }
}

private const val WeeksPerYear = 52

/**
 * The launch offer's "95% OFF": how much less [offer]'s first charge (its intro price, or its
 * recurring price when it has none) is than [regular]'s recurring price — the main paywall's
 * Monthly. Rounded down, so it never promises more than the store gives. Null when either price is
 * missing, the currencies differ, or there is no saving.
 */
internal fun offerDiscountPercent(regular: SubscriptionProduct?, offer: SubscriptionProduct?): Int? {
    if (regular == null || offer == null) return null
    if (regular.currencyCode != offer.currencyCode || regular.priceMicros <= 0) return null
    val percent = ((1.0 - offer.firstPriceMicros.toDouble() / regular.priceMicros) * 100).toInt()
    return percent.takeIf { it in 1..99 }
}

/**
 * The offer line for [product], in the app's language: "Only Rs 190 for 3 days" for a one-off intro
 * price, "Only Rs 50/week for 4 weeks" for a repeating one, "Only Rs 820 per month" without one.
 */
internal fun offerPriceLine(product: SubscriptionProduct): String {
    val intro = product.introPrice
    return when {
        intro == null && product.billingPeriod == BillingPeriod(1, PeriodUnit.Month) ->
            tr("Only {0} per month", product.formattedPrice)
        intro == null -> "${product.formattedPrice}/${product.billingPeriod.localizedUnitLabel()}"
        intro.cycles <= 1 -> tr("Only {0} for {1}", intro.formattedPrice, intro.totalPeriod.localizedDurationLabel())
        else -> tr(
            "Only {0}/{1} for {2}",
            intro.formattedPrice,
            intro.period.localizedUnitLabel(),
            intro.totalPeriod.localizedDurationLabel(),
        )
    }
}

/** A length of time in the app's language, always with its number: "1 day", "3 days". */
internal fun BillingPeriod.localizedDurationLabel(): String = if (count == 1) {
    when (unit) {
        PeriodUnit.Day -> tr("1 day")
        PeriodUnit.Week -> tr("1 week")
        PeriodUnit.Month -> tr("1 month")
        PeriodUnit.Year -> tr("1 year")
    }
} else {
    localizedUnitLabel()
}

/** How long the launch-flow limited-time offer stays available after it is first shown. */
internal const val LaunchOfferDurationMillis = 2 * 60 * 60 * 1000L

/** When an offer first shown at [startedAt] runs out, or null if it already has at [now]. */
internal fun launchOfferEndsAt(startedAt: Long, now: Long): Long? =
    (startedAt + LaunchOfferDurationMillis).takeIf { now < it }

/** Hours, minutes and seconds left, for the offer's countdown boxes. */
internal data class Countdown(val hours: Int, val minutes: Int, val seconds: Int)

internal fun countdown(remainingMillis: Long): Countdown {
    // Rounded up, so the last second reads 00:00:01 rather than already showing zero.
    val totalSeconds = ((remainingMillis.coerceAtLeast(0) + 999) / 1000).toInt()
    return Countdown(totalSeconds / 3600, totalSeconds / 60 % 60, totalSeconds % 60)
}

/**
 * Formats [micros] the way the store formatted [template] ("PKR 900.00", "€4,99", "Rs 1,200"): same
 * currency text, decimal separator and digit count. There is no shared currency formatter on every
 * platform, and the store only formats its own prices, so a derived price such as "a year of the
 * weekly plan" borrows the look of one. Grouping is always in threes. Null if [template] has no number.
 */
internal fun formatPriceLike(template: String, micros: Long): String? {
    val match = PriceNumber.find(template) ?: return null
    val number = match.value
    // A final '.' or ',' followed by one or two digits is the decimal separator; any other is grouping.
    val lastSeparator = number.indexOfLast { it == '.' || it == ',' }
    val decimals = (number.length - lastSeparator - 1).takeIf { lastSeparator >= 0 && it in 1..2 } ?: 0
    val decimalSeparator = if (decimals > 0) number[lastSeparator] else null
    val integerPart = if (decimals > 0) number.substring(0, lastSeparator) else number
    val groupSeparator = integerPart.firstOrNull { !it.isDigit() } ?: if (decimalSeparator == ',') '.' else ','

    var scale = 1L
    repeat(decimals) { scale *= 10 }
    val units = (micros * scale + 500_000) / 1_000_000
    val whole = (units / scale).toString().reversed().chunked(3).joinToString(groupSeparator.toString()).reversed()
    val formatted = if (decimalSeparator == null) {
        whole
    } else {
        whole + decimalSeparator + (units % scale).toString().padStart(decimals, '0')
    }
    return template.replaceRange(match.range, formatted)
}

private val PriceNumber = Regex("""\d(?:[\d.,\u00A0\u202F ]*\d)?""")

/**
 * [BillingPeriod.unitLabel] in the app's language: "week" for one unit, "3 months" for several —
 * what follows "every" in a plan's renewal line.
 */
internal fun BillingPeriod.localizedUnitLabel(): String = when (unit) {
    PeriodUnit.Day -> if (count == 1) tr("day") else tr("{0} days", count)
    PeriodUnit.Week -> if (count == 1) tr("week") else tr("{0} weeks", count)
    PeriodUnit.Month -> if (count == 1) tr("month") else tr("{0} months", count)
    PeriodUnit.Year -> if (count == 1) tr("year") else tr("{0} years", count)
}

/** [BillingPeriod.trialLabel] in the app's language: "3-Day Free Trial". */
internal fun BillingPeriod.localizedTrialLabel(): String = when (unit) {
    PeriodUnit.Day -> tr("{0}-Day Free Trial", count)
    PeriodUnit.Week -> tr("{0}-Week Free Trial", count)
    PeriodUnit.Month -> tr("{0}-Month Free Trial", count)
    PeriodUnit.Year -> tr("{0}-Year Free Trial", count)
}

/** An intro price as charged: "Rs 190" once, or "Rs 50/week" when it repeats. */
internal fun introCharge(intro: IntroPrice): String =
    if (intro.cycles <= 1) intro.formattedPrice else "${intro.formattedPrice}/${intro.period.localizedUnitLabel()}"

/**
 * The line a paywall shows above its button for [product]'s free trial or intro price, in the app's
 * language: "3-Day Free Trial. Then Rs 300/week will be charged." or "Only Rs 50 for 1 week. Then
 * Rs 300/week will be charged." Null when the store offers this user neither (or [product] hasn't
 * loaded), so the paywall shows nothing there. The store only reports an offer the user is still
 * eligible for, so a used trial is never promised again.
 */
internal fun trialOrIntroLine(product: SubscriptionProduct?): String? {
    if (product == null) return null
    val unit = product.billingPeriod.localizedUnitLabel()
    val price = product.formattedPrice
    val trial = product.freeTrial
    val intro = product.introPrice
    return when {
        // A trial followed by an intro price (Play allows both) says both steps.
        trial != null && intro != null -> trial.localizedTrialLabel() + ". " +
            tr("Then {0} for {1}, then {2}/{3}.", introCharge(intro), intro.totalPeriod.localizedDurationLabel(), price, unit)
        trial != null -> trial.localizedTrialLabel() + ". " + tr("Then {0}/{1} will be charged.", price, unit)
        intro != null -> offerPriceLine(product) + ". " + tr("Then {0}/{1} will be charged.", price, unit)
        else -> null
    }
}

/**
 * The Pro offer screen's price line for [product], in the app's language:
 * - free trial: "3-Day Free Trial then Rs 300/week";
 * - intro price: "Pay Rs 50 for 3 days then Rs 300/week" ("Pay Rs 50/week for 4 weeks…" when it repeats);
 * - neither: "Rs 300/week".
 * A trial followed by an intro price (Play allows both) names both steps. The store only reports
 * offers the user is still eligible for, so a used trial is never promised again.
 */
internal fun proOfferPriceLine(product: SubscriptionProduct): String {
    val price = "${product.formattedPrice}/${product.billingPeriod.localizedUnitLabel()}"
    val trial = product.freeTrial
    val intro = product.introPrice
    return when {
        trial != null && intro != null -> trial.localizedTrialLabel() + ". " + tr(
            "Then {0} for {1}, then {2}/{3}.",
            introCharge(intro),
            intro.totalPeriod.localizedDurationLabel(),
            product.formattedPrice,
            product.billingPeriod.localizedUnitLabel(),
        )
        trial != null -> tr("{0} then {1}", trial.localizedTrialLabel(), price)
        intro != null -> tr("Pay {0} for {1} then {2}", introCharge(intro), intro.totalPeriod.localizedDurationLabel(), price)
        else -> price
    }
}
