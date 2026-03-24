// FILE: test.kt
annotation class Anno(val a: Int, val b: Int = 2)

@Anno(4, 2)
fun foo(): String = "O"

@Anno(4)
fun bar(): String = "K"

fun box(): String =
    foo() +
            bar()

// EXPECTATIONS JVM_IR
// test.kt:11 box
// test.kt:5 foo
// test.kt:11 box
// test.kt:12 box
// test.kt:8 bar
// test.kt:11 box
// test.kt:12 box

// EXPECTATIONS NATIVE
// test.kt:11 box
// test.kt:5 foo
// test.kt:11 box
// test.kt:12 box
// test.kt:8 bar
// test.kt:12 box
// test.kt:11 box
// test.kt:11 box
// test.kt:12 box

// EXPECTATIONS JS_IR
// test.kt:12 box
// test.kt:5 foo
// test.kt:12 box
// test.kt:8 bar

// EXPECTATIONS WASM
// test.kt:11 $box (4)
// test.kt:5 $foo (20, 23)
// test.kt:12 $box (12)
// test.kt:8 $bar (20, 23)
// test.kt:11 $box (4)
// test.kt:12 $box (17)
