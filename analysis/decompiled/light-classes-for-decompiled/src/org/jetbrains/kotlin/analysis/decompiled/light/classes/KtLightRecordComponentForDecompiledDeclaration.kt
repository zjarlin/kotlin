/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.analysis.decompiled.light.classes

import com.intellij.psi.JavaElementVisitor
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.PsiExpression
import com.intellij.psi.PsiIdentifier
import com.intellij.psi.PsiElementFactory
import com.intellij.psi.PsiAnnotation
import com.intellij.psi.PsiAnnotationMemberValue
import com.intellij.psi.PsiAnnotationOwner
import com.intellij.psi.PsiAnnotationParameterList
import com.intellij.psi.PsiJavaCodeReferenceElement
import com.intellij.psi.PsiModifierList
import com.intellij.psi.PsiNameValuePair
import com.intellij.psi.PsiParameter
import com.intellij.psi.PsiRecordComponent
import com.intellij.psi.PsiType
import com.intellij.psi.PsiTypeElement
import com.intellij.psi.PsiVariable
import com.intellij.psi.impl.PsiVariableEx
import com.intellij.psi.impl.PsiImplUtil
import com.intellij.psi.impl.compiled.ClsJavaCodeReferenceElementImpl
import org.jetbrains.annotations.NotNull
import org.jetbrains.annotations.Nullable
import org.jetbrains.kotlin.asJava.classes.cannotModify
import org.jetbrains.kotlin.asJava.classes.lazyPub
import org.jetbrains.kotlin.asJava.elements.KtLightAbstractAnnotation
import org.jetbrains.kotlin.asJava.elements.KtLightElement
import org.jetbrains.kotlin.asJava.elements.KtLightElementBase
import org.jetbrains.kotlin.asJava.elements.KtLightIdentifier
import org.jetbrains.kotlin.psi.KtModifierList
import org.jetbrains.kotlin.psi.KtParameter

internal class KtLightRecordComponentForDecompiledDeclaration(
    internal val constructorParameter: PsiParameter,
    recordHeader: KtLightRecordHeaderForDecompiledDeclaration,
    internal val containingClass: KtLightClassForDecompiledDeclarationBase,
    override val kotlinOrigin: KtParameter?,
) : KtLightElementBase(recordHeader), PsiRecordComponent, KtLightElement<KtParameter, PsiRecordComponent>, PsiVariableEx {
    private val lightModifierList by lazyPub { KtLightRecordComponentModifierList(this) }

    override fun hasModifierProperty(name: String): Boolean = modifierList.hasModifierProperty(name)

    override fun getModifierList(): PsiModifierList = lightModifierList

    override fun getContainingClass(): PsiClass = containingClass

    override fun getTypeElement(): PsiTypeElement? = null

    override fun getType(): PsiType = constructorParameter.type

    override fun getInitializer(): PsiExpression? = null

    override fun hasInitializer(): Boolean = false

    override fun computeConstantValue(): Any? = null

    override fun computeConstantValue(visitedVars: MutableSet<PsiVariable>?): Any? =
        null

    override fun getNameIdentifier(): PsiIdentifier =
        kotlinOrigin?.let { KtLightIdentifier(this, it) }
            ?: requireNotNull(constructorParameter.nameIdentifier) { "Record component without name identifier: $constructorParameter" }

    override fun getTextOffset(): Int = nameIdentifier.textOffset

    override fun setName(name: String): PsiElement = cannotModify()

    override fun getName(): String = requireNotNull(kotlinOrigin?.name ?: constructorParameter.name) {
        "Record component without name: $constructorParameter"
    }

    override fun normalizeDeclaration() {}

    override fun isVarArgs(): Boolean = kotlinOrigin?.isVarArg == true

    override fun copy(): PsiElement = this

    override fun clone(): Any = this

    override fun isValid(): Boolean = parent.isValid

    override fun isEquivalentTo(another: PsiElement?): Boolean {
        return this == another ||
                another is KtLightRecordComponentForDecompiledDeclaration && kotlinOrigin == another.kotlinOrigin
    }

    override fun accept(visitor: PsiElementVisitor) {
        if (visitor is JavaElementVisitor) {
            visitor.visitRecordComponent(this)
        } else {
            visitor.visitElement(this)
        }
    }

    override fun equals(other: Any?): Boolean = other === this ||
            other is KtLightRecordComponentForDecompiledDeclaration &&
            containingClass == other.containingClass &&
            kotlinOrigin == other.kotlinOrigin

    override fun hashCode(): Int = name.hashCode()
}

