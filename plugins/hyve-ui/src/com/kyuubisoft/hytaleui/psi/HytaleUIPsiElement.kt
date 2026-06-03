// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.psi

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode

/**
 * Default PSI element wrapper. Phase E3 placeholder — once a grammar
 * emits distinct node types (`HYTALE_UI_ELEMENT`, `HYTALE_UI_PROPERTY`,
 * `HYTALE_UI_STYLE_REF`, ...), they each get their own subclass with
 * convenience accessors (`name()`, `references()`, etc).
 */
class HytaleUIPsiElement(node: ASTNode) : ASTWrapperPsiElement(node)
