/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.analysis.api.components

import org.jetbrains.kotlin.analysis.api.*
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeOwner
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeToken
import org.jetbrains.kotlin.analysis.api.lifetime.withValidityAssertion
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaTypeParameterSymbol
import org.jetbrains.kotlin.analysis.api.types.KaSubstitutor
import org.jetbrains.kotlin.analysis.api.types.KaType
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

@KaExperimentalApi
@KaSessionComponentImplementationDetail
@SubclassOptInRequired(KaSessionComponentImplementationDetail::class)
public interface KaSubstitutorProvider : KaSessionComponent {
    /**
     * Creates a [KaSubstitutor] based on the given [mappings].
     *
     * Usually, [buildSubstitutor] should be preferred to build a new substitutor from scratch.
     *
     * @see KaSubstitutor
     */
    @KaExperimentalApi
    @KaK1Unsupported
    public fun createSubstitutor(mappings: Map<KaTypeParameterSymbol, KaType>): KaSubstitutor

    /**
     * Creates a [KaSubstitutor] based on the inheritance relationship between [subClass] and [superClass]. [subClass] must inherit from
     * [superClass] and there may not be any error types in the inheritance path. Otherwise, `null` is returned.
     *
     * The semantics of the resulting [KaSubstitutor] are as follows: When applied to a member of [superClass], such as a function, its type
     * parameters are substituted in such a way that the resulting member can be used with an instance of [subClass].
     *
     * In other words, the substitutor is a composition of inheritance-based substitutions incorporating the whole inheritance chain.
     *
     * #### Example
     *
     * ```
     * class A : B<String>
     * class B<T> : C<T, Int>
     * class C<X, Y>
     * ```
     *
     * - `createInheritanceTypeSubstitutor(A, B)` returns `KaSubstitutor { T -> String }`
     * - `createInheritanceTypeSubstitutor(B, C)` returns `KaSubstitutor { X -> T, Y -> Int }`
     * - `createInheritanceTypeSubstitutor(A, C)` returns `KaSubstitutor { X -> T, Y -> Int } and then KaSubstitutor { T -> String }`
     */
    @KaExperimentalApi
    @KaK1Unsupported
    public fun createInheritanceTypeSubstitutor(subClass: KaClassSymbol, superClass: KaClassSymbol): KaSubstitutor?

    /**
     * Creates a [KaSubstitutor] based on the subtyping relationship between the [baseType] and the [targetType].
     * Both [baseType] and [targetType] can be of any type, and the [baseType] doesn't have to be a subtype of the [targetType].
     *
     * [createUnificationSubstitutor] creates a constraint system and adds all the required bounds for `targetType <: baseType`.
     * - If there were no contradictions found in the constraint system, the resulting substitutor is non-null. Otherwise, `null` is returned.
     * - If there are no type parameters involved in the provided types and [baseType] is a subtype of [targetType],
     *   [KaSubstitutor.Empty] is returned.
     *
     * The semantic of the resulting [KaSubstitutor] is as follows: When applied to the [baseType] and the [targetType],
     * the [baseType] "fits" into its [targetType], i.e., the transformed [baseType] can be passed as a [targetType] without
     * violating any type constraints.
     *
     * Technically, it's not a subtyping relationship, as, e.g., `List<Int>` is not a subtype of `List<T>`, as `T` can represent any type.
     * However, with `T -> Int` substitution, `List<Int>` "fits" into `List<T>`.
     *
     * [isStrict] controls the constraint construction:
     * - When `isStrict = true`, [baseType] must be a subtype of [targetType] with any possible type arguments.
     * - When `isStrict = false`, the `baseType <: targetType` bound is considered to be satisfied if there exists a substitution
     *   such that substituted [baseType] is a subtype of its substituted [targetType].
     *
     *
     * #### Examples:
     *
     * ```
     * interface MyClass<A>
     *
     * fun <T: X, X: R, R: Number> someFun(targetType: MyClass<T>) {}
     *
     * val baseType: MyClass<Int>
     * ```
     *
     * - `createSubtypingSubstitutor(MyClass<Int>, MyClass<T>, isStrict = false)` returns
     *   `KaSubstitutor {T = kotlin/Int, X = kotlin/Int, R = kotlin/Int}`.
     *
     *
     * ```
     * fun <BASE: Any, TARGET: Int> foo(baseType: List<BASE>, targetType: List<TARGET>) {}
     * ```
     *
     * - `createSubtypingSubstitutor(List<BASE>, List<TARGET>, isStrict = true)` returns `null`,
     *   as `List<BASE>` is not always a subtype of `List<TARGET>` (e.g., with `{BASE = kotlin/Any, TARGET = kotlin/Int}`).
     * - `createSubtypingSubstitutor(List<BASE>, List<TARGET>, isStrict = false)` returns
     *   `KaSubstitutor {BASE = kotlin/Int, TARGET = kotlin/Int}`, as with such a substitution, `List<BASE>` is a subtype of `List<TARGET>`.
     */
    @KaIdeApi
    @KaK1Unsupported
    @OptIn(KaExperimentalApi::class)
    public fun createUnificationSubstitutor(baseType: KaType, targetType: KaType, isStrict: Boolean): KaSubstitutor?

