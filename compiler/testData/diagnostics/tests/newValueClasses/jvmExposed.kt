// IGNORE_BACKEND_K1: ANY
// RUN_PIPELINE_TILL: BACKEND
// WITH_STDLIB
// LANGUAGE: +ValueClasses


@file:OptIn(ExperimentalStdlibApi::class)

<!VALUE_CLASS_WITHOUT_JVM_INLINE_ANNOTATION!>value<!> class PositiveInt @JvmExposeBoxed constructor(val value: Int) {
    @JvmExposeBoxed fun toInt(): Int = value
}

/* GENERATED_FIR_TAGS: annotationUseSiteTargetFile, classDeclaration, classReference, functionDeclaration,
primaryConstructor, propertyDeclaration, value */
