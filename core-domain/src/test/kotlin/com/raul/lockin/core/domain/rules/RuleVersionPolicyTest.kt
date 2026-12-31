package com.raul.lockin.core.domain.rules

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.SurfaceRule
import org.junit.Test

class RuleVersionPolicyTest {

    @Test
    fun `matching version is usable`() {
        val rules = AppSurfaceRules(
            packageName = "com.example",
            verifiedVersionCode = 123,
            surfaces = listOf(SurfaceRule(type = com.raul.lockin.core.model.rules.SurfaceType.REELS, requires = emptyList())),
        )

        assertThat(RuleVersionPolicy.isUsable(rules, 123)).isTrue()
    }

    @Test
    fun `different version degrades detection`() {
        val rules = AppSurfaceRules(packageName = "com.example", verifiedVersionCode = 123)

        assertThat(RuleVersionPolicy.isUsable(rules, 124)).isFalse()
        assertThat(RuleVersionPolicy.isUsable(rules, null)).isFalse()
    }

    @Test
    fun `unversioned rules stay available for development`() {
        val rules = AppSurfaceRules(packageName = "com.example", verifiedVersionCode = null)

        assertThat(RuleVersionPolicy.isUsable(rules, 999)).isTrue()
    }
}
