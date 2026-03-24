// WITH_STDLIB
// FILE: test.kt
@file:Suppress("ALL")

fun foo(): String = "O"

class C() {
    val k: String = "K"
}

fun box(): String =
    foo() +
            C().k

// EXPECTATIONS JVM_IR
// test.kt:12 box
// test.kt:5 foo
// test.kt:12 box
// test.kt:13 box
// test.kt:7 <init>
// test.kt:8 <init>
// test.kt:7 <init>
// test.kt:13 box
// test.kt:8 getK
// test.kt:12 box
// test.kt:13 box


// EXPECTATIONS NATIVE
// test.kt:12 box
// test.kt:5 foo
// test.kt:12 box
// test.kt:13 box
// test.kt:7 <init>
// test.kt:8 <init>
// test.kt:7 <init>
// test.kt:13 box
// test.kt:8 <get-k>
// test.kt:13 box
// test.kt:12 box
// test.kt:12 box
// test.kt:13 box

// EXPECTATIONS JS_IR
// test.kt:13 box
// test.kt:5 foo
// test.kt:13 box
// test.kt:8 <init>
// test.kt:7 <init>

// EXPECTATIONS WASM
// test.kt:12 $box (4)
// test.kt:5 $foo (20, 23)
// test.kt:13 $box (12)
// test.kt:8 $C.<init> (20)
// test.kt:7 $C.<init> (9)
// test.kt:13 $box (16)
// test.kt:12 $box (4)
// test.kt:13 $box (17)
