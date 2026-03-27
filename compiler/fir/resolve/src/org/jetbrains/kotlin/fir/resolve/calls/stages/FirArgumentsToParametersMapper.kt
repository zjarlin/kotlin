/*
 * Copyright 2010-2020 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.resolve.calls.stages

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.*
import org.jetbrains.kotlin.fir.declarations.isJavaOrEnhancement
import org.jetbrains.kotlin.fir.declarations.utils.isOperator
import org.jetbrains.kotlin.fir.expressions.*
import org.jetbrains.kotlin.fir.expressions.builder.buildPropertyAccessExpression
import org.jetbrains.kotlin.fir.references.builder.buildResolvedNamedReference
import org.jetbrains.kotlin.fir.isSubstitutionOrIntersectionOverride
import org.jetbrains.kotlin.fir.resolve.BodyResolveComponents
import org.jetbrains.kotlin.fir.resolve.areNamedArgumentsForbiddenIgnoringOverridden
import org.jetbrains.kotlin.fir.resolve.calls.*
import org.jetbrains.kotlin.fir.resolve.defaultParameterResolver
import org.jetbrains.kotlin.fir.resolve.forbiddenNamedArgumentsTargetOrNull
import org.jetbrains.kotlin.fir.scopes.FirScope
import org.jetbrains.kotlin.fir.scopes.FirTypeScope
import org.jetbrains.kotlin.fir.scopes.ProcessorAction
import org.jetbrains.kotlin.fir.scopes.processOverriddenFunctions
import org.jetbrains.kotlin.fir.symbols.lazyResolveToPhase
import org.jetbrains.kotlin.fir.symbols.impl.FirFunctionSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirNamedFunctionSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirRegularClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirValueParameterSymbol
import org.jetbrains.kotlin.fir.types.*
import org.jetbrains.kotlin.fir.utils.exceptions.withFirEntry
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.resolve.ForbiddenNamedArgumentsTarget
import org.jetbrains.kotlin.util.OperatorNameConventions
import org.jetbrains.kotlin.utils.exceptions.errorWithAttachment
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.set

data class ArgumentMapping(
    // This map should be ordered by arguments as written, e.g.:
    //      fun foo(a: Int, b: Int) {}
    //      foo(b = bar(), a = qux())
    // parameterToCallArgumentMap.values() should be [ 'bar()', 'foo()' ]
    val parameterToCallArgumentMap: LinkedHashMap<FirValueParameter, ResolvedCallArgument<ConeResolutionAtom>>,
    val diagnostics: List<ResolutionDiagnostic>,
) {
    fun toArgumentToParameterMapping(): LinkedHashMap<ConeResolutionAtom, FirValueParameter> {
        val argumentToParameterMapping = linkedMapOf<ConeResolutionAtom, FirValueParameter>()
        parameterToCallArgumentMap.forEach { (valueParameter, resolvedArgument) ->
            when (resolvedArgument) {
                is ResolvedCallArgument.SimpleArgument -> argumentToParameterMapping[resolvedArgument.callArgument] = valueParameter
                is ResolvedCallArgument.VarargArgument -> resolvedArgument.arguments.forEach {
                    argumentToParameterMapping[it] = valueParameter
                }
                ResolvedCallArgument.DefaultArgument -> {
                }
            }
        }
        return argumentToParameterMapping
    }

    fun numDefaults(): Int {
        return parameterToCallArgumentMap.values.count { it == ResolvedCallArgument.DefaultArgument }
    }
}

private val EmptyArgumentMapping = ArgumentMapping(linkedMapOf(), emptyList())

fun BodyResolveComponents.mapArguments(
    arguments: List<ConeResolutionAtom>,
    function: FirFunction,
    originScope: FirScope?,
    callSiteIsOperatorCall: Boolean,
    lookInContextParameters: Boolean,
): ArgumentMapping {
    if (arguments.isEmpty() && function.valueParameters.isEmpty()) {
        return EmptyArgumentMapping
    }

    val nonLambdaArguments: MutableList<ConeResolutionAtom> = mutableListOf()
    val excessLambdaArguments: MutableList<ConeResolutionAtom> = mutableListOf()
    var externalArgument: ConeResolutionAtom? = null
    for (argument in arguments) {
        val argumentExpression = argument.expression
        if (argumentExpression is FirAnonymousFunctionExpression && argumentExpression.isTrailingLambda) {
            if (externalArgument == null) {
                externalArgument = argument
            } else {
                excessLambdaArguments.add(argument)
            }
        } else {
            nonLambdaArguments.add(argument)
        }
    }

    // If this is an indexed access set operator, it could have default values or a vararg parameter in the middle.
    // For proper argument mapping, wrap the last one, which is supposed to be the updated value, as a named argument.
    val isIndexedSetOperator = callSiteIsOperatorCall
            && function is FirNamedFunction
            && function.isOperator
            && function.name == OperatorNameConventions.SET
            && function.origin !is FirDeclarationOrigin.DynamicScope

    val processor = FirCallArgumentsProcessor(session, function, this, originScope, isIndexedSetOperator, lookInContextParameters)
    processor.processNonLambdaArguments(nonLambdaArguments)
    if (externalArgument != null) {
        processor.processExternalArgument(externalArgument)
    }
    processor.processExcessLambdaArguments(excessLambdaArguments)
    processor.processDefaultsAndRunChecks()

    return ArgumentMapping(processor.result, processor.diagnostics ?: emptyList())
}

private class FirCallArgumentsProcessor(
    private val useSiteSession: FirSession,
    private val function: FirFunction,
    private val bodyResolveComponents: BodyResolveComponents,
    private val originScope: FirScope?,
    private val isIndexedSetOperator: Boolean,
    private val lookInContextParameters: Boolean,
) {
    private var state = State.POSITION_ARGUMENTS
    private var currentPositionedParameterIndex = 0
    private var varargArguments: MutableList<ConeResolutionAtom>? = null
    private var nameToParameter: Map<Name, FirValueParameter>? = null
    private var namedDynamicArgumentsNamesImpl: MutableSet<Name>? = null
    private val argumentOrigins: MutableMap<FirValueParameter, ArgumentOrigin> = linkedMapOf()
    private val namedDynamicArgumentsNames: MutableSet<Name>
        get() = namedDynamicArgumentsNamesImpl ?: mutableSetOf<Name>().also { namedDynamicArgumentsNamesImpl = it }
    var diagnostics: MutableList<ResolutionDiagnostic>? = null
        private set
    val result: LinkedHashMap<FirValueParameter, ResolvedCallArgument<ConeResolutionAtom>> = LinkedHashMap(function.valueParameters.size)

    val forbiddenNamedArgumentsTarget: ForbiddenNamedArgumentsTarget? by lazy {
        function.forbiddenNamedArgumentsTargetOrNull(originScope as? FirTypeScope)
    }

    private enum class State {
        POSITION_ARGUMENTS,
        VARARG_POSITION,
        NAMED_ONLY_ARGUMENTS
    }

    private enum class ArgumentOrigin {
        POSITIONAL,
        NAMED,
        PROPS_PACK
    }

    fun processNonLambdaArguments(arguments: List<ConeResolutionAtom>) {
        for ((argumentIndex, argument) in arguments.withIndex()) {
            processNonLambdaArgument(argument, isLastArgument = argumentIndex == arguments.lastIndex)
        }
        if (state == State.VARARG_POSITION) {
            completeVarargPositionArguments()
        }
    }

    private fun processNonLambdaArgument(atom: ConeResolutionAtom, isLastArgument: Boolean) {
        if (tryProcessPropsPackArgument(atom)) {
            return
        }

        val argument = atom.expression
        // process position argument
        if (argument !is FirNamedArgumentExpression) {
            if (state == State.VARARG_POSITION && isIndexedSetOperator && isLastArgument) {
                // The last argument of an indexed set operator should be reserved for the last argument (the assigned value).
                // That's why if vararg presented, they should be completed
                completeVarargPositionArguments()
            }
            processPositionArgument(atom, isLastArgument)
            return
        }
        require(atom is ConeResolutionAtomWithSingleChild)
        requireNotNull(atom.subAtom) { "SubAtom of named argument is null" }
        when {
            // process named argument
            function.origin == FirDeclarationOrigin.DynamicScope -> {
                processPositionArgument(atom.subAtom, isLastArgument)
                if (!namedDynamicArgumentsNames.add(argument.name)) {
                    addDiagnostic(ArgumentPassedTwice(argument))
                }
            }
            else -> {
                if (state == State.VARARG_POSITION) {
                    completeVarargPositionArguments()
                }
                processNamedArgument(atom, argument)
            }
        }
    }

    private fun processPositionArgument(argument: ConeResolutionAtom, isLastArgument: Boolean) {
        if (state == State.NAMED_ONLY_ARGUMENTS) {
            addDiagnostic(MixingNamedAndPositionArguments(argument.expression))
            return
        }

        // The last parameter of an indexed set operator should be reserved for the last argument (the assigned value).
        // We don't want the assigned value mapped to an index parameter if some of the index arguments are absent.
        val assignedParameterIndex = if (isIndexedSetOperator) {
            val lastParameterIndex = valueParameters.lastIndex
            when {
                isLastArgument -> lastParameterIndex
                currentPositionedParameterIndex >= lastParameterIndex -> {
                    // This is an extra index argument that should NOT be mapped to the parameter for the assigned value.
                    -1
                }
                else -> {
                    // This is an index argument that can be properly mapped.
                    currentPositionedParameterIndex
                }
            }
        } else {
            currentPositionedParameterIndex
        }
        val parameter = valueParameters.getOrNull(assignedParameterIndex)
        if (parameter == null) {
            addDiagnostic(TooManyArguments(argument.expression, function))
            return
        }

        return if (!parameter.isVararg) {
            currentPositionedParameterIndex++

            putResolvedArgument(parameter, ResolvedCallArgument.SimpleArgument(argument), ArgumentOrigin.POSITIONAL)
            state = State.POSITION_ARGUMENTS
        }
        // all position arguments will be mapped to current vararg parameter
        else {
            addVarargArgument(argument)
            state = State.VARARG_POSITION
        }
    }

    private fun processNamedArgument(atom: ConeResolutionAtomWithSingleChild, argument: FirNamedArgumentExpression) {
        forbiddenNamedArgumentsTarget?.let {
            addDiagnostic(NamedArgumentNotAllowed(atom.expression, function, it))
        }

        val stateAllowsMixedNamedAndPositionArguments = state != State.NAMED_ONLY_ARGUMENTS
        state = State.NAMED_ONLY_ARGUMENTS
        val parameter = findParameterByName(argument) ?: return

        result[parameter]?.let {
            if (argumentOrigins[parameter] != ArgumentOrigin.PROPS_PACK) {
                addDiagnostic(ArgumentPassedTwice(argument))
                return
            }
        }

        putResolvedArgument(parameter, ResolvedCallArgument.SimpleArgument(atom), ArgumentOrigin.NAMED)

        if (stateAllowsMixedNamedAndPositionArguments && valueParameters.getOrNull(currentPositionedParameterIndex) == parameter) {
            state = State.POSITION_ARGUMENTS
            currentPositionedParameterIndex++
        }
    }

    fun processExternalArgument(externalArgument: ConeResolutionAtom) {
        val argumentExpression = externalArgument.expression
        val lastParameter = valueParameters.lastOrNull()
        if (lastParameter == null) {
            addDiagnostic(TooManyArguments(argumentExpression, function))
            return
        }

        if (function.origin != FirDeclarationOrigin.DynamicScope) {
            if (lastParameter.isVararg) {
                addDiagnostic(VarargArgumentOutsideParentheses(argumentExpression, lastParameter))
                return
            }

            val previousOccurrence = result[lastParameter]
            if (previousOccurrence != null) {
                addDiagnostic(TooManyArguments(argumentExpression, function))
                return
            }

            putResolvedArgument(lastParameter, ResolvedCallArgument.SimpleArgument(externalArgument), ArgumentOrigin.POSITIONAL)
        } else {
            val existing = result[lastParameter]
            if (existing == null) {
                putResolvedArgument(lastParameter, ResolvedCallArgument.SimpleArgument(externalArgument), ArgumentOrigin.POSITIONAL)
            } else {
                result[lastParameter] = ResolvedCallArgument.VarargArgument(existing.arguments + externalArgument)
            }
        }
    }

    fun processExcessLambdaArguments(excessLambdaArguments: List<ConeResolutionAtom>) {
        excessLambdaArguments.forEach { arg -> addDiagnostic(ManyLambdaExpressionArguments(arg.expression)) }
    }

    fun processDefaultsAndRunChecks() {
        for ((parameter, resolvedArgument) in result) {
            if (!parameter.isVararg) {
                if (resolvedArgument !is ResolvedCallArgument.SimpleArgument) {
                    errorWithAttachment("Incorrect resolved argument for parameter ${parameter::class.java}: ${resolvedArgument::class.java}") {
                        withFirEntry("parameter", parameter)
                        withEntryGroup("arguments") {
                            for ((index, argument) in resolvedArgument.arguments.withIndex()) {
                                withFirEntry("argument$index", argument.expression)
                            }
                        }
                    }
                } else if (resolvedArgument.callArgument.expression.isSpread) {
                    addDiagnostic(NonVarargSpread(resolvedArgument.callArgument.expression))
                }
            }
        }

        for ((index, parameter) in valueParameters.withIndex()) {
            if (!result.containsKey(parameter)) {
                when {
                    bodyResolveComponents.session.defaultParameterResolver.declaresDefaultValue(
                        useSiteSession, bodyResolveComponents.scopeSession, function, originScope, index
                    ) ->
                        result[parameter] = ResolvedCallArgument.DefaultArgument
                    parameter.isVararg ->
                        result[parameter] = ResolvedCallArgument.VarargArgument(emptyList())
                    else ->
                        addDiagnostic(NoValueForParameter(parameter, function))
                }
            }
        }
    }


    private fun completeVarargPositionArguments() {
        assert(state == State.VARARG_POSITION) { "Incorrect state: $state" }
        val parameter = valueParameters[currentPositionedParameterIndex]
        result[parameter] = ResolvedCallArgument.VarargArgument(varargArguments!!)
    }

    private fun addVarargArgument(argument: ConeResolutionAtom) {
        if (varargArguments == null) {
            varargArguments = ArrayList()
        }
        varargArguments!!.add(argument)
    }

    private fun getParameterByName(name: Name): FirValueParameter? {
        if (nameToParameter == null) {
            // Situation where the immediate function doesn't allow named arguments, but overrides a function that allows them,
            // e.g., Java function override of Kotlin function.
            if (function.areNamedArgumentsForbiddenIgnoringOverridden() && forbiddenNamedArgumentsTarget == null) {
                val symbol = function.symbol as? FirNamedFunctionSymbol
                if (symbol != null) {
                    (originScope as? FirTypeScope)?.processOverriddenFunctions(symbol) { overrideSymbol ->
                        if (overrideSymbol.fir.areNamedArgumentsForbiddenIgnoringOverridden()) {
                            return@processOverriddenFunctions ProcessorAction.NEXT
                        }
                        // Get the parameter names from the first applicable override and associate original parameters with them.
                        // If there are multiple overrides with ambiguous parameter names,
                        // a diagnostic will be reported in findParameterByName.
                        nameToParameter = LinkedHashMap<Name, FirValueParameter>().apply {
                            for ((i, p) in valueAndContextParametersIfRequired.withIndex()) {
                                val name = overrideSymbol.valueAndContextParameterSymbolsIfRequired[i].name
                                // Exclude special names like `_` from unnamed context parameters.
                                // Technically, this check is unnecessary because the names on the call-site will never be parsed as special names.
                                // But we do it anyway to be safe.
                                if (name.isSpecial) continue
                                this[name] = p
                            }
                        }
                        ProcessorAction.STOP
                    }
                }
                if (nameToParameter == null) {
                    nameToParameter = emptyMap()
                }
            } else {
                nameToParameter = LinkedHashMap<Name, FirValueParameter>().apply {
                    for (parameter in valueAndContextParametersIfRequired) {
                        val name = parameter.returnTypeRef.coneTypeOrNull?.valueParameterName(useSiteSession) ?: parameter.name
                        // Exclude special names (like `_` from unnamed context parameters or `<no name provided>` in case of syntax error
                        // in declaration).
                        // Technically, this check is unnecessary because the names on the call-site will never be parsed as special names.
                        // But we do it anyway to be safe.
                        if (name.isSpecial) continue
                        this[name] = parameter
                    }
                }
            }
        }
        return nameToParameter!![name]
    }

    private fun findParameterByName(argument: FirNamedArgumentExpression): FirValueParameter? {
        var parameter = getParameterByName(argument.name)

        val symbol = function.symbol as? FirNamedFunctionSymbol
        var matchedIndex = -1

        // Note: should be called when parameter != null && matchedIndex != -1
        fun List<FirValueParameterSymbol>.findAndReportValueParameterWithDifferentName(): ProcessorAction {
            val someName = getOrNull(matchedIndex)?.fir?.name
            if (someName != null && !someName.isSpecial && someName != argument.name) {
                addDiagnostic(
                    NameForAmbiguousParameter(argument)
                )
                return ProcessorAction.STOP
            }
            return ProcessorAction.NEXT
        }

        if (parameter == null) {
            if (symbol != null && (function.isSubstitutionOrIntersectionOverride || function.isJavaOrEnhancement)) {
                var allowedParameters: List<FirValueParameterSymbol>? = null
                (originScope as? FirTypeScope)?.processOverriddenFunctions(symbol) {
                    if (it.fir.areNamedArgumentsForbiddenIgnoringOverridden()) {
                        return@processOverriddenFunctions ProcessorAction.NEXT
                    }
                    val someParameterSymbols = it.valueAndContextParameterSymbolsIfRequired
                    if (matchedIndex != -1) {
                        someParameterSymbols.findAndReportValueParameterWithDifferentName()
                    } else {
                        matchedIndex = someParameterSymbols.indexOfFirst { originalParameter ->
                            !originalParameter.name.isSpecial && originalParameter.name == argument.name
                        }
                        if (matchedIndex != -1) {
                            parameter = valueAndContextParametersIfRequired[matchedIndex]
                            val someParameter = allowedParameters?.getOrNull(matchedIndex)?.fir
                            if (someParameter != null) {
                                addDiagnostic(
                                    NameForAmbiguousParameter(argument)
                                )
                                ProcessorAction.STOP
                            } else {
                                ProcessorAction.NEXT
                            }
                        } else {
                            allowedParameters = someParameterSymbols
                            ProcessorAction.NEXT
                        }
                    }
                }
            }
            if (parameter == null) {
                addDiagnostic(NameNotFound(argument, function))
            }
        } else {
            if (symbol != null && (function.isSubstitutionOrIntersectionOverride || function.isJavaOrEnhancement)) {
                // We know the map is initialized, and it preserves insertion order.
                matchedIndex = nameToParameter!!.entries.indexOfFirst { it.key == argument.name }
                if (matchedIndex != -1) {
                    (originScope as? FirTypeScope)?.processOverriddenFunctions(symbol) {
                        if (it.fir.areNamedArgumentsForbiddenIgnoringOverridden()) {
                            return@processOverriddenFunctions ProcessorAction.NEXT
                        }
                        it.valueAndContextParameterSymbolsIfRequired.findAndReportValueParameterWithDifferentName()
                    }
                }
            }
        }

        return parameter
    }

    private fun addDiagnostic(diagnostic: ResolutionDiagnostic) {
        if (diagnostics == null) {
            diagnostics = mutableListOf()
        }
        diagnostics!!.add(diagnostic)
    }

    private fun putResolvedArgument(
        parameter: FirValueParameter,
        argument: ResolvedCallArgument<ConeResolutionAtom>,
        origin: ArgumentOrigin,
    ) {
        result.remove(parameter)
        result[parameter] = argument
        argumentOrigins[parameter] = origin
    }

    private fun tryProcessPropsPackArgument(atom: ConeResolutionAtom): Boolean {
        val parsed = when (val extraction = parsePropsPack(atom.expression)) {
            PropsPackExtractionResult.NotPropsPack -> return false
            PropsPackExtractionResult.Invalid -> return true
            is PropsPackExtractionResult.Valid -> extraction.pack
        }

        if (state == State.VARARG_POSITION) {
            completeVarargPositionArguments()
        }
        state = State.NAMED_ONLY_ARGUMENTS

        if (isIndexedSetOperator) {
            addDiagnostic(Unsupported("`...\$props` is not supported for indexed set calls in this prototype", parsed.source))
            return true
        }
        if (function.isJavaOrEnhancement || forbiddenNamedArgumentsTarget != null) {
            addDiagnostic(Unsupported("`...\$props` is supported only for Kotlin calls with stable parameter names", parsed.source))
            return true
        }
        if (!parsed.boundExpression.isSupportedPropsPackReceiver()) {
            addDiagnostic(Unsupported("`...\$props` currently requires a stable receiver expression such as `this` or a local value", parsed.boundExpression.source))
            return true
        }

        val ownerType = parsed.ownerClassSymbol.constructType()
        val boundType = parsed.boundExpression.resolvedType
        if (boundType.canBeNull(useSiteSession) || !boundType.isSubtypeOf(ownerType, useSiteSession, allowTypeVariables = true)) {
            addDiagnostic(
                Unsupported(
                    "The receiver passed to `\$props` must be a non-null subtype of `${parsed.ownerClassSymbol.name.asString()}`",
                    parsed.boundExpression.source
                )
            )
            return true
        }

        val directProperties = parsed.ownerClassSymbol.collectDirectPropsPackProperties()
        val directPropertyNames = directProperties.mapTo(linkedSetOf()) { it.name }
        for (excludedName in parsed.excludedNames) {
            if (excludedName !in directPropertyNames) {
                addDiagnostic(
                    Unsupported(
                        "`${parsed.ownerClassSymbol.name.asString()}.\$props.exclude(\"${excludedName.asString()}\")` references a property that is not declared directly on `${parsed.ownerClassSymbol.name.asString()}`",
                        parsed.source
                    )
                )
            }
        }

        for (property in directProperties) {
            val propertyName = property.name
            if (propertyName in parsed.excludedNames) continue

            val parameter = getParameterByName(propertyName)
            if (parameter == null) {
                addDiagnostic(
                    Unsupported(
                        "Property `${propertyName.asString()}` from `${parsed.ownerClassSymbol.name.asString()}.\$props` does not match any parameter of `${renderedFunctionName()}`",
                        property.source ?: parsed.source
                    )
                )
                continue
            }
            if (parameter.isVararg) {
                addDiagnostic(
                    Unsupported(
                        "Property `${propertyName.asString()}` cannot be expanded into vararg parameter `${parameter.name.asString()}`",
                        property.source ?: parsed.source
                    )
                )
                continue
            }

            putResolvedArgument(
                parameter,
                ResolvedCallArgument.SimpleArgument(buildPropsPackAtom(property, parsed.boundExpression)),
                ArgumentOrigin.PROPS_PACK
            )
        }

        return true
    }

    private fun buildPropsPackAtom(property: FirProperty, boundExpression: FirExpression): ConeResolutionAtom {
        val receiver = boundExpression.copyImplicitValueExpression()
        val propertyAccess = buildPropertyAccessExpression {
            coneTypeOrNull = property.returnTypeRef.coneType
            source = boundExpression.source
            explicitReceiver = receiver
            dispatchReceiver = receiver
            calleeReference = buildResolvedNamedReference {
                source = boundExpression.source
                name = property.name
                resolvedSymbol = property.symbol
            }
        }
        return ConeResolutionAtom.createRawAtom(propertyAccess)
    }

    private fun parsePropsPack(expression: FirExpression): PropsPackExtractionResult {
        val spreadExpression = expression as? FirSpreadArgumentExpression ?: return PropsPackExtractionResult.NotPropsPack
        if (!spreadExpression.isFakeSpread) return PropsPackExtractionResult.NotPropsPack
        return when (val result = parsePropsPackCall(spreadExpression.expression, linkedSetOf())) {
            is PropsPackParseResult.Invalid -> {
                addDiagnostic(Unsupported(result.message, result.source))
                PropsPackExtractionResult.Invalid
            }
            is PropsPackParseResult.Success -> PropsPackExtractionResult.Valid(result.pack)
        }
    }

    private fun parsePropsPackCall(expression: FirExpression, excludes: LinkedHashSet<Name>): PropsPackParseResult {
        val functionCall = expression.unwrapArgument() as? FirFunctionCall
            ?: return PropsPackParseResult.Invalid(
                "`...\$props` must wrap a call shaped like `Type.\$props(receiver)`",
                expression.source
            )

        val calleeName = functionCall.calleeReference.name.asString()
        return when (calleeName) {
            "exclude" -> parseExcludeCall(functionCall, excludes)
            "\$props" -> parsePropsCall(functionCall, excludes)
            else -> PropsPackParseResult.Invalid(
                "`...\$props` supports only `Type.\$props(receiver)` and chained `.exclude(\"name\")` calls",
                functionCall.source
            )
        }
    }

    private fun parseExcludeCall(
        functionCall: FirFunctionCall,
        excludes: LinkedHashSet<Name>,
    ): PropsPackParseResult {
        val nestedReceiver = functionCall.explicitReceiver
            ?: return PropsPackParseResult.Invalid("`exclude(...)` must be called on `Type.\$props(receiver)`", functionCall.source)

        for (argument in functionCall.arguments) {
            val value = argument.unwrapArgument()
            val stringValue = (value as? FirLiteralExpression)?.value as? String
                ?: return PropsPackParseResult.Invalid("`exclude(...)` accepts only string literals in this prototype", value.source)
            val excludedName = Name.identifier(stringValue)
            if (!excludes.add(excludedName)) {
                return PropsPackParseResult.Invalid("`exclude(...)` cannot list `${stringValue}` more than once", value.source)
            }
        }

        return when (val nestedResult = parsePropsPackCall(nestedReceiver, excludes)) {
            is PropsPackParseResult.Invalid -> nestedResult
            is PropsPackParseResult.Success -> nestedResult.copy(
                pack = nestedResult.pack.copy(source = functionCall.source)
            )
        }
    }

    private fun parsePropsCall(
        functionCall: FirFunctionCall,
        excludes: LinkedHashSet<Name>,
    ): PropsPackParseResult {
        val explicitReceiver = functionCall.explicitReceiver?.unwrapSmartcastExpression()
            ?: return PropsPackParseResult.Invalid("`\$props` requires a type qualifier receiver", functionCall.source)
        val ownerQualifier = explicitReceiver as? FirResolvedQualifier
            ?: return PropsPackParseResult.Invalid("`\$props` can only be called on a class qualifier like `AppButtonProps.\$props(...)`", explicitReceiver.source)
        val ownerClassSymbol = ownerQualifier.symbol as? FirRegularClassSymbol
            ?: return PropsPackParseResult.Invalid("`\$props` can only be used with a regular Kotlin class", ownerQualifier.source)
        val boundExpression = functionCall.arguments.singleOrNull()?.unwrapArgument()
            ?: return PropsPackParseResult.Invalid("`\$props` expects exactly one receiver argument", functionCall.source)

        return PropsPackParseResult.Success(
            ParsedPropsPack(
                source = functionCall.source,
                ownerClassSymbol = ownerClassSymbol,
                boundExpression = boundExpression,
                excludedNames = excludes
            )
        )
    }

    private fun FirExpression.isSupportedPropsPackReceiver(): Boolean {
        return when (this) {
            is FirThisReceiverExpression -> true
            is FirPropertyAccessExpression -> explicitReceiver == null && dispatchReceiver == null && extensionReceiver == null
            is FirSmartCastExpression -> originalExpression.isSupportedPropsPackReceiver()
            else -> false
        }
    }

    private fun FirRegularClassSymbol.collectDirectPropsPackProperties(): List<FirProperty> {
        lazyResolveToPhase(FirResolvePhase.TYPES)
        return fir.declarations.filterIsInstance<FirProperty>().filter { property ->
            !property.isLocal && property.receiverParameter == null && property.delegate == null
        }
    }

    private fun renderedFunctionName(): String {
        return when (function) {
            is FirNamedFunction -> function.name.asString()
            is FirConstructor -> function.symbol.callableId.classId?.shortClassName?.asString() ?: "<constructor>"
            else -> "<anonymous>"
        }
    }

    private fun ConeKotlinType.isSubtypeOf(
        superType: ConeKotlinType,
        session: FirSession,
        allowTypeVariables: Boolean,
    ): Boolean {
        if (allowTypeVariables && contains { it is ConeTypeVariableType }) {
            return true
        }
        return org.jetbrains.kotlin.types.AbstractTypeChecker.isSubtypeOf(session.typeContext, this, superType)
    }

    private data class ParsedPropsPack(
        val source: org.jetbrains.kotlin.KtSourceElement?,
        val ownerClassSymbol: FirRegularClassSymbol,
        val boundExpression: FirExpression,
        val excludedNames: LinkedHashSet<Name>,
    )

    private sealed class PropsPackExtractionResult {
        object NotPropsPack : PropsPackExtractionResult()
        object Invalid : PropsPackExtractionResult()
        data class Valid(val pack: ParsedPropsPack) : PropsPackExtractionResult()
    }

    private sealed class PropsPackParseResult {
        data class Success(val pack: ParsedPropsPack) : PropsPackParseResult()
        data class Invalid(val message: String, val source: org.jetbrains.kotlin.KtSourceElement?) : PropsPackParseResult()
    }

    private val FirExpression.isSpread: Boolean
        get() = when (this) {
            is FirWrappedArgumentExpression -> isSpread
            else -> false
        }

    private val valueParameters: List<FirValueParameter>
        get() = function.valueParameters

    private val valueAndContextParametersIfRequired: List<FirValueParameter> =
        if (lookInContextParameters) valueParameters + function.contextParameters else valueParameters

    private val FirFunctionSymbol<*>.valueAndContextParameterSymbolsIfRequired: List<FirValueParameterSymbol>
        get() = if (lookInContextParameters) valueParameterSymbols + contextParameterSymbols else valueParameterSymbols
}
