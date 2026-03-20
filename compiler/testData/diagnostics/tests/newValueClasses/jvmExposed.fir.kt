// IGNORE_BACKEND_K1: ANY
// RUN_PIPELINE_TILL: BACKEND
// WITH_STDLIB
// LANGUAGE: +ValueClasses


@file:OptIn(ExperimentalStdlibApi::class)

value class PositiveInt <!USELESS_JVM_EXPOSE_BOXED!>@JvmExposeBoxed<!> constructor(val value: Int) {
    <!USELESS_JVM_EXPOSE_BOXED!>@JvmExposeBoxed<!> fun toInt(): Int = value
}

/* GENERATED_FIR_TAGS: annotationUseSiteTargetFile, classDeclaration, classReference, functionDeclaration,
primaryConstructor, propertyDeclaration, value */
