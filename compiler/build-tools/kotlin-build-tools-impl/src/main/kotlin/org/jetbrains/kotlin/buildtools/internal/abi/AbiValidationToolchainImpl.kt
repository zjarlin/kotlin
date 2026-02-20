/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.internal.abi

import org.jetbrains.kotlin.abi.tools.AbiTools
import org.jetbrains.kotlin.buildtools.api.abi.AbiValidationToolchain
import org.jetbrains.kotlin.buildtools.api.abi.KlibTargetId
import org.jetbrains.kotlin.buildtools.api.abi.operations.AbiDumpJvmToStringOperation
import org.jetbrains.kotlin.buildtools.api.abi.operations.AbiDumpKlibToStringOperation
import org.jetbrains.kotlin.buildtools.api.abi.operations.AbiTextFileCompareOperation
import org.jetbrains.kotlin.buildtools.internal.abi.operations.AbiDumpJvmToStringOperationImpl
import org.jetbrains.kotlin.buildtools.internal.abi.operations.AbiDumpKlibToStringOperationImpl
import org.jetbrains.kotlin.buildtools.internal.abi.operations.AbiTextFileCompareOperationImpl
import java.nio.file.Path

internal class AbiValidationToolchainImpl : AbiValidationToolchain {
    private val abiTools = AbiTools.getInstance()

    override fun dumpJvmAbiToStringBuilder(
        appendable: Appendable,
        inputFiles: Iterable<Path>,
    ): AbiDumpJvmToStringOperation.Builder {
        return AbiDumpJvmToStringOperationImpl(appendable, inputFiles, abiTools)
    }

    override fun dumpKlibAbiToStringBuilder(
        appendable: Appendable,
        klibs: Map<KlibTargetId, Path>,
    ): AbiDumpKlibToStringOperation.Builder {
        return AbiDumpKlibToStringOperationImpl(appendable, klibs, abiTools)
    }

    override fun compareDumpFiles(
        diff: Appendable,
        expectedDumpFile: Path,
        actualDumpFile: Path,
    ): AbiTextFileCompareOperation {
        return AbiTextFileCompareOperationImpl(diff, expectedDumpFile, actualDumpFile, abiTools).build()
    }
}