/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.buildtools.api.abi

import org.jetbrains.kotlin.buildtools.api.ExperimentalBuildToolsApi
import org.jetbrains.kotlin.buildtools.api.KotlinToolchains
import org.jetbrains.kotlin.buildtools.api.abi.operations.AbiDumpJvmToStringOperation
import org.jetbrains.kotlin.buildtools.api.abi.operations.AbiDumpKlibToStringOperation
import org.jetbrains.kotlin.buildtools.api.abi.operations.AbiTextFileCompareOperation
import org.jetbrains.kotlin.buildtools.api.getToolchain
import java.nio.file.Path
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * A toolchains to use Application Binary Interface (ABI) validation.
 *
 * ABI validation is a part of the Kotlin toolset designed to control which declarations are available to other modules.
 * You can use this tool to control the binary compatibility of your library or shared module.
 *
 * @since 2.4.0
 */
@ExperimentalBuildToolsApi
public interface AbiValidationToolchain : KotlinToolchains.Toolchain {
    /**
     * Prints an ABI dump for JVM from [inputFiles] into the specified [appendable].
     * It is possible to pass class-files or jar files in [inputFiles].
     *
     * @since 2.4.0
     */
    public fun dumpJvmAbiToStringBuilder(
        appendable: Appendable,
        inputFiles: Iterable<Path>,
    ): AbiDumpJvmToStringOperation.Builder

    /**
     * Prints an ABI dump for klib targets from [klibs] into the specified [appendable].
     * Compressed and unpacked klibs are supported.
     *
     * @since 2.4.0
     */
    public fun dumpKlibAbiToStringBuilder(
        appendable: Appendable,
        klibs: Map<KlibTargetId, Path>,
    ): AbiDumpKlibToStringOperation.Builder

    /**
     * Compares two files line-by-line.
     *
     * If files are equal, nothing is written to [diff].
     *
     * @since 2.4.0
     */
    public fun compareDumpFiles(diff: Appendable, expectedDumpFile: Path, actualDumpFile: Path): AbiTextFileCompareOperation


    public companion object {
        /**
         * Gets a [AbiValidationToolchain] instance from [KotlinToolchains].
         *
         * Equivalent to `kotlinToolchains.getToolchain<AbiValidationToolchain>()`
         *
         * @since 2.4.0
         */
        @JvmStatic
        @get:JvmName("from")
        public inline val KotlinToolchains.abiValidation: AbiValidationToolchain get() = getToolchain<AbiValidationToolchain>()
    }
}

/**
 * Prints an ABI dump for JVM from [inputFiles] into the specified [appendable] with options configured by [builderAction].
 * It is possible to pass class-files or jar files in [inputFiles].
 *
 * To control which declarations are passed to the dump, the option [AbiDumpJvmToStringOperation.PATTERN_FILTERS] could be used. By default, no filters will be applied.
 *
 * @since 2.4.0
 */
@OptIn(ExperimentalContracts::class)
@ExperimentalBuildToolsApi
public inline fun AbiValidationToolchain.jvmCompilationOperation(
    appendable: Appendable,
    inputFiles: Iterable<Path>,
    builderAction: AbiDumpJvmToStringOperation.Builder.() -> Unit = {},
): AbiDumpJvmToStringOperation {
    contract {
        callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE)
    }
    return dumpJvmAbiToStringBuilder(appendable, inputFiles).apply(builderAction).build()
}

/**
 * Prints an ABI dump for klib targets from [klibs] into the specified [appendable]  with options configured by [builderAction].
 * Compressed and unpacked klibs are supported.
 *
 * If option [AbiDumpKlibToStringOperation.TARGETS_TO_INFER] is specified and not empty, for the specified targets the ABI will be inferred from the option [AbiDumpKlibToStringOperation.REFERENCE_DUMP_FILE].
 * The inference works as follows:
 * - for each target from [AbiDumpKlibToStringOperation.TARGETS_TO_INFER], the ABI is inferred from the [AbiDumpKlibToStringOperation.REFERENCE_DUMP_FILE], if it exists, not empty, and this target is present in it
 * - all the non-inferred targets that belong to the group that this target belongs to are found. Then all declarations are added that are present in all of them.
 *
 * The inference is used in cases where the host compiler cannot compile some targets, but there is a need to build an ABI dump,
 * even if with some inaccuracies.
 *
 * To control which declarations are passed to the dump, the option [AbiDumpKlibToStringOperation.PATTERN_FILTERS] could be used. By default, no filters will be applied.
 *
 * @since 2.4.0
 */
@OptIn(ExperimentalContracts::class)
@ExperimentalBuildToolsApi
public fun AbiValidationToolchain.dumpKlibAbiToString(
    appendable: Appendable,
    klibs: Map<KlibTargetId, Path>,
    builderAction: AbiDumpKlibToStringOperation.Builder.() -> Unit = {},
): AbiDumpKlibToStringOperation {
    contract {
        callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE)
    }
    return dumpKlibAbiToStringBuilder(appendable, klibs).apply(builderAction).build()
}
