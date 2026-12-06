package com.example.hellocompose.ai

import com.example.hellocompose.data.JarvisSettings
import com.example.hellocompose.data.SettingsSource

/**
 * Test double for anything that can provide current settings.
 */
class FakeRepository(private val value: JarvisSettings) : SettingsSource {
    override suspend fun current(): JarvisSettings = value
}