    /**
     * Creates a [KaSubstitutor] based on the subtyping relationship between base type to target type pairs in [baseTypesToTargetTypes].
     * All types in each pair can be of any type, and the base type doesn't have to be a subtype of the target element.
     *
     * [createUnificationSubstitutor] creates a constraint system and adds all the required bounds (base type <: target type) for each type
     * pair from [baseTypesToTargetTypes].
     * - If there were no contradictions found in the constraint system, the resulting substitutor is non-null. Otherwise, `null` is returned.
     * - If there are no type parameters involved in the provided types and every base element is a subtype of its target element,
     *   [KaSubstitutor.Empty] is returned.
     * - If [baseTypesToTargetTypes] list is empty, [KaSubstitutor.Empty] is returned, as there can be no contradictions
     *   without any contraints.
     *
     * The semantic of the resulting [KaSubstitutor] is as follows: When applied to a base type and a target type, the base type "fits" into
     * its target type, i.e., the transformed base type can be passed as a target type without violating any type constraints.
     *
     * Technically, it's not a subtyping relationship, as, e.g., `List<Int>` is not a subtype of `List<T>`, as `T` can represent any type.
     * However, with `T -> Int` substitution, `List<Int>` "fits" into `List<T>`.
     *
     * [isStrict] controls the constraint construction:
     * - When `isStrict = true`, all base types must be subtypes of their corresponding target types with any possible type arguments.
     * - When `isStrict = false`, all bounds are considered to be satisfied if there exists a substitution such that every
     *   substituted base type is a subtype of its corresponding substituted target type.
     *
     *
     * #### Examples:
     *
     * ```
     * interface MyClass<A>
     *
     * fun <T: X, X: R, R: Number> someFun(targetType: MyClass<T>) {}
     *
     * val baseType: MyClass<Int>
     * ```
     *
     * - `createSubtypingSubstitutor(listOf(MyClass<Int> to MyClass<T>), isStrict = false)` returns
     *   `KaSubstitutor {T = kotlin/Int, X = kotlin/Int, R = kotlin/Int}`.
     *
     *
     * ```
     * fun <BASE: Any, TARGET: Int> foo(baseType: List<BASE>, targetType: List<TARGET>) {}
     * ```
     *
     * - `createSubtypingSubstitutor(listOf(List<BASE> to List<TARGET>)), isStrict = true)` returns `null`,
     *   as `List<BASE>` is not always a subtype of `List<TARGET>` (e.g., with `{BASE = kotlin/Any, TARGET = kotlin/Int}`).
     * - `createSubtypingSubstitutor(listOf(List<BASE> to List<TARGET>)), isStrict = false)` returns
     *   `KaSubstitutor {BASE = kotlin/Int, TARGET = kotlin/Int}`, as with such a substitution, `List<BASE>` is a subtype of `List<TARGET>`.
     */
    @KaIdeApi
    @KaK1Unsupported
    @OptIn(KaExperimentalApi::class)
    public fun createUnificationSubstitutor(baseTypesToTargetTypes: List<Pair<KaType, KaType>>, isStrict: Boolean): KaSubstitutor?
}

/**
 * Builds a new [KaSubstitutor] from substitutions specified inside [build].
 */
@KaExperimentalApi
@OptIn(ExperimentalContracts::class, KaImplementationDetail::class)
@JvmName("buildSubstitutorExtension")
public inline fun KaSession.buildSubstitutor(
    build: KaSubstitutorBuilder.() -> Unit,
): KaSubstitutor {
    contract {
        callsInPlace(build, InvocationKind.EXACTLY_ONCE)
    }
    return createSubstitutor(KaSubstitutorBuilder(token).apply(build).mappings)
}

/**
 * Builds a new [KaSubstitutor] from substitutions specified inside [build].
 */
@KaCustomContextParameterBridge
@KaExperimentalApi
context(session: KaSession)
public inline fun buildSubstitutor(
    build: KaSubstitutorBuilder.() -> Unit,
): KaSubstitutor {
    @OptIn(ExperimentalContracts::class)
    contract {
        callsInPlace(build, InvocationKind.EXACTLY_ONCE)
    }

    return session.buildSubstitutor(build)
}

