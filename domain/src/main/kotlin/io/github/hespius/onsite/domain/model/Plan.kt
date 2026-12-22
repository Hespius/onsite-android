package io.github.hespius.onsite.domain.model

/** The edition of the app the user has: the standard one or the paid pro one. */
enum class Plan {
    STANDARD,
    PRO,
    ;

    /** Standard includes no [ProFeature]; pro includes every one, including those added later. */
    fun includes(feature: ProFeature): Boolean =
        when (this) {
            STANDARD -> false
            PRO -> true
        }
}

/** A feature that belongs to the pro plan. */
enum class ProFeature {
    MONTH_WIDGET,
    COMPANY_COLOR,
}
