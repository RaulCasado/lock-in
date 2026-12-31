package com.raul.lockin.a11y.rules

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.rules.FallbackMode
import com.raul.lockin.core.model.rules.SurfaceType
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RuleParserTest {

    @Test
    fun `seed rules include instagram youtube and stories`() {
        val rules = parseSurfaceRules(
            """
            {"version":1,"rules":[
              {"packageName":"com.instagram.android","fallback":"SURFACES","surfaces":[
                {"type":"REELS","requires":[{"id":"clips_viewer_view_pager","minHeightRatio":0.6}],
                 "anyOf":[{"id":"clips_single_media_component","minHeightRatio":0.6}],
                 "excludes":["direct_inbox_action_bar"]}
              ]},
              {"packageName":"com.google.android.youtube","surfaces":[{"type":"SHORTS","anyOf":[{"id":"reel_watch_player","minHeightRatio":0.6}]}]},
              {"packageName":"com.example","surfaces":[{"type":"STORIES","requires":[{"id":"VideoTab","minHeightRatio":0.8}]}]}
            ]}
            """.trimIndent(),
        )

        assertThat(rules).hasSize(3)
        assertThat(rules[0].version).isEqualTo(1)
        assertThat(rules[0].surfaces.single().type).isEqualTo(SurfaceType.REELS)
        assertThat(rules[0].fallback).isEqualTo(FallbackMode.SURFACES)
        assertThat(rules[1].surfaces.single().type).isEqualTo(SurfaceType.SHORTS)
        assertThat(rules[2].surfaces.single().type).isEqualTo(SurfaceType.STORIES)
    }

    @Test
    fun `unknown surface types are ignored`() {
        val rules = parseSurfaceRules(
            """{"version":1,"rules":[{"packageName":"com.example","surfaces":[{"type":"UNKNOWN"}]}]}""",
        )

        assertThat(rules.single().surfaces).isEmpty()
    }

    @Test
    fun `real asset rules are read and not empty`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rules = AssetRuleRepository(context).all()

        assertThat(rules).isNotEmpty()
        assertThat(rules.map { it.packageName }).containsAtLeast("com.instagram.android", "com.google.android.youtube")
    }
}
