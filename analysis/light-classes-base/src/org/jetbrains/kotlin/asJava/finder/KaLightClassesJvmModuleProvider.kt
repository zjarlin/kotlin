/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.asJava.finder

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.serviceOrNull
import com.intellij.openapi.module.Module
import com.intellij.psi.search.GlobalSearchScope
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtElement

/**
 * Provides a JVM-module which should be used as a context for light-class creation of common declarations in [JavaElementFinder].
 */
interface KaLightClassesJvmModuleProvider {
    /**
     * If [element] is contained in a common module, returns [Response.MODULE_FOUND] with a JVM implementation module
     * which should be used as a context for light-class creation.
     * If the contained module is already a JVM one, returns [Response.SHOULD_USE_DEFAULT].
     * If a suitable JVM module wasn't found for any reason, [Response.MODULE_NOT_FOUND] is returned.
     */
    fun getSuitableJvmModule(element: KtElement, searchScope: GlobalSearchScope): Response

    sealed class Response {
        /**
         * A default (declaration-site) module should be used
         */
        object SHOULD_USE_DEFAULT : Response()

        /**
         * A valid module is not found, light class for the given [KtClassOrObject] shouldn't be created.
         */
        object MODULE_NOT_FOUND : Response()

        /**
         * An adjusted JVM [module] was found.
         */
        class MODULE_FOUND(val module: Module) : Response()
    }

    companion object {
        /**
         * If [element] is contained in a common module, returns [Response.MODULE_FOUND] with a JVM implementation module
         * which should be used as a context for light-class creation.
         * If the contained module is already a JVM one, returns [Response.SHOULD_USE_DEFAULT].
         * If a suitable JVM module wasn't found for any reason, [Response.MODULE_NOT_FOUND] is returned.
         */
        fun getSuitableJvmModule(element: KtElement, searchScope: GlobalSearchScope): Response =
            ApplicationManager.getApplication().serviceOrNull<KaLightClassesJvmModuleProvider>()?.getSuitableJvmModule(element, searchScope)
                ?: Response.SHOULD_USE_DEFAULT
    }
}