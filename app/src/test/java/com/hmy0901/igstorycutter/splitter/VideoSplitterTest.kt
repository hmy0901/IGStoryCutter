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
        // Keyframes every 2 seconds up to 130s
        val keyframes = (0..65).map { it * 2_000_000L }
        val plans = VideoSplitter.computeSegmentPlans(
            keyframeTimestampsUs = keyframes,
            totalDurationUs = 130_000_000L,
            maxSegmentDurationUs = 59_800_000L
        )

        assertEquals(3, plans.size)
        // Segment 1: 0s -> 58s (largest keyframe <= 59.80s)
        assertEquals(0L, plans[0].startUs)
        assertEquals(58_000_000L, plans[0].endUs)

        // Segment 2: 58s -> 116s (largest keyframe <= 58 + 59.80 = 117.80s)
        assertEquals(58_000_000L, plans[1].startUs)
        assertEquals(116_000_000L, plans[1].endUs)

        // Segment 3: 116s -> 130s (14s)
        assertEquals(116_000_000L, plans[2].startUs)
        assertEquals(130_000_000L, plans[2].endUs)

        plans.forEach { plan ->
            assertTrue("Segment ${plan.index} must be < 60s", plan.durationUs < 60_000_000L)
        }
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
