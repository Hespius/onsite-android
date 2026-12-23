package io.github.hespius.onsite.domain.model

import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PlanTest {
    @Test
    fun `the standard plan includes no pro feature`() {
        ProFeature.entries.shouldNotBeEmpty()
        ProFeature.entries.filter { Plan.STANDARD.includes(it) } shouldBe emptyList()
    }

    @Test
    fun `the pro plan includes every pro feature`() {
        ProFeature.entries.filterNot { Plan.PRO.includes(it) } shouldBe emptyList()
    }
}
