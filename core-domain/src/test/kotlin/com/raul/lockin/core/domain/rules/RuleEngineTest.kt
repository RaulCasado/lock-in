package com.raul.lockin.core.domain.rules

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.FallbackMode
import com.raul.lockin.core.model.rules.NodeBounds
import com.raul.lockin.core.model.rules.NodeSnapshot
import com.raul.lockin.core.model.rules.NodeSpec
import com.raul.lockin.core.model.rules.SurfaceRule
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.model.rules.WindowBounds
import org.junit.Test

class RuleEngineTest {

    private val engine = RuleEngine()
    private val window = WindowBounds(1080, 2400)

    @Test
    fun `instagram reels matches pager plus media component`() {
        val detection = engine.detect(instagram(), window, instagramReels())

        assertThat(detection!!.type).isEqualTo(SurfaceType.REELS)
    }

    @Test
    fun `reels matches selected clips tab`() {
        val detection = engine.detect(
            instagram(),
            window,
            nodes("clips_viewer_view_pager" to 1800, "clips_tab" to 120, selected = setOf("clips_tab")),
        )

        assertThat(detection!!.type).isEqualTo(SurfaceType.REELS)
    }

    @Test
    fun `reels legacy signal is accepted`() {
        val detection = engine.detect(
            instagram(),
            window,
            nodes(
                "clips_viewer_view_pager" to 1800,
                "root_clips_layout" to 1800,
            ),
        )

        assertThat(detection!!.type).isEqualTo(SurfaceType.REELS)
    }

    @Test
    fun `dm exclusion wins over reels signals`() {
        val nodes = instagramReels() + nodes("direct_inbox_action_bar" to 100)
        assertThat(engine.detect(instagram(), window, nodes)).isNull()
    }

    @Test
    fun `instagram stories needs full screen viewer`() {
        val detection = engine.detect(
            instagram(),
            window,
            nodes("reel_viewer_root" to 2200),
        )
        assertThat(detection!!.type).isEqualTo(SurfaceType.STORIES)

        assertThat(
            engine.detect(instagram(), window, nodes("reel_viewer_root" to 800)),
        ).isNull()
    }

    @Test
    fun `shorts uses player height and ignores shelf`() {
        val rules = youtube()
        assertThat(engine.detect(rules, window, nodes("reel_watch_player" to 1800))!!.type)
            .isEqualTo(SurfaceType.SHORTS)
        assertThat(engine.detect(rules, window, nodes("reel_recycler" to 1800))).isNull()
    }

    @Test
    fun `shorts legacy fragment root is accepted`() {
        assertThat(engine.detect(youtube(), window, nodes("reel_watch_fragment_root" to 1800))!!.type)
            .isEqualTo(SurfaceType.SHORTS)
    }

    @Test
    fun `normal video progress bar alone is not shorts`() {
        assertThat(engine.detect(youtube(), window, nodes("mediacontroller_progress" to 20))).isNull()
        assertThat(
            engine.detect(
                youtube(),
                window,
                nodes("reel_watch_player" to 1800, "mediacontroller_progress" to 20),
            )!!.type,
        ).isEqualTo(SurfaceType.SHORTS)
    }

    @Test
    fun `required view needs minimum height and width`() {
        assertThat(engine.detect(appWithStories(), window, nodes("VideoTab" to 2100, width = 1080))!!.type)
            .isEqualTo(SurfaceType.STORIES)
        assertThat(engine.detect(appWithStories(), window, nodes("VideoTab" to 900, width = 1080))).isNull()
    }

    @Test
    fun `excluded view cancels the match`() {
        val nodes = nodes("VideoTab" to 2100, width = 1080) + nodes("MediaGallery" to 100)
        assertThat(engine.detect(appWithStories(), window, nodes)).isNull()
    }

    @Test
    fun `missing ids and empty window produce no match`() {
        assertThat(engine.detect(instagram(), window, nodes())).isNull()
        assertThat(engine.detect(instagram(), WindowBounds(0, 0), instagramReels())).isNull()
        assertThat(engine.detect(instagram(), WindowBounds(0, 2400), instagramReels())).isNull()
        assertThat(engine.detect(instagram(), WindowBounds(1080, 0), instagramReels())).isNull()
    }

