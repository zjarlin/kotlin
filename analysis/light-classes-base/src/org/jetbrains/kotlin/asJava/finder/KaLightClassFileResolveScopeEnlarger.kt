/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.asJava.finder

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.serviceOrNull
import com.intellij.psi.search.GlobalSearchScope
import org.jetbrains.kotlin.asJava.elements.FakeFileForLightClass

/**
 * Used to enlarge the resolve scope of [org.jetbrains.kotlin.asJava.elements.FakeFileForLightClass].
 */
interface KaLightClassFileResolveScopeEnlarger {
    /**
     * Returns an enlarged resolve scope for the given [file] based on the provided [baseScope].
     */
    fun getFileResolveScope(file: FakeFileForLightClass, baseScope: () -> GlobalSearchScope): GlobalSearchScope

    companion object {
        /**
         * Returns an enlarged resolve scope for the given [file] based on the provided [baseScope].
         */
        fun getFileResolveScope(file: FakeFileForLightClass, baseScope: () -> GlobalSearchScope): GlobalSearchScope =
            ApplicationManager.getApplication().serviceOrNull<KaLightClassFileResolveScopeEnlarger>()?.getFileResolveScope(file, baseScope)
                ?: baseScope()
    }
}
