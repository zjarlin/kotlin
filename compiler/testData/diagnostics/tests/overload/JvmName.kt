// RUN_PIPELINE_TILL: BACKEND
// IGNORE_DEXING
// WITH_STDLIB

fun foo(s: String = "s") {}

@JvmName("foo")
fun bar(b: String = "b") {}

/* GENERATED_FIR_TAGS: functionDeclaration, stringLiteral */
