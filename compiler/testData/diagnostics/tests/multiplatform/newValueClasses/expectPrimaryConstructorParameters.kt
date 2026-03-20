// LL_FIR_DIVERGENCE
// Not a real LL divergence, it's just tiered runners reporting errors from `BACKEND`
// LL_FIR_DIVERGENCE
// RUN_PIPELINE_TILL: BACKEND
// WITH_STDLIB
// LANGUAGE: +ValueClasses

// MODULE: m1-common
// FILE: common.kt
expect value class Final(val value: String = "")
expect <!VALUE_CLASS_NOT_FINAL, VALUE_CLASS_NOT_FINAL{JVM}!>abstract<!> value class Abstract(val value: String = "")


// MODULE: m2-jvm()()(m1-common)
// FILE: jvm.kt
actual <!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class Final(val value: String)
actual <!VALUE_CLASS_NOT_FINAL!>abstract<!> <!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class Abstract actual constructor(val value: String)

fun test() {
    Final<!NO_VALUE_FOR_PARAMETER!>()<!> // KT-60476 Fixed in K2
    object : Abstract() {}
}

/* GENERATED_FIR_TAGS: actual, annotationDeclaration, classDeclaration, expect, functionDeclaration, integerLiteral,
primaryConstructor, propertyDeclaration, stringLiteral, value */
