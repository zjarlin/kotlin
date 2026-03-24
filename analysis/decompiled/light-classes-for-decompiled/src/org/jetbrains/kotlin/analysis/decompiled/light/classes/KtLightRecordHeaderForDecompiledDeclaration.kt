/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.analysis.decompiled.light.classes

import com.intellij.psi.JavaElementVisitor
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.PsiRecordComponent
import com.intellij.psi.PsiRecordHeader
import org.jetbrains.kotlin.asJava.elements.KtLightElement
import org.jetbrains.kotlin.asJava.elements.KtLightElementBase
import org.jetbrains.kotlin.psi.KtPrimaryConstructor

internal class KtLightRecordHeaderForDecompiledDeclaration(
    private val containingClass: KtLightClassForDecompiledDeclarationBase,
    override val kotlinOrigin: KtPrimaryConstructor?,
    private val componentsFactory: (KtLightRecordHeaderForDecompiledDeclaration) -> Array<PsiRecordComponent>,
) : KtLightElementBase(containingClass), PsiRecordHeader, KtLightElement<KtPrimaryConstructor, PsiRecordHeader> {
    override fun getRecordComponents(): Array<PsiRecordComponent> = cachedValueWithLibraryTracker { componentsFactory(this) }

    override fun getContainingClass(): PsiClass = containingClass

    override fun copy(): PsiElement = this

    override fun clone(): Any = this

    override fun isValid(): Boolean = parent.isValid

    override fun isEquivalentTo(another: PsiElement?): Boolean {
        return this == another ||
                another is KtLightRecordHeaderForDecompiledDeclaration && containingClass == another.containingClass && kotlinOrigin == another.kotlinOrigin
    }

    override fun accept(visitor: PsiElementVisitor) {
        if (visitor is JavaElementVisitor) {
            visitor.visitRecordHeader(this)
        } else {
            visitor.visitElement(this)
        }
    }

    override fun equals(other: Any?): Boolean = other === this ||
            other is KtLightRecordHeaderForDecompiledDeclaration &&
            containingClass == other.containingClass &&
            kotlinOrigin == other.kotlinOrigin

    override fun hashCode(): Int = 31 * containingClass.hashCode() + (kotlinOrigin?.hashCode() ?: 0)
}
