/*
 * Copyright 2010-2025 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle.plugin.abi.internal

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation.Companion.MAIN_COMPILATION_NAME
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.jetbrains.kotlin.gradle.dsl.abi.AbiValidationExtension
import org.jetbrains.kotlin.gradle.dsl.abi.BinariesSource
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget
import org.jetbrains.kotlin.gradle.plugin.diagnostics.KotlinToolingDiagnostics
import org.jetbrains.kotlin.gradle.plugin.diagnostics.reportDiagnostic

/**
 * Finalizes the configuration of the report variant for the JVM version of the Kotlin Gradle plugin.
 */
internal fun AbiValidationExtension.finalizeJvmVariant(
    project: Project,
    abiClasspath: Configuration,
    target: KotlinTarget,
) {
    finalizeVariant(project, binariesSource.get(), abiClasspath, MAIN_COMPILATION_NAME, target)
}


/**
 * Finalizes the configuration of the report variant for the Android version of the Kotlin Gradle plugin.
 */
internal fun AbiValidationExtension.finalizeAndroidVariant(
    project: Project,
    abiClasspath: Configuration,
    target: KotlinTarget,
) {
    finalizeVariant(project, binariesSource.get(), abiClasspath, ANDROID_RELEASE_BUILD_TYPE, target)
}

private fun finalizeVariant(
    project: Project,
    binariesSource: BinariesSource,
    abiClasspath: Configuration,
    compilationName: String,
    target: KotlinTarget
) {
    val taskSet = AbiValidationTaskSet(project)
    taskSet.setClasspath(abiClasspath)

    val classfiles = project.files()
    taskSet.addSingleJvmTarget(classfiles)

    when (binariesSource) {
        BinariesSource.MAVEN_PUBLICATIONS -> {
            val publicationInfo = project.findPublication()

            classfiles.from(publicationInfo.artifact)
            taskSet.addDependencies(publicationInfo.dependencies)
        }
        BinariesSource.MAIN_COMPILATION -> {
            target.compilations.withCompilationIfExists(compilationName) {
                classfiles.from(output.classesDirs)
            }
        }
        BinariesSource.NON_TEST_COMPILATIONS -> {
            target.compilations.configureEach { compilation ->
                if (!compilation.compilationName.contains("test", ignoreCase = true)) {
                    classfiles.from(compilation.output.classesDirs)
                }
            }
        }
    }
}

private fun Project.findPublication(): PublicationInfo {
    val publishingExtension = extensions.findByType(PublishingExtension::class.java)
    if (publishingExtension == null) {
        reportDiagnostic(KotlinToolingDiagnostics.AbiValidationNoPublishPlugin())
    }

    val publications = publishingExtension.publications.filterIsInstance<MavenPublication>()
    val mainPublications = publications.filter { pub -> pub.artifacts.any { artifact -> artifact.classifier == null } }

    if (mainPublications.isEmpty()) {
        reportDiagnostic(KotlinToolingDiagnostics.AbiValidationNoPublications())
    }

    if (mainPublications.size > 1) {
        reportDiagnostic(KotlinToolingDiagnostics.AbiValidationSeveralPublications())
    }

    val main = mainPublications.single()

    val mainArtifact = main.artifacts.first { it.classifier == null }
    return PublicationInfo(main.name, mainArtifact.file, mainArtifact.buildDependencies)
}
