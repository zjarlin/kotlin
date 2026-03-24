/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.light.classes.symbol.records

import com.intellij.psi.JavaElementVisitor
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.PsiRecordComponent
import com.intellij.psi.PsiRecordHeader
import org.jetbrains.kotlin.asJava.elements.KtLightElement
import org.jetbrains.kotlin.asJava.elements.KtLightElementBase
import org.jetbrains.kotlin.light.classes.symbol.cachedValue
import org.jetbrains.kotlin.light.classes.symbol.classes.SymbolLightClassBase
import org.jetbrains.kotlin.psi.KtPrimaryConstructor

internal class SymbolLightRecordHeader(
    override val kotlinOrigin: KtPrimaryConstructor?,
    private val containingClass: SymbolLightClassBase,
    private val componentsFactory: (SymbolLightRecordHeader) -> Array<PsiRecordComponent>,
) : KtLightElementBase(containingClass), PsiRecordHeader, KtLightElement<KtPrimaryConstructor, PsiRecordHeader> {
    override fun getRecordComponents(): Array<PsiRecordComponent> = cachedValue {
        componentsFactory(this)
    }

    override fun getContainingClass(): PsiClass = containingClass

    override fun accept(visitor: PsiElementVisitor) {
        if (visitor is JavaElementVisitor) {
            visitor.visitRecordHeader(this)
        } else {
            visitor.visitElement(this)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SymbolLightRecordHeader || other.containingClass != containingClass) return false

        return kotlinOrigin == other.kotlinOrigin
    }

    override fun hashCode(): Int = kotlinOrigin?.hashCode() ?: containingClass.hashCode()
}
