/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.gradle

import org.gradle.kotlin.dsl.kotlin
import org.gradle.util.GradleVersion
import org.jetbrains.kotlin.gradle.testbase.*
import org.junit.jupiter.api.DisplayName
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@DisplayName("Compiler Diagnostics Problems API tests")
@GradleTestVersions(
    minVersion = TestVersions.Gradle.G_8_11, // COMPILER_MESSAGE_RENDERER BTA feature requires Gradle 8.11+
    additionalVersions = [
        TestVersions.Gradle.G_8_13
    ]
)
@OtherGradlePluginTests
class CompilerDiagnosticsProblemsApiIT : KGPBaseTest() {

    @GradleTest
    @DisplayName("Test compiler warning appears in build output via Problems API renderer")
    fun testCompilerWarningAppearsInProblemsReport(gradleVersion: GradleVersion) {
        project("empty", gradleVersion) {
            plugins {
                kotlin("jvm")
            }

            kotlinSourcesDir().source("deprecatedUsage.kt") {
                """
                @Deprecated("Use newFunction instead")
                fun oldFunction(): String = "old"

                fun callerOfOldFunction(): String = oldFunction()
                """.trimIndent()
            }

            build("compileKotlin") {
                assertOutputContains(Regex("""file:///.*deprecatedUsage\.kt"""))
                assertOutputContainsAny("is deprecated", "Use newFunction instead")
                assertProblemsReportContainsDiagnostic("compiler-warning", "Use newFunction instead")
            }
        }
    }

    @GradleTest
    @DisplayName("Test compiler error appears in build output via Problems API renderer")
    fun testCompilerErrorAppearsInProblemsReport(gradleVersion: GradleVersion) {
        project("empty", gradleVersion) {
            plugins {
                kotlin("jvm")
            }

            kotlinSourcesDir().source("errorFile.kt") {
                """
                fun broken(): String = unresolvedReference()
                """.trimIndent()
            }

            buildAndFail("compileKotlin") {
                assertOutputContains(Regex("""file:///.*errorFile\.kt"""))
                assertOutputContains(Regex("""[Uu]nresolved reference"""))
                assertProblemsReportContainsDiagnostic("compiler-error", "nresolved reference")
            }
        }
    }
}

private fun org.gradle.testkit.runner.BuildResult.assertProblemsReportContainsDiagnostic(
    expectedProblemId: String,
    expectedMessageSubstring: String,
) {
    val reportUrl = ProblemsApiTestUtils.extractProblemReportUrl(output)
    assertNotNull(reportUrl, "Problems API HTML report URL not found in build output")

    val reportContent = ProblemsApiTestUtils.readProblemReportContent(reportUrl)
    val report = ProblemsApiTestUtils.parseProblemReportFromScript(reportContent)

    val matchingDiagnostics = report.diagnostics.filter { diagnostic ->
        diagnostic.problemId.any { it.name == expectedProblemId } &&
                (diagnostic.problemDetails.any { it.text.contains(expectedMessageSubstring) } ||
                        diagnostic.contextualLabel.contains(expectedMessageSubstring))
    }

    assertTrue(
        matchingDiagnostics.isNotEmpty(),
        "Expected Problems API HTML report to contain a '$expectedProblemId' diagnostic " +
                "with message containing '$expectedMessageSubstring', but none found.\n" +
                "Report diagnostics: ${report.diagnostics.map { d -> "${d.problemId.map { it.name }} -> details: ${d.problemDetails.map { it.text }}" }}"
    )
}
