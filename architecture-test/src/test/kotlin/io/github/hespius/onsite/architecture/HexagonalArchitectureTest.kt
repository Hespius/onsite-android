package io.github.hespius.onsite.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotBeEmpty
import org.junit.jupiter.api.Test

/** Guards the hexagon: the build fails if a dependency points the wrong way. */
class HexagonalArchitectureTest {
    private val base = "io.github.hespius.onsite"
    private val production = Konsist.scopeFromProduction()

    private fun module(path: String) = production.files.filter { it.path.replace('\\', '/').contains("/$path/src/main/") }

    @Test
    fun `the domain depends on no framework`() {
        module("domain").assertFalse { file ->
            file.imports.any { import ->
                listOf("android.", "androidx.", "dagger.", "javax.inject", "com.google.").any { import.name.startsWith(it) }
            }
        }
    }

    @Test
    fun `the domain never reaches into adapters or the app`() {
        module("domain").assertFalse { file ->
            file.imports.any { it.name.startsWith("$base.adapter.") || it.name.startsWith("$base.ui.") || it.name.startsWith("$base.di.") }
        }
    }

    @Test
    fun `adapters do not depend on each other`() {
        listOf("persistence", "location", "widget", "notification", "plan").forEach { adapter ->
            module("adapter/$adapter").assertFalse { file ->
                file.imports.any { it.name.startsWith("$base.adapter.") && !it.name.startsWith("$base.adapter.$adapter.") }
            }
        }
    }

    @Test
    fun `adapters talk to the domain only through its ports and models`() {
        listOf("persistence", "location", "widget", "notification", "plan").forEach { adapter ->
            module("adapter/$adapter").assertFalse { file ->
                file.imports.any { it.name.startsWith("$base.domain.usecase.") || it.name.startsWith("$base.domain.service.") }
            }
        }
    }

    @Test
    fun `the UI reaches the domain through input ports only`() {
        production.files
            .filter { it.packagee?.name?.startsWith("$base.ui") == true }
            .assertFalse { file ->
                file.imports.any {
                    it.name.startsWith("$base.domain.usecase.") ||
                        it.name.startsWith("$base.domain.service.") ||
                        it.name.startsWith("$base.domain.port.output.") ||
                        it.name.startsWith("$base.adapter.persistence.")
                }
            }
    }

    @Test
    fun `the UI imports only allowlisted adapter classes and the GoalSchedule policy`() {
        val allowedAdapter = setOf("$base.adapter.location.DeviceLocation", "$base.adapter.location.LocationPermissions")
        val allowedPolicy = setOf("$base.domain.policy.GoalSchedule")
        production.files
            .filter { it.packagee?.name?.startsWith("$base.ui") == true }
            .assertFalse { file ->
                file.imports.any {
                    (it.name.startsWith("$base.adapter.") && it.name !in allowedAdapter) ||
                        (it.name.startsWith("$base.domain.policy.") && it.name !in allowedPolicy)
                }
            }
    }

    @Test
    fun `every output port has an adapter`() {
        val ports =
            production.interfaces().filter { it.resideInPackage("$base.domain.port.output..") }.map { it.name }
        val implemented =
            production
                .classes()
                .filter { it.resideInPackage("$base.adapter..") }
                .flatMap { cls -> cls.parents().map { it.name } }
                .toSet()
        ports.shouldNotBeEmpty()
        implemented.shouldContainAll(ports)
    }
}
