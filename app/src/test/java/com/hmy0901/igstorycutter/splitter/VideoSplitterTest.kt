package com.hmy0901.igstorycutter.splitter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoSplitterTest {

    @Test
    fun `short video under limit returns single segment`() {
        val plans = VideoSplitter.computeSegmentPlans(
            keyframeTimestampsUs = listOf(0L, 2_000_000L, 4_000_000L),
            totalDurationUs = 45_000_000L,
            maxSegmentDurationUs = 59_800_000L
        )
        assertEquals(1, plans.size)
        assertEquals(0L, plans[0].startUs)
        assertEquals(45_000_000L, plans[0].endUs)
    }

    @Test
    fun `long video cuts backward to nearest keyframe under limit`() {
        val keyframes = (0..65).map { it * 2_000_000L }
        val plans = VideoSplitter.computeSegmentPlans(
            keyframeTimestampsUs = keyframes,
            totalDurationUs = 130_000_000L,
            maxSegmentDurationUs = 59_800_000L
        )

        assertEquals(3, plans.size)
        assertEquals(0L, plans[0].startUs)
        assertEquals(58_000_000L, plans[0].endUs)

        assertEquals(58_000_000L, plans[1].startUs)
        assertEquals(116_000_000L, plans[1].endUs)

        assertEquals(116_000_000L, plans[2].startUs)
        assertEquals(130_000_000L, plans[2].endUs)

        plans.forEach { plan ->
            assertTrue("Segment ${plan.index} must be <= maxSegmentDurationUs", plan.durationUs <= 59_800_000L)
        }
    }

    @Test
    fun `supports up to 61 seconds max duration`() {
        // Keyframes every 1 second up to 125s
        val keyframes = (0..125).map { it * 1_000_000L }
        val plans = VideoSplitter.computeSegmentPlans(
            keyframeTimestampsUs = keyframes,
            totalDurationUs = 125_000_000L,
            maxSegmentDurationUs = 61_000_000L
        )

        assertEquals(3, plans.size)
        assertEquals(0L, plans[0].startUs)
        assertEquals(61_000_000L, plans[0].endUs)
        assertEquals(61_000_000L, plans[1].startUs)
        assertEquals(122_000_000L, plans[1].endUs)
        assertEquals(122_000_000L, plans[2].startUs)
        assertEquals(125_000_000L, plans[2].endUs)
    }

    @Test
    fun `overlap aligns next segment start backward to nearest keyframe`() {
        // Keyframes every 0.5 seconds up to 130s
        val keyframes = (0..260).map { it * 500_000L }
        val plans = VideoSplitter.computeSegmentPlans(
            keyframeTimestampsUs = keyframes,
            totalDurationUs = 130_000_000L,
            maxSegmentDurationUs = 59_800_000L,
            overlapUs = 500_000L
        )

        assertEquals(3, plans.size)
        // Segment 1: 0s -> 59.5s (largest keyframe <= 59.8s)
        assertEquals(0L, plans[0].startUs)
        assertEquals(59_500_000L, plans[0].endUs)

        // Segment 2 starts at 59.5s - 0.5s = 59.0s -> ends at 59.0 + 59.8 = 118.8 -> 118.5s
        assertEquals(59_000_000L, plans[1].startUs)
        assertEquals(118_500_000L, plans[1].endUs)

        // Segment 3 starts at 118.5s - 0.5s = 118.0s -> ends at 130.0s
        assertEquals(118_000_000L, plans[2].startUs)
        assertEquals(130_000_000L, plans[2].endUs)
    }

    @Test(expected = IllegalStateException::class)
    fun `throws when keyframe interval exceeds max segment duration`() {
        VideoSplitter.computeSegmentPlans(
            keyframeTimestampsUs = listOf(0L, 70_000_000L),
            totalDurationUs = 90_000_000L,
            maxSegmentDurationUs = 59_800_000L
        )
    }
}
