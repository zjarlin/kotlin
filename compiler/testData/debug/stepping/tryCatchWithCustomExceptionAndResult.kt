// FILE: test.kt

class E: Exception()
class A()

fun foo(): A =
    try {
        throw E()
    } catch (e: E) {
        A()
    }

fun box(): String {
    foo()
    return "OK"
}

// EXPECTATIONS JVM_IR
// test.kt:14 box
// test.kt:7 foo
// test.kt:8 foo
// test.kt:3 <init>
// test.kt:8 foo
// test.kt:9 foo
// test.kt:10 foo
// test.kt:4 <init>
// test.kt:10 foo
// test.kt:11 foo
// test.kt:14 box
// test.kt:15 box

// EXPECTATIONS NATIVE
// test.kt:14 box
// test.kt:6 foo
// test.kt:8 foo
// test.kt:3 <init>
// test.kt:3 <init>
// test.kt:8 foo
// test.kt:11 foo
// test.kt:9 foo
// test.kt:10 foo
// test.kt:4 <init>
// test.kt:10 foo
// test.kt:11 foo
// test.kt:14 box
// test.kt:15 box
// test.kt:16 box

// EXPECTATIONS JS_IR
// test.kt:14 box
// test.kt:8 foo
// test.kt:3 <init>
// test.kt:3 <init>
// test.kt:9 foo
// test.kt:10 foo
// test.kt:4 <init>
// test.kt:11 foo
// test.kt:15 box

// EXPECTATIONS WASM
// test.kt:14 $box (4)
// test.kt:8 $foo (14)
// test.kt:3 $E.<init> (0, 20)
// test.kt:8 $foo (8)
// test.kt:10 $foo (8)
// test.kt:4 $A.<init> (9)
// test.kt:10 $foo (8)
// test.kt:11 $foo (5)
// test.kt:14 $box (4)
// test.kt:15 $box (11, 4)
