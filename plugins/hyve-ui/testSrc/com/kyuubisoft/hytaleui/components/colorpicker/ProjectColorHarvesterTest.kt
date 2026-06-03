// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.colorpicker

import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyMap
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue
import com.kyuubisoft.hytaleui.core.id.ElementType
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectColorHarvesterTest {

    private fun element(
        type: String = "Group",
        properties: Map<String, PropertyValue> = emptyMap(),
        children: List<UIElement> = emptyList(),
    ): UIElement = UIElement(
        type = ElementType(type),
        id = null,
        properties = PropertyMap.of(*properties.entries.map { (k, v) -> k to v }.toTypedArray()),
        children = children,
    )

    @Test
    fun `empty root returns empty list`() {
        assertEquals(emptyList<String>(), ProjectColorHarvester.harvest(null))
        assertEquals(emptyList<String>(), ProjectColorHarvester.harvest(element()))
    }

    @Test
    fun `flat colour properties are collected in tree order`() {
        val tree = element(
            properties = mapOf("Background" to PropertyValue.Color("#aabbcc")),
            children = listOf(
                element(properties = mapOf("Background" to PropertyValue.Color("#112233"))),
                element(properties = mapOf("Background" to PropertyValue.Color("#445566"))),
            )
        )
        assertEquals(listOf("#aabbcc", "#112233", "#445566"), ProjectColorHarvester.harvest(tree))
    }

    @Test
    fun `colours nested in tuples are collected`() {
        val tree = element(
            properties = mapOf(
                "Background" to PropertyValue.Tuple(
                    mapOf("Color" to PropertyValue.Color("#ff0000"))
                )
            )
        )
        assertEquals(listOf("#ff0000"), ProjectColorHarvester.harvest(tree))
    }

    @Test
    fun `duplicates are deduped case-insensitively, first-seen wins`() {
        val tree = element(
            properties = mapOf("Background" to PropertyValue.Color("#AABBCC")),
            children = listOf(
                element(properties = mapOf("Background" to PropertyValue.Color("#aabbcc"))),
                element(properties = mapOf("Background" to PropertyValue.Color("#112233"))),
            )
        )
        assertEquals(listOf("#aabbcc", "#112233"), ProjectColorHarvester.harvest(tree))
    }

    @Test
    fun `translucent colours emit RRGGBBAA form`() {
        val tree = element(
            properties = mapOf("Background" to PropertyValue.Color("#aabbcc", alpha = 0.5f))
        )
        assertEquals(listOf("#aabbcc80"), ProjectColorHarvester.harvest(tree))
    }

    @Test
    fun `alpha 1 is emitted without suffix`() {
        val tree = element(
            properties = mapOf("Background" to PropertyValue.Color("#aabbcc", alpha = 1f))
        )
        assertEquals(listOf("#aabbcc"), ProjectColorHarvester.harvest(tree))
    }
}
