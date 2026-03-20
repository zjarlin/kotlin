// IGNORE_FIR_DIAGNOSTICS
// RUN_PIPELINE_TILL: BACKEND
// LANGUAGE: +MultiPlatformProjects, +ValueClasses
// WITH_STDLIB

// MODULE: common
// FILE: common.kt
expect final value class A(val s: String)
expect <!VALUE_CLASS_NOT_FINAL, VALUE_CLASS_NOT_FINAL{JVM}!>abstract<!> value class Abstract(val x: Int)

// MODULE: jvm()()(common)
// FILE: jvm.kt
actual <!VALUE_CLASS_NOT_FINAL!>open<!> <!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class A(val s: String)
actual <!VALUE_CLASS_NOT_FINAL!>abstract<!> <!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class Abstract(val x: Int)

class B : A("")

/* GENERATED_FIR_TAGS: actual, classDeclaration, expect, primaryConstructor, propertyDeclaration, stringLiteral, value */
