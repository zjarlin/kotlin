/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.light.classes.symbol

import com.intellij.psi.search.GlobalSearchScope
import org.jetbrains.kotlin.asJava.elements.FakeFileForLightClass
import org.jetbrains.kotlin.asJava.finder.KaLightClassFileResolveScopeEnlarger
import org.jetbrains.kotlin.light.classes.symbol.classes.SymbolLightClassBase
import org.jetbrains.kotlin.platform.jvm.isJvm

internal class KaLightClassFileResolveScopeEnlargerImpl : KaLightClassFileResolveScopeEnlarger {
    /**
     * This scope enlarger is used to adjust the resolve scope of [FakeFileForLightClass] from common modules.
     * It's vital for issues like KT-71429 or KT-40059 when the consumed / returned type of declaration from a common module
     * is an `expect` class.
     *
     * When Java tries to resolve some type inside a declaration in a common module, it searches for the class declaration
     * in the resolve scope of the containing common file. This scope is a resolution scope of the containing common module.
     * However, there might be several issues:
     * - The type is a user-defined `expect` class. In this case, Java will search for it in the common module and find just
     *   the `expect` declaration and not the `actual` one. Light classes are prohibited for `expect` classes, so the resolution will fail.
     *   In this case, we need to enlarge the resolve scope of the containing common file to include scopes of all JVM implementation modules,
     *   which might contain the corresponding `actual` declaration.
     * - The type is a built-in Kotlin `expect` class. One of such examples is `kotlin.Function`.
     *   Numbered actualizations (`FunctionN`) are platform-specific. So if some LC uses `kotlin.jvm.Function1`, Java won't find it
     *   in the resolve scope of the containing common module. In this case, we need to include all platform stdlibs in the resolve scope.
     *
     * [getFileResolveScope] returns a union of resolution scopes of all JVM modules represented by this file.
     * These modules are context modules of light classes taken from [FakeFileForLightClass.getClasses].
     * If no JVM modules were found, returns just the [baseScope].
     *
     * Note that [getFileResolveScope] doesn't do any target platform filtering by itself.
     * It's expected that all classes created through [org.jetbrains.kotlin.asJava.finder.JavaElementFinder]
     * are constructed with some JVM module as a context:
     * - If the original declaration was already in a JVM module, this module is used as a context.
     *   In this case, the scope enlarger just provides an identical scope.
     * - If the original declaration was in a common module, the first found JVM implementation module is passed as a context.
     *   In this case, the scope enlarger replaces the resolution scope of the corresponding common module
     *   with the scope of this implementation module.
     *
     * If the light class for a common declaration was not created via [org.jetbrains.kotlin.asJava.finder.JavaElementFinder],
     * then the context module is the containing common module. In this case, [baseScope] is returned.
     */
    override fun getFileResolveScope(file: FakeFileForLightClass, baseScope: () -> GlobalSearchScope): GlobalSearchScope {
        val analysisScopesForJvmModules = file.classes.mapNotNullTo(mutableSetOf()) { lightClass ->
            (lightClass as? SymbolLightClassBase)?.ktModule?.takeIf { it.targetPlatform.isJvm() }
        }.map { module ->
            analyzeForLightClasses(module) {
                analysisScope
            }
        }

        return when {
            analysisScopesForJvmModules.isEmpty() -> baseScope()
            analysisScopesForJvmModules.size == 1 -> analysisScopesForJvmModules.single()
            else -> GlobalSearchScope.union(analysisScopesForJvmModules)
        }
    }
}