@KaExperimentalApi
@OptIn(KaImplementationDetail::class)
public class KaSubstitutorBuilder
@KaImplementationDetail constructor(override val token: KaLifetimeToken) : KaLifetimeOwner {
    private val backingMapping = mutableMapOf<KaTypeParameterSymbol, KaType>()

    /**
     * A map of the type substitutions that have so far been accumulated by the builder.
     */
    public val mappings: Map<KaTypeParameterSymbol, KaType>
        get() = withValidityAssertion { backingMapping }

    /**
     * Adds a new [typeParameter] -> [type] substitution to the substitutor.
     *
     * If there already was a substitution with a [typeParameter], the function replaces the corresponding substitution with a new one.
     */
    public fun substitution(typeParameter: KaTypeParameterSymbol, type: KaType): Unit = withValidityAssertion {
        backingMapping[typeParameter] = type
    }

    /**
     * Adds new [KaTypeParameterSymbol] -> [KaType] substitutions to the substitutor.
     *
     * If there already was a substitution with a [KaTypeParameterSymbol], the function replaces the corresponding substitution with a new
     * one.
     */
    public fun substitutions(substitutions: Map<KaTypeParameterSymbol, KaType>): Unit = withValidityAssertion {
        backingMapping += substitutions
    }
}

/**
 * Creates a [KaSubstitutor] based on the given [mappings].
 *
 * Usually, [buildSubstitutor] should be preferred to build a new substitutor from scratch.
 *
 * @see KaSubstitutor
 */
// Auto-generated bridge. DO NOT EDIT MANUALLY!
@KaExperimentalApi
@KaK1Unsupported
@KaContextParameterApi
context(session: KaSession)
public fun createSubstitutor(mappings: Map<KaTypeParameterSymbol, KaType>): KaSubstitutor {
    return with(session) {
        createSubstitutor(
            mappings = mappings,
        )
    }
}

/**
 * Creates a [KaSubstitutor] based on the inheritance relationship between [subClass] and [superClass]. [subClass] must inherit from
 * [superClass] and there may not be any error types in the inheritance path. Otherwise, `null` is returned.
 *
 * The semantics of the resulting [KaSubstitutor] are as follows: When applied to a member of [superClass], such as a function, its type
 * parameters are substituted in such a way that the resulting member can be used with an instance of [subClass].
 *
 * In other words, the substitutor is a composition of inheritance-based substitutions incorporating the whole inheritance chain.
 *
 * #### Example
 *
 * ```
 * class A : B<String>
 * class B<T> : C<T, Int>
 * class C<X, Y>
 * ```
 *
 * - `createInheritanceTypeSubstitutor(A, B)` returns `KaSubstitutor { T -> String }`
 * - `createInheritanceTypeSubstitutor(B, C)` returns `KaSubstitutor { X -> T, Y -> Int }`
 * - `createInheritanceTypeSubstitutor(A, C)` returns `KaSubstitutor { X -> T, Y -> Int } and then KaSubstitutor { T -> String }`
 */
// Auto-generated bridge. DO NOT EDIT MANUALLY!
@KaExperimentalApi
@KaK1Unsupported
@KaContextParameterApi
context(session: KaSession)
public fun createInheritanceTypeSubstitutor(subClass: KaClassSymbol, superClass: KaClassSymbol): KaSubstitutor? {
    return with(session) {
        createInheritanceTypeSubstitutor(
            subClass = subClass,
            superClass = superClass,
        )
    }
}

/**
 * Creates a [KaSubstitutor] based on the subtyping relationship between the [baseType] and the [targetType].
 * Both [baseType] and [targetType] can be of any type, and the [baseType] doesn't have to be a subtype of the [targetType].
 *
 * [createUnificationSubstitutor] creates a constraint system and adds all the required bounds for `targetType <: baseType`.
 * If there were no contradictions found in the constraint system, the resulting substitutor is non-null. Otherwise, `null` is returned.
 * If there are no type parameters involved in the provided types and [baseType] is a subtype of [targetType],
 * [KaSubstitutor.Empty] is returned.
 *
 * The semantic of the resulting [KaSubstitutor] is as follows: When applied to the [baseType] and the [targetType],
 * the [baseType] "fits" into its [targetType], i.e., the transformed [baseType] can be passed as a [targetType] without
 * violating any type constraints.
 *
 * Technically, it's not a subtyping relationship, as, e.g., `List<Int>` is not a subtype of `List<T>`, as `T` can represent any type.
 * However, with `T -> Int` substitution, `List<Int>` "fits" into `List<T>`.
 *
 * [isStrict] controls the constraint construction:
 * - When `isStrict = true`, [baseType] must be a subtype of [targetType] with any possible type arguments.
 * - When `isStrict = false`, the `baseType <: targetType` bound is considered to be satisfied if there exists a substitution
 *   such that substituted [baseType] is a subtype of its substituted [targetType].
 *
 *
 * #### Examples:
 *
 * ```
 * interface MyClass<A>
 *
 * fun <T: X, X: R, R: Number> someFun(targetType: MyClass<T>) {}
 *
 * val baseType: MyClass<Int>
 * ```
 *
 * - `createSubtypingSubstitutor(MyClass<Int>, MyClass<T>, isStrict = false)` returns
 *   `KaSubstitutor {T = kotlin/Int, X = kotlin/Int, R = kotlin/Int}`.
 *
 *
 * ```
 * fun <BASE: Any, TARGET: Int> foo(baseType: List<BASE>, targetType: List<TARGET>) {}
 * ```
 *
 * - `createSubtypingSubstitutor(List<BASE>, List<TARGET>, isStrict = true)` returns `null`,
 *   as `List<BASE>` is not always a subtype of `List<TARGET>` (e.g., with `{BASE = kotlin/Any, TARGET = kotlin/Int}`).
 * - `createSubtypingSubstitutor(List<BASE>, List<TARGET>, isStrict = false)` returns
 *   `KaSubstitutor {BASE = kotlin/Int, TARGET = kotlin/Int}`, as with such a substitution, `List<BASE>` is a subtype of `List<TARGET>`.
 */
