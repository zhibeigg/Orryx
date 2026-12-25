package org.gitee.orryx.core.reload

import io.mockk.every
import io.mockk.mockk
import org.gitee.orryx.core.job.IJob
import org.gitee.orryx.core.skill.ISkill
import org.gitee.orryx.module.experience.IExperience
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RuntimeReloadTest {
    @Test
    fun registrationFailureLeavesOldVersionActive() {
        val closed = mutableListOf<String>()
        val versions = PublishedVersion<Int, String>(0) { closed.add(it) }
        versions.replace(1) { it += "old" }
        assertThrows(IllegalStateException::class.java) {
            versions.replace(2) {
                assertEquals(1, versions.current)
                it += "new1"
                it += "new2"
                error("registration failed")
            }
        }
        assertEquals(1, versions.current)
        assertEquals(listOf("new2", "new1"), closed)
        versions.replace(3) { it += "next" }
        assertEquals(3, versions.current)
        assertEquals(listOf("new2", "new1", "old"), closed)
    }

    @Test
    fun jobReferencesCheckedAgainstSameVersion() {
        val job = mockk<IJob>()
        every { job.key } returns "example"
        every { job.experience } returns "default"
        every { job.skills } returns listOf("a")
        val jobs = mapOf("example" to job)
        val xp = mapOf("default" to mockk<IExperience>())
        val skills = mapOf("a" to mockk<ISkill>())
        assertThrows(IllegalArgumentException::class.java) { RuntimeCatalog(jobs = jobs).validate() }
        assertThrows(IllegalArgumentException::class.java) { RuntimeCatalog(jobs = jobs, experiences = xp).validate() }
        RuntimeCatalog(skills, jobs, xp).validate()
    }

    @Test
    fun stagingDoesNotMutateTheLiveConfiguration() {
        var live = "old"
        var candidate = "new"
        val batch = ConfigUpdates()
        batch.stage(live, candidate) { live = it }
        candidate = "later"
        assertEquals("old", live)
        batch.apply()
        assertEquals("new", live)
        assertNotEquals(candidate, live)
    }

    @Test
    fun failedCallbackRestoresAllChangedConfigsInReverseOrder() {
        val batch = ConfigUpdates()
        val targets = mutableListOf("1", "2", "3")
        val writes = mutableListOf<Int>()
        targets.forEachIndexed { i, old ->
            batch.stage(old, "new") {
                targets[i] = it
                writes += i
                if (i == 1 && it == "new") error("callback")
            }
        }
        assertThrows(IllegalStateException::class.java) { batch.apply() }
        assertEquals(listOf("1", "2", "3"), targets)
        assertEquals(listOf(0, 1, 1, 0), writes)
    }

    @Test
    fun brokenDefinitionOnlySkippedDuringStartup() {
        val warnings = mutableListOf<String>()
        val startup = DefinitionLoader { warnings.add(it) }
        assertNull(startup.read<String>("bad.yml") { error("bad type") })
        assertEquals("ready", startup.read("good.yml") { "ready" })
        assertTrue(warnings.single().contains("bad.yml"))
        val failure = assertThrows(IllegalArgumentException::class.java) {
            DefinitionLoader().read<String>("bad.yml") { error("bad type") }
        }
        assertEquals(warnings.single(), failure.message)
    }
}