private class KtLightRecordComponentModifierList(
    private val owner: KtLightRecordComponentForDecompiledDeclaration,
) : KtLightElementBase(owner), PsiModifierList {
    override val kotlinOrigin: KtModifierList?
        get() = owner.kotlinOrigin?.modifierList

    private val annotationTexts: List<String> by lazyPub {
        buildList {
            owner.constructorParameter.annotations
                .asSequence()
                .mapNotNull { annotation ->
                    when (annotation.qualifiedName) {
                        NotNull::class.java.name, Nullable::class.java.name -> annotation.text
                        else -> null
                    }
                }
                .forEach(::add)
        }
    }

    private val annotationsArray: Array<PsiAnnotation> by lazyPub {
        val context = owner.kotlinOrigin ?: owner.containingClass
        annotationTexts.map { KtLightSimpleAnnotationForDecompiledRecordComponent(it, context, this) }.toTypedArray()
    }

    override fun getParent(): PsiElement = owner

    override fun hasModifierProperty(name: String): Boolean = false

    override fun hasExplicitModifier(name: String): Boolean = false

    override fun setModifierProperty(name: String, value: Boolean): Unit = cannotModify()

    override fun checkSetModifierProperty(name: String, value: Boolean): Unit = cannotModify()

    override fun addAnnotation(qualifiedName: String): PsiAnnotation = cannotModify()

    override fun getApplicableAnnotations(): Array<PsiAnnotation> = annotationsArray

    override fun getAnnotations(): Array<PsiAnnotation> = annotationsArray

    override fun findAnnotation(qualifiedName: String): PsiAnnotation? =
        annotationsArray.firstOrNull { it.qualifiedName == qualifiedName }
}

private class KtLightSimpleAnnotationForDecompiledRecordComponent(
    private val annotationText: String,
    context: PsiElement,
    parent: PsiElement,
) : KtLightAbstractAnnotation(parent) {
    private val delegate: PsiAnnotation by lazyPub {
        PsiElementFactory.getInstance(context.project).createAnnotationFromText(annotationText, context)
    }

    private val emptyParameterList: PsiAnnotationParameterList by lazyPub {
        KtLightEmptyAnnotationParameterListForDecompiledRecordComponent(this)
    }

    override val kotlinOrigin: Nothing? get() = null

    override fun getQualifiedName(): String? = delegate.qualifiedName

    override fun getOwner(): PsiAnnotationOwner = parent as PsiAnnotationOwner

    override fun getNameReferenceElement(): PsiJavaCodeReferenceElement? =
        qualifiedName?.let { ClsJavaCodeReferenceElementImpl(parent, it) }

    override fun getParameterList(): PsiAnnotationParameterList =
        if (delegate.parameterList.attributes.isEmpty()) emptyParameterList else delegate.parameterList

    override fun findAttributeValue(attributeName: String?): PsiAnnotationMemberValue? =
        PsiImplUtil.findAttributeValue(this, attributeName)

    override fun findDeclaredAttributeValue(attributeName: String?): PsiAnnotationMemberValue? =
        PsiImplUtil.findDeclaredAttributeValue(this, attributeName)

    override fun <T : PsiAnnotationMemberValue?> setDeclaredAttributeValue(attributeName: String?, value: T?) = cannotModify()

    override fun getText(): String =
        if ('(' in annotationText) annotationText else "$annotationText()"
}

private class KtLightEmptyAnnotationParameterListForDecompiledRecordComponent(
    parent: PsiElement,
) : KtLightElementBase(parent), PsiAnnotationParameterList {
    override val kotlinOrigin: Nothing? get() = null

    override fun getAttributes(): Array<PsiNameValuePair> = PsiNameValuePair.EMPTY_ARRAY
}
