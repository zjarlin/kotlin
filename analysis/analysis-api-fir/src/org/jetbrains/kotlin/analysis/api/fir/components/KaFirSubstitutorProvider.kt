/*
 * Copyright 2010-2024 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.analysis.api.KaIdeApi
import org.jetbrains.kotlin.analysis.api.components.KaSubstitutorProvider
import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.fir.symbols.KaFirTypeParameterSymbol
import org.jetbrains.kotlin.analysis.api.fir.symbols.KaFirTypeParameterSymbolBase
import org.jetbrains.kotlin.analysis.api.fir.types.KaFirGenericSubstitutor
import org.jetbrains.kotlin.analysis.api.fir.types.KaFirMapBackedSubstitutor
import org.jetbrains.kotlin.analysis.api.fir.types.KaFirType
import org.jetbrains.kotlin.analysis.api.fir.utils.firSymbol
import org.jetbrains.kotlin.analysis.api.impl.base.components.KaBaseSessionComponent
import org.jetbrains.kotlin.analysis.api.lifetime.withValidityAssertion
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaTypeParameterSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaSubstitutor
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.KaTypeParameterType
import org.jetbrains.kotlin.backend.common.pop
import org.jetbrains.kotlin.fir.resolve.calls.overloads.ConeSimpleConstraintSystemImpl
import org.jetbrains.kotlin.fir.resolve.inference.ConeTypeParameterBasedTypeVariable
import org.jetbrains.kotlin.fir.resolve.inference.inferenceComponents
import org.jetbrains.kotlin.fir.resolve.inference.model.ConeFixVariableConstraintPosition
import org.jetbrains.kotlin.fir.resolve.substitution.ConeSubstitutorByMap
import org.jetbrains.kotlin.fir.resolve.substitution.chain
import org.jetbrains.kotlin.fir.resolve.substitution.substitutorByMap
import org.jetbrains.kotlin.fir.resolve.toRegularClassSymbol
import org.jetbrains.kotlin.fir.scopes.substitutorForSuperType
import org.jetbrains.kotlin.fir.symbols.ConeTypeParameterLookupTag
import org.jetbrains.kotlin.fir.symbols.impl.FirClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirRegularClassSymbol
import org.jetbrains.kotlin.fir.types.ConeClassLikeType
import org.jetbrains.kotlin.fir.types.asCone
import org.jetbrains.kotlin.resolve.calls.inference.components.ConstraintSystemCompletionMode
import org.jetbrains.kotlin.resolve.calls.inference.components.TypeVariableDirectionCalculator
import org.jetbrains.kotlin.types.AbstractTypeChecker

internal class KaFirSubstitutorProvider(
    override val analysisSessionProvider: () -> KaFirSession
) : KaBaseSessionComponent<KaFirSession>(), KaSubstitutorProvider, KaFirSessionComponent {
    override fun createInheritanceTypeSubstitutor(subClass: KaClassSymbol, superClass: KaClassSymbol): KaSubstitutor? {
        withValidityAssertion {
            if (subClass == superClass) return KaSubstitutor.Empty(token)

            val baseFirSymbol = subClass.firSymbol
            val superFirSymbol = superClass.firSymbol
            val inheritancePath = collectInheritancePath(baseFirSymbol, superFirSymbol) ?: return null
            val substitutors = inheritancePath.map { (type, symbol) ->
                type.substitutorForSuperType(rootModuleSession, symbol)
            }
            return when (substitutors.size) {
                0 -> KaSubstitutor.Empty(token)
                else -> {
                    val chained = substitutors.reduce { left, right -> left.chain(right) }
                    firSymbolBuilder.typeBuilder.buildSubstitutor(chained)
                }
            }
        }
    }

    private fun collectInheritancePath(
        baseSymbol: FirClassSymbol<*>,
        superSymbol: FirClassSymbol<*>,
    ): List<Pair<ConeClassLikeType, FirRegularClassSymbol>>? {
        val stack = mutableListOf<Pair<ConeClassLikeType, FirRegularClassSymbol>>()
        var result: List<Pair<ConeClassLikeType, FirRegularClassSymbol>>? = null

        fun dfs(symbol: FirClassSymbol<*>) {
            for (superType in symbol.resolvedSuperTypes) {
                if (result != null) {
                    return
                }
                if (superType !is ConeClassLikeType) continue
                val superClassSymbol = superType.toRegularClassSymbol(rootModuleSession) ?: continue
                stack += superType to superClassSymbol
                if (superClassSymbol == superSymbol) {
                    result = stack.toList()
                    check(stack.removeLast().second == superClassSymbol)
                    break
                }
                dfs(superClassSymbol)
                check(stack.removeLast().second == superClassSymbol)
            }
        }

        dfs(baseSymbol)
        return result?.reversed()
    }

    override fun createSubstitutor(mappings: Map<KaTypeParameterSymbol, KaType>): KaSubstitutor = withValidityAssertion {
        if (mappings.isEmpty()) return KaSubstitutor.Empty(token)

        val substitution = buildMap {
            mappings.forEach { (typeParameterSymbol, type) ->
                check(typeParameterSymbol is KaFirTypeParameterSymbolBase<*>)
                check(type is KaFirType)
                put(typeParameterSymbol.firSymbol, type.coneType)
            }
        }

        return when (val coneSubstitutor = substitutorByMap(substitution, analysisSession.firSession)) {
            is ConeSubstitutorByMap -> KaFirMapBackedSubstitutor(coneSubstitutor, analysisSession.firSymbolBuilder)
            else -> KaFirGenericSubstitutor(coneSubstitutor, analysisSession.firSymbolBuilder)
        }
    }

    @KaIdeApi
    override fun createUnificationSubstitutor(
        baseType: KaType,
        targetType: KaType,
        isStrict: Boolean,
    ): KaSubstitutor? = withValidityAssertion {
        createUnificationSubstitutor(listOf(baseType to targetType), isStrict)
    }

    override fun createUnificationSubstitutor(
        baseTypesToTargetTypes: List<Pair<KaType, KaType>>,
        isStrict: Boolean
    ): KaSubstitutor? = withValidityAssertion {
        with(analysisSession) {
            /**
             * Retrieves all top-level type arguments involved in the signature of [this].
             *
             * MyClass<A, Pair<A, B>, List<Int>>.unwrapTypeArguments() -> {A, B}
             */
            fun KaType.collectTypeParametersFromTheSignature(): Set<KaTypeParameterSymbol> {
                return when (this) {
                    is KaTypeParameterType -> setOf(symbol)
                    is KaClassType -> this.typeArguments.flatMapTo(mutableSetOf()) { typeProjection ->
                        typeProjection.type?.collectTypeParametersFromTheSignature() ?: emptySet()
                    }
                    else -> emptySet()
                }
            }

            /**
             * Retrieves all type parameters [this] depends on. This includes direct type parameters as well as their transitive bounds.
             */
            fun KaType.getAllTypeParameterDependencies(): Set<KaTypeParameterSymbol> {
                val processingList = collectTypeParametersFromTheSignature().toMutableList()
                val result = processingList.toMutableSet()
                while (processingList.isNotEmpty()) {
                    val typeArgument = processingList.pop()
                    val upperBounds = typeArgument.upperBounds.flatMap { it.collectTypeParametersFromTheSignature() }.ifEmpty { continue }
                    upperBounds.forEach { upperBound ->
                        if (result.add(upperBound)) {
                            processingList.add(upperBound)
                        }
                    }
                }
                return result
            }

            if (baseTypesToTargetTypes.isEmpty()) {
                return KaSubstitutor.Empty(analysisSession.token)
            }

            val baseTypeParameters = mutableSetOf<KaTypeParameterSymbol>()
            val targetTypeParameters = mutableSetOf<KaTypeParameterSymbol>()
            baseTypesToTargetTypes.forEach { (baseType, targetType) ->
                baseTypeParameters.addAll(baseType.getAllTypeParameterDependencies())
                targetTypeParameters.addAll(targetType.getAllTypeParameterDependencies())
            }

            /**
             * If types in all the pairs do not depend on any type parameters,
             * a regular [org.jetbrains.kotlin.analysis.api.components.KaTypeRelationChecker.isSubtypeOf] is called.
             */
            if (targetTypeParameters.isEmpty() && baseTypeParameters.isEmpty()) {
                val allConstraintsAreValid = baseTypesToTargetTypes.all { (baseType, targetType) ->
                    baseType.isSubtypeOf(targetType)
                }
                return if (allConstraintsAreValid) {
                    KaSubstitutor.Empty(analysisSession.token)
                } else {
                    null
                }
            }

            /**
             * Contains all free type parameters. Free type parameters are parameters for which the constraint system will try
             * to find a mapping to satisfy the constraints.
             *
             * The final list depends on the [isStrict] flag.
             * If we have to check whether the constraints are valid for any values of the type parameters ([isStrict] = `true`),
             * we have to exclude type parameters involved in the base types.
             * If we include base type parameters as well, the constraint system could assign any types to them to satisfy the constraint system.
             * ```kotlin
             * fun <TARGET: Number> foo(target: TARGET) {}
             *
             * fun <BASE: Any> bar(base: BASE) {}
             * ```
             * Here `BASE` type is not necessarily a subtype of `TARGET`. However, if we include `BASE` in the constraint system,
             * the constraint system will not have any contradictions as `BASE -> TARGET` mapping satisfies the `BASE <: TARGET` constraint.
             *
             * If we just need to find any mapping for which the constraints hold ([isStrict] = `false`), we include base type parameters as well.
             */
            val allInvolvedTypeParameters = if (isStrict) {
                targetTypeParameters - baseTypeParameters
            } else {
                targetTypeParameters + baseTypeParameters
            }.distinct()

            val coneTypeParameterList = allInvolvedTypeParameters.map { kaTypeParameter ->
                require(kaTypeParameter is KaFirTypeParameterSymbol)
                ConeTypeParameterLookupTag(kaTypeParameter.firSymbol)
            }

            val constraintSystem = ConeSimpleConstraintSystemImpl(firSession.inferenceComponents.createConstraintSystem(), firSession)
            val typeSubstitutor = constraintSystem.registerTypeVariables(coneTypeParameterList)

            with(constraintSystem.context) {
                baseTypesToTargetTypes.forEach { (baseType, targetType) ->
                    val preparedBaseType = AbstractTypeChecker.prepareType(
                        constraintSystem.context,
                        typeSubstitutor.safeSubstitute(baseType.coneType)
                    ).let {
                        /**
                         * Here it's important to use [org.jetbrains.kotlin.types.model.TypeSystemInferenceExtensionContext.captureFromExpression] whenever possible.
                         * It sets the capture status to [org.jetbrains.kotlin.types.model.CaptureStatus.FROM_EXPRESSION] for captured types
                         * instead of [org.jetbrains.kotlin.types.model.CaptureStatus.FOR_SUBTYPING],
                         * which helps to avoid approximation of captured types during the constraint calculation.
                         *
                         * Otherwise, it can produce unwanted constraints like UPPER(Nothing) and LOWER(Any?) (from CapturedType(*) <:> TypeVariable(E))
                         * in the type inference context due to the approximation of captured types.
                         *
                         * @see org.jetbrains.kotlin.resolve.calls.inference.components.ConstraintInjector.TypeCheckerStateForConstraintInjector.addNewIncorporatedConstraint
                         */
                        constraintSystem.context.captureFromExpression(it) ?: it
                    }

                    val substitutedTargetType = typeSubstitutor.safeSubstitute(targetType.coneType)

                    constraintSystem.addSubtypeConstraint(preparedBaseType, substitutedTargetType)
                }
            }

            if (constraintSystem.hasContradiction()) {
                return null
            }

            return constraintSystem.fixTypeVariablesAndGetSubstitutor()
        }
    }

    /**
     * Fixes variables in [this] and provides a substitutor from the stored constraints.
     */
    private fun ConeSimpleConstraintSystemImpl.fixTypeVariablesAndGetSubstitutor(): KaSubstitutor {
        with(system) {
            val inferenceComponents = session.inferenceComponents

            while (notFixedTypeVariables.isNotEmpty()) {
                val variableForFixation =
                    inferenceComponents.variableFixationFinder.findFirstVariableForFixation(
                        allTypeVariables = notFixedTypeVariables.keys.toList(),
                        postponedKtPrimitives = emptyList(),
                        completionMode = ConstraintSystemCompletionMode.FULL,
                        // Can be any type. Only affects the fixation with completionMode = ConstraintSystemCompletionMode.PARTIAL
                        topLevelType = analysisSession.builtinTypes.nullableAny.coneType,
                    ) ?: break

                val variableWithConstraints = notFixedTypeVariables.getValue(variableForFixation.variable)
                val resultType = inferenceComponents.resultTypeResolver.findResultType(
                    variableWithConstraints,
                    TypeVariableDirectionCalculator.ResolveDirection.UNKNOWN,
                )

                fixVariable(
                    variableWithConstraints.typeVariable,
                    resultType,
                    ConeFixVariableConstraintPosition(variableWithConstraints.typeVariable),
                )
            }


            /**
             * The substitutor acquired from the fixation is [org.jetbrains.kotlin.fir.resolve.substitution.ConeTypeSubstitutorByTypeConstructor].
             * For debug / rendering purposes and simplicity, it has to be turned into a map-based substitutor.
             */
            val substitution = fixedTypeVariables.mapNotNull { (constructor, type) ->
                val variable = allTypeVariables[constructor] as? ConeTypeParameterBasedTypeVariable ?: return@mapNotNull null
                variable.typeParameterSymbol to type.asCone()
            }.toMap()

            val coneSubstitutorByMap = substitutorByMap(
                substitution,
                analysisSession.firSession,
                allowIdenticalSubstitution = false
            )
            return coneSubstitutorByMap.toKaSubstitutor()
        }
    }
}