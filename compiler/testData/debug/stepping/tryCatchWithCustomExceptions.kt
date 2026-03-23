
// FILE: test.kt

class E1: Exception()

class E2: Exception()

fun foo(): String =
    try {
        throw E1()
    } catch (e: E2) {
        "OK"
    } catch (e: Exception) {
        "OK"
    }

fun box(): String =
    foo()

// EXPECTATIONS JVM_IR
// test.kt:18 box
// test.kt:9 foo
// test.kt:10 foo
// test.kt:4 <init>
// test.kt:10 foo
// test.kt:13 foo
// test.kt:14 foo
// test.kt:15 foo
// test.kt:18 box

// EXPECTATIONS NATIVE
// test.kt:18 box
// test.kt:8 foo
// test.kt:10 foo
// test.kt:4 <init>
// test.kt:4 <init>
// test.kt:10 foo
// test.kt:15 foo
// test.kt:13 foo
// test.kt:14 foo
// test.kt:15 foo
// test.kt:18 box

// EXPECTATIONS JS_IR
// test.kt:18 box
// test.kt:10 foo
// test.kt:4 <init>
// test.kt:4 <init>
// test.kt:13 foo
// test.kt:14 foo
// test.kt:15 foo

// EXPECTATIONS WASM
// test.kt:18 $box (4)
// test.kt:10 $foo (14)
// test.kt:4 $E1.<init> (0, 21)
// test.kt:10 $foo (8)
// test.kt:12 $foo (8)
// test.kt:14 $foo (8)
// test.kt:15 $foo (5)
// test.kt:18 $box (9)