    @Test
    fun `zero sized nodes never match`() {
        val zeroHeight = listOf(
            NodeSnapshot("clips_viewer_view_pager", bounds = NodeBounds(0, 0, 1080, 0)),
            node("clips_single_media_component", 1800),
        )
        val zeroWidth = listOf(
            NodeSnapshot("clips_viewer_view_pager", bounds = NodeBounds(0, 0, 0, 1800)),
            node("clips_single_media_component", 1800),
        )
        val rules = AppSurfaceRules(
            packageName = "com.example",
            surfaces = listOf(SurfaceRule(type = SurfaceType.REELS, requires = listOf(NodeSpec("target")))),
        )

        assertThat(engine.detect(instagram(), window, zeroHeight)).isNull()
        assertThat(engine.detect(instagram(), window, zeroWidth)).isNull()
        assertThat(engine.detect(rules, window, listOf(NodeSnapshot("target", bounds = NodeBounds(0, 0, 100, 0))))).isNull()
        assertThat(engine.detect(rules, window, listOf(NodeSnapshot("target", bounds = NodeBounds(0, 0, 0, 100))))).isNull()
    }

    @Test
    fun `exact minimum height and width ratios match`() {
        assertThat(
            engine.detect(
                instagram(),
                window,
                nodes("clips_viewer_view_pager" to 1440, "clips_single_media_component" to 1440),
            )!!.type,
        ).isEqualTo(SurfaceType.REELS)
        assertThat(engine.detect(appWithStories(), window, nodes("VideoTab" to 1920, width = 864))!!.type)
            .isEqualTo(SurfaceType.STORIES)
    }

    @Test
    fun `full resource ids and suffixes match`() {
        val nodes = listOf(
            node("com.instagram.android:id/clips_viewer_view_pager", 1800),
            node("clips_single_media_component", 1800),
        )
        assertThat(engine.detect(instagram(), window, nodes)!!.type).isEqualTo(SurfaceType.REELS)
    }

    @Test
    fun `invisible nodes do not match`() {
        val nodes = instagramReels().map { it.copy(visible = false) }
        assertThat(engine.detect(instagram(), window, nodes)).isNull()
    }

    private fun instagramReels(): List<NodeSnapshot> = nodes(
        "clips_viewer_view_pager" to 1800,
        "clips_single_media_component" to 1800,
    )

    private fun instagram() = AppSurfaceRules(
        packageName = "com.instagram.android",
        fallback = FallbackMode.SURFACES,
        surfaces = listOf(
            SurfaceRule(
                type = SurfaceType.REELS,
                requires = listOf(NodeSpec("clips_viewer_view_pager", minHeightRatio = 0.6)),
                anyOf = listOf(
                    NodeSpec("clips_single_media_component", minHeightRatio = 0.6),
                    NodeSpec("clips_tab", selected = true),
                    NodeSpec("root_clips_layout", minHeightRatio = 0.6),
                ),
                excludes = listOf("direct_inbox_action_bar"),
            ),
            SurfaceRule(
                type = SurfaceType.STORIES,
                requires = listOf(NodeSpec("reel_viewer_root", minHeightRatio = 0.8)),
                excludes = listOf("clips_viewer_view_pager"),
            ),
        ),
    )

    private fun youtube() = AppSurfaceRules(
        packageName = "com.google.android.youtube",
        surfaces = listOf(
            SurfaceRule(
                type = SurfaceType.SHORTS,
                requires = emptyList(),
                anyOf = listOf(
                    NodeSpec("reel_watch_player", minHeightRatio = 0.6),
                    NodeSpec("reel_watch_fragment_root", minHeightRatio = 0.6),
                ),
            ),
        ),
    )

    private fun appWithStories() = AppSurfaceRules(
        packageName = "com.example",
        surfaces = listOf(
            SurfaceRule(
                type = SurfaceType.STORIES,
                requires = listOf(NodeSpec("VideoTab", minHeightRatio = 0.8, minWidthRatio = 0.8)),
                excludes = listOf("MediaGallery", "PostDetail"),
            ),
        ),
    )

    private fun nodes(vararg specs: Pair<String, Int>, width: Int = 1080, selected: Set<String> = emptySet()): List<NodeSnapshot> =
        specs.map { (id, height) ->
            node(id, height, width, id in selected)
        }

    private fun node(
        id: String,
        height: Int,
        width: Int = 1080,
        selected: Boolean = false,
    ) = NodeSnapshot(
        viewId = id,
        className = "android.widget.FrameLayout",
        bounds = NodeBounds(0, 0, width, height),
        visible = true,
        selected = selected,
    )
}