// Auto-generated bridge. DO NOT EDIT MANUALLY!
@KaIdeApi
@KaK1Unsupported
@OptIn(KaExperimentalApi::class)
@KaContextParameterApi
context(session: KaSession)
public fun createUnificationSubstitutor(baseType: KaType, targetType: KaType, isStrict: Boolean): KaSubstitutor? {
    return with(session) {
        createUnificationSubstitutor(
            baseType = baseType,
            targetType = targetType,
            isStrict = isStrict,
        )
    }
}

/**
 * Creates a [KaSubstitutor] based on the subtyping relationship between base type to target type pairs in [baseTypesToTargetTypes].
 * All types in each pair can be of any type, and the base type doesn't have to be a subtype of the target element.
 *
 * [createUnificationSubstitutor] creates a constraint system and adds all the required bounds (base type <: target type) for each type
 * pair from [baseTypesToTargetTypes].
 * If there were no contradictions found in the constraint system, the resulting substitutor is non-null. Otherwise, `null` is returned.
 * If there are no type parameters involved in the provided types and every base element is a subtype of its target element,
 * [KaSubstitutor.Empty] is returned.
 *
 * The semantic of the resulting [KaSubstitutor] is as follows: When applied to a base type and a target type, the base type "fits" into
 * its target type, i.e., the transformed base type can be passed as a target type without violating any type constraints.
 *
 * Technically, it's not a subtyping relationship, as, e.g., `List<Int>` is not a subtype of `List<T>`, as `T` can represent any type.
 * However, with `T -> Int` substitution, `List<Int>` "fits" into `List<T>`.
 *
 * [isStrict] controls the constraint construction:
 * - When `isStrict = true`, all base types must be subtypes of their corresponding target types with any possible type arguments.
 * - When `isStrict = false`, all bounds are considered to be satisfied if there exists a substitution such that every
 *   substituted base type is a subtype of its corresponding substituted target type.
 *
 *
 * #### Examples:
 *
 * ```
 * interface MyClass<A>
 *
 * fun <T: X, X: R, R: Number> someFun(targetType: MyClass<T>) {}
 *
 * val baseType: MyClass<Int>
 * ```
 *
 * - `createSubtypingSubstitutor(listOf(MyClass<Int> to MyClass<T>), isStrict = false)` returns
 *   `KaSubstitutor {T = kotlin/Int, X = kotlin/Int, R = kotlin/Int}`.
 *
 *
 * ```
 * fun <BASE: Any, TARGET: Int> foo(baseType: List<BASE>, targetType: List<TARGET>) {}
 * ```
 *
 * - `createSubtypingSubstitutor(listOf(List<BASE> to List<TARGET>)), isStrict = true)` returns `null`,
 *   as `List<BASE>` is not always a subtype of `List<TARGET>` (e.g., with `{BASE = kotlin/Any, TARGET = kotlin/Int}`).
 * - `createSubtypingSubstitutor(listOf(List<BASE> to List<TARGET>)), isStrict = false)` returns
 *   `KaSubstitutor {BASE = kotlin/Int, TARGET = kotlin/Int}`, as with such a substitution, `List<BASE>` is a subtype of `List<TARGET>`.
 */
// Auto-generated bridge. DO NOT EDIT MANUALLY!
@KaIdeApi
@KaK1Unsupported
@OptIn(KaExperimentalApi::class)
@KaContextParameterApi
context(session: KaSession)
public fun createUnificationSubstitutor(baseTypesToTargetTypes: List<Pair<KaType, KaType>>, isStrict: Boolean): KaSubstitutor? {
    return with(session) {
        createUnificationSubstitutor(
            baseTypesToTargetTypes = baseTypesToTargetTypes,
            isStrict = isStrict,
        )
    }
}
