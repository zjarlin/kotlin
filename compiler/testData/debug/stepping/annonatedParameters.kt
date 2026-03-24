// FILE: test.kt
@Target(AnnotationTarget.EXPRESSION,
        AnnotationTarget.VALUE_PARAMETER,
        AnnotationTarget.TYPE_PARAMETER)
@Retention(AnnotationRetention.SOURCE)
annotation class Anno

fun <@Anno T>
        foo(@Anno x: T): String {
    return (@Anno "OK")
}

fun box(): String =
    foo(42)

// EXPECTATIONS JVM_IR
// test.kt:14 box
// test.kt:10 foo
// test.kt:14 box

// EXPECTATIONS NATIVE
// test.kt:14 box
// test.kt:8 foo
// test.kt:10 foo
// test.kt:11 foo
// test.kt:14 box

// EXPECTATIONS JS_IR
// test.kt:14 box
// test.kt:10 foo

// EXPECTATIONS WASM
// test.kt:14 $box (8, 4)
// test.kt:10 $foo (18, 4)
// test.kt:14 $box (11)