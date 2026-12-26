package com.gytech.gyresus.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VoiceResourcesTest {
    @Test
    fun everyCueExistsInEverySupportedVoiceLanguage() {
        assertThat(VoiceResources.cues).hasSize(22)
        assertThat(VoiceResources.languages).containsExactly("en", "ms", "zh-CN")
        val ids = mutableSetOf<Int>()
        for (language in VoiceResources.languages) {
            for (cue in VoiceResources.cues) {
                val id = VoiceResources.rawId(language, cue)
                assertThat(id).isNotNull()
                assertThat(id).isNotEqualTo(0)
                assertThat(ids.add(id!!)).isTrue()
            }
        }
        assertThat(ids).hasSize(66)
        assertThat(VoiceResources.rawId("en", "not_a_cue")).isNull()
        assertThat(VoiceResources.rawId("fr", "startup_safety")).isNull()
    }
}

