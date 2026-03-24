/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.backend.jvm.mapping

import org.jetbrains.kotlin.backend.jvm.JvmBackendContext
import org.jetbrains.kotlin.backend.jvm.ir.isInlineClassType
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.asTypeParameterSymbolOrNull
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.types.isMarkedNullable
import org.jetbrains.kotlin.ir.util.genericTypeParameterIndex
import org.jetbrains.kotlin.ir.util.isJvmSpecialized
import org.jetbrains.kotlin.ir.util.isJvmSpecializedGeneric
import org.jetbrains.kotlin.ir.util.render
import org.jetbrains.org.objectweb.asm.Type

class IrSpecializationTypeMap {
    /**
     * Generic type index -> Specialized to type
     */
    private val map: HashMap<Int, IrType> = HashMap()

    val specializedTypeParametersForBootstrap: HashMap<Int, String> = HashMap()

    val callee: IrSimpleFunction

    var isSpecialized = false
        private set

    constructor(callExpression: IrCall, backendContext: JvmBackendContext) {
        callee = callExpression.symbol.owner
        for ((typeParameterIndex, genericAndActual) in (callee.typeParameters zip callExpression.typeArguments).withIndex()) {
            val (generic, actual) = genericAndActual
            if (generic.isJvmSpecialized) {
                isSpecialized = true
                if (actual == null) continue
                val nullable = actual.isMarkedNullable()
                val repr = backendContext.defaultTypeMapper.mapType(actual)
                if (actual.isInlineClassType() && !nullable) {
                    val classInternalName = (actual.classFqName ?: error("inline class name is null for ${actual.render()}"))
                        .asString()
                        .replace('.', '/')
                    map[typeParameterIndex] = actual
                    specializedTypeParametersForBootstrap[typeParameterIndex] = "ic:$classInternalName(${repr.descriptor}"
                } else if (repr.sort != Type.OBJECT && repr.sort != Type.ARRAY) {
                    map[typeParameterIndex] = actual
                    specializedTypeParametersForBootstrap[typeParameterIndex] = repr.toString()
                } else if (actual.isJvmSpecializedGeneric) {
                    map[typeParameterIndex] = actual
                    specializedTypeParametersForBootstrap[typeParameterIndex] = "i:${actual.genericTypeParameterIndex!!}"
                } else if (generic.isReified) {
                    map[typeParameterIndex] = actual
                    specializedTypeParametersForBootstrap[typeParameterIndex] = "pc:${repr.internalName}"
                }
            }
        }
    }

    fun getSpecializedType(ty: IrType): IrType? {
        val parameterSymbol = ty.asTypeParameterSymbolOrNull ?: return null
        if (parameterSymbol.owner.parent != callee) return null
        return map[parameterSymbol.owner.index]
    }
}
