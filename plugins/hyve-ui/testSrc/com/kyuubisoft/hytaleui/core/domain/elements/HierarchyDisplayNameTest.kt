// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.core.domain.elements

import com.kyuubisoft.hytaleui.core.domain.properties.PropertyMap
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue
import com.kyuubisoft.hytaleui.core.id.ElementId
import com.kyuubisoft.hytaleui.core.id.ElementType
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class HierarchyDisplayNameTest {

    @Test
    fun `explicit id is shown as-is`() {
        val element = UIElement(
            type = ElementType("Group"),
            id = ElementId("MyPanel"),
            properties = PropertyMap.empty()
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("MyPanel")
    }

    @Test
    fun `auto-generated id shows type name instead`() {
        val element = UIElement(
            type = ElementType("Group"),
            id = ElementId("_auto_Group_3"),
            properties = PropertyMap.empty()
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("Group")
    }

    @Test
    fun `VariableRefElement shows variable reference text`() {
        val element = UIElement(
            type = ElementType("_VariableRefElement"),
            id = ElementId("_auto__VariableRefElement_1"),
            properties = PropertyMap.of(
                "_variableRef" to PropertyValue.Text("\$C.@DecoratedContainer")
            )
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("\$C.@DecoratedContainer")
    }

    @Test
    fun `StylePrefixedElement shows style prefix text`() {
        val element = UIElement(
            type = ElementType("_StylePrefixedElement"),
            id = ElementId("_auto__StylePrefixedElement_0"),
            properties = PropertyMap.of(
                "_stylePrefix" to PropertyValue.Text("@FooterButton")
            )
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("@FooterButton")
    }

    @Test
    fun `VariableRefElement with explicit id shows the id`() {
        val element = UIElement(
            type = ElementType("_VariableRefElement"),
            id = ElementId("MyContainer"),
            properties = PropertyMap.of(
                "_variableRef" to PropertyValue.Text("\$C.@DecoratedContainer")
            )
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("MyContainer")
    }

    @Test
    fun `element with no id shows type name`() {
        val element = UIElement(
            type = ElementType("Label"),
            id = null,
            properties = PropertyMap.empty()
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("Label")
    }
}
