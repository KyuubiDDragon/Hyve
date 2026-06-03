package com.kyuubisoft.hytaleui.services.assets

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class GameFontLoaderTest {

    @Test
    fun `default font resolves to NunitoSans-Regular`() {
        assertThat(GameFontLoader.resolveTtfFilename("", bold = false)).isEqualTo("NunitoSans-Regular.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("Default", bold = false)).isEqualTo("NunitoSans-Regular.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("Primary", bold = false)).isEqualTo("NunitoSans-Regular.ttf")
    }

    @Test
    fun `default bold resolves to NunitoSans-SemiBold`() {
        assertThat(GameFontLoader.resolveTtfFilename("", bold = true)).isEqualTo("NunitoSans-SemiBold.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("Default", bold = true)).isEqualTo("NunitoSans-SemiBold.ttf")
    }

    @Test
    fun `secondary font resolves to Lexend-Bold`() {
        assertThat(GameFontLoader.resolveTtfFilename("Secondary", bold = false)).isEqualTo("Lexend-Bold.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("Secondary", bold = true)).isEqualTo("Lexend-Bold.ttf")
    }

    @Test
    fun `monospace font resolves to NotoMono-Regular`() {
        assertThat(GameFontLoader.resolveTtfFilename("Monospace", bold = false)).isEqualTo("NotoMono-Regular.ttf")
    }

    @Test
    fun `case insensitive lookup`() {
        assertThat(GameFontLoader.resolveTtfFilename("secondary", bold = false)).isEqualTo("Lexend-Bold.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("MONOSPACE", bold = false)).isEqualTo("NotoMono-Regular.ttf")
    }
}
