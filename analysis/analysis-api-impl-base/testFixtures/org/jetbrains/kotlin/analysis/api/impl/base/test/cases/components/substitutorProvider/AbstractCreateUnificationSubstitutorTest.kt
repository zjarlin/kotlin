/*
 * Copyright 2010-2025 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.analysis.api.impl.base.test.cases.components.substitutorProvider

import org.jetbrains.kotlin.analysis.api.components.KaSubstitutorProvider
import org.jetbrains.kotlin.analysis.api.impl.base.test.cases.components.stringRepresentation
import org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest
import org.jetbrains.kotlin.analysis.test.framework.projectStructure.KtTestModule
import org.jetbrains.kotlin.analysis.test.framework.services.expressionMarkerProvider
import org.jetbrains.kotlin.analysis.utils.printer.prettyPrint
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.test.services.TestServices
import org.jetbrains.kotlin.test.services.assertions

/**
 * A test runner for [KaSubstitutorProvider.createUnificationSubstitutor].
 *
 * Type pairs are created from expression types in the test data.
 * Such expressions should be marked with <caret_ID_TYPE>, where ID is the index of the pair and TYPE is either `base` for marking
 * the base type or `target` for marking the target type. E.g., the first pair is marked with `<caret_1_base>` and `<caret_1_target>`.
 * ID can be anything separated by underscores (`_`).
 *
 * Then [AbstractCreateUnificationSubstitutorTest] calls [KaSubstitutorProvider.createUnificationSubstitutor] twice with the provided pairs:
 * with `isStrict = true` and `isStrict = false`. The rendered result contains the calculated substitutors as well as substituted type pairs.
 */
abstract class AbstractCreateUnificationSubstitutorTest : AbstractAnalysisApiBasedTest() {
    override fun doTestByMainFile(mainFile: KtFile, mainModule: KtTestModule, testServices: TestServices) {
        copyAwareAnalyzeForTest(mainFile) { contextFile ->
            val baseToTargetPairs = testServices.expressionMarkerProvider.getAllCarets(mainFile).map { caret ->
                val (id, _) = caret.qualifier.split("_")
                id to caret
            }.groupBy({ it.first }, { it.second })
                .map { (_, carets) ->
                    val base = carets.single { it.qualifier.endsWith("_base") }
                    val target = carets.single { it.qualifier.endsWith("_target") }
                    val baseExprType =
                        testServices.expressionMarkerProvider.getBottommostElementOfTypeAtCaret<KtExpression>(
                            contextFile,
                            base.qualifier
                        ).expressionType ?: error("No type for ${base.qualifier}")

                    val targetExprType =
                        testServices.expressionMarkerProvider.getBottommostElementOfTypeAtCaret<KtExpression>(
                            contextFile,
                            target.qualifier
                        ).expressionType ?: error("No type for ${target.qualifier}")

                    baseExprType to targetExprType
                }

            val substitutorStrict = createUnificationSubstitutor(baseToTargetPairs, isStrict = true)
            val substitutorNonStrict = createUnificationSubstitutor(baseToTargetPairs, isStrict = false)

            val result = prettyPrint {
                appendLine("STRICT:")
                appendLine("Substitutor: ${stringRepresentation(substitutorStrict)}")
                if (substitutorStrict != null) {
                    appendLine("Substituted pairs:")
                    baseToTargetPairs.forEach { (baseType, targetType) ->
                        val substitutedBaseType = substitutorStrict.substitute(baseType)
                        val substitutedTargetType = substitutorStrict.substitute(targetType)
                        appendLine("$substitutedBaseType <: $substitutedTargetType (Original: $baseType <: $targetType)")
                    }
                }
                appendLine()
                appendLine("NON-STRICT:")
                appendLine("Substitutor: ${stringRepresentation(substitutorNonStrict)}")
                if (substitutorNonStrict != null) {
                    appendLine("Substituted pairs:")
                    baseToTargetPairs.forEach { (baseType, targetType) ->
                        val substitutedBaseType = substitutorNonStrict.substitute(baseType)
                        val substitutedTargetType = substitutorNonStrict.substitute(targetType)
                        appendLine("$substitutedBaseType <: $substitutedTargetType (Original: $baseType <: $targetType)")
                    }
                }
            }

            testServices.assertions.assertEqualsToTestOutputFile(result)
        }
    }
}
