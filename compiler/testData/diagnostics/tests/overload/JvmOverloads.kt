// RUN_PIPELINE_TILL: BACKEND
// IGNORE_DEXING
// WITH_STDLIB

@JvmOverloads
fun foo(s: String = "s") {}

fun foo() {}

/* GENERATED_FIR_TAGS: functionDeclaration, stringLiteral */
