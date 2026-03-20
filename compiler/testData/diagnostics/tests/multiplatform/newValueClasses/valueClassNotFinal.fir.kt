// IGNORE_FIR_DIAGNOSTICS
// RUN_PIPELINE_TILL: BACKEND
// LANGUAGE: +MultiPlatformProjects, +ValueClasses
// WITH_STDLIB

// MODULE: common
// FILE: common.kt
expect final value class A(val s: String)
expect abstract value class Abstract(val x: Int)

// MODULE: jvm()()(common)
// FILE: jvm.kt
actual <!VALUE_CLASS_OPEN!>open<!> value class A(val s: String)
actual abstract value class Abstract<!ACTUAL_MISSING!>(val x: Int)<!>

class B : A("")

/* GENERATED_FIR_TAGS: actual, classDeclaration, expect, primaryConstructor, propertyDeclaration, stringLiteral, value */
