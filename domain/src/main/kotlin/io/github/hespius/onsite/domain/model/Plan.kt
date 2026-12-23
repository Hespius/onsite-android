package io.github.hespius.onsite.domain.model

/** Which set of features the user has. */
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
    MONTHLY_REPORT,
}
